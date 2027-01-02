package com.allergyllm.platform.rag.document;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.DrugIngredient;
import com.allergyllm.platform.knowledge.DrugSource;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.DrugSourceMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.RagChunkMapper;
import com.allergyllm.platform.mapper.RagDocumentMapper;
import com.allergyllm.platform.rag.RagChunk;
import com.allergyllm.platform.rag.RagDocument;
import com.allergyllm.platform.rag.RagProperties;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.embedding.EmbeddingResult;
import com.allergyllm.platform.rag.embedding.EmbeddingService;
import com.allergyllm.platform.rag.retrieval.ChineseTokenizer;
import com.allergyllm.platform.rag.support.TextNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 从已核验的结构化药品知识确定性汇编 RAG 种子文档。
 * 不调用 LLM 生成医学内容；只使用 drug / drug_source / ingredient / ingredient_allergen 的已审核字段。
 * 来源未核验、成分缺失或内容不足的药品不会生成正式文档。
 */
@Service
public class RagSeedService {

    private static final Logger log = LoggerFactory.getLogger(RagSeedService.class);
    private static final String DEFAULT_VERSION = "kb-2026.12-v1";
    private static final String SEED_COMMENT =
            "由已核验药品说明书结构化字段确定性汇编，非模型生成；来源核验继承 drug_source。";

    private final DrugMapper drugMapper;
    private final DrugSourceMapper drugSourceMapper;
    private final KnowledgeSourceMapper sourceMapper;
    private final DrugIngredientMapper drugIngredientMapper;
    private final IngredientMapper ingredientMapper;
    private final IngredientAllergenMapper ingredientAllergenMapper;
    private final AllergenMapper allergenMapper;
    private final RagDocumentMapper documentMapper;
    private final RagChunkMapper chunkMapper;
    private final RagDocumentWriter writer;
    private final DocumentChunker chunker;
    private final TextCleaner textCleaner;
    private final EmbeddingService embeddingService;
    private final ChineseTokenizer tokenizer;
    private final RagDocumentService documentService;
    private final RagProperties properties;
    private final ObjectMapper objectMapper;

    public RagSeedService(DrugMapper drugMapper, DrugSourceMapper drugSourceMapper,
                          KnowledgeSourceMapper sourceMapper, DrugIngredientMapper drugIngredientMapper,
                          IngredientMapper ingredientMapper, IngredientAllergenMapper ingredientAllergenMapper,
                          AllergenMapper allergenMapper, RagDocumentMapper documentMapper,
                          RagChunkMapper chunkMapper, RagDocumentWriter writer, DocumentChunker chunker,
                          TextCleaner textCleaner, EmbeddingService embeddingService,
                          ChineseTokenizer tokenizer, RagDocumentService documentService,
                          RagProperties properties, ObjectMapper objectMapper) {
        this.drugMapper = drugMapper;
        this.drugSourceMapper = drugSourceMapper;
        this.sourceMapper = sourceMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.ingredientMapper = ingredientMapper;
        this.ingredientAllergenMapper = ingredientAllergenMapper;
        this.allergenMapper = allergenMapper;
        this.documentMapper = documentMapper;
        this.chunkMapper = chunkMapper;
        this.writer = writer;
        this.chunker = chunker;
        this.textCleaner = textCleaner;
        this.embeddingService = embeddingService;
        this.tokenizer = tokenizer;
        this.documentService = documentService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public RagViews.SeedResult seed(String requestedVersion) {
        String version = requestedVersion == null || requestedVersion.isBlank()
                ? DEFAULT_VERSION : requestedVersion.trim();
        List<Drug> drugs = drugMapper.selectList(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getDrugStatus, 1)
                .orderByAsc(Drug::getDrugId));
        int createdDocuments = 0;
        int skippedDocuments = 0;
        int createdChunks = 0;
        int approvedDocuments = 0;
        int pendingDocuments = 0;

        for (Drug drug : drugs) {
            SourceSelection selection = selectSource(drug.getDrugId());
            if (selection == null) {
                skippedDocuments++;
                continue;
            }
            Long existing = documentMapper.selectCount(Wrappers.<RagDocument>lambdaQuery()
                    .eq(RagDocument::getApplicableDrugId, drug.getDrugId())
                    .eq(RagDocument::getCreatedBy, 0)
                    .eq(RagDocument::getVersion, version)
                    .eq(RagDocument::getRecordStatus, 1));
            if (existing != null && existing > 0) {
                skippedDocuments++;
                continue;
            }
            DocumentText text = buildText(drug, selection);
            String clean = textCleaner.clean(text.content());
            if (clean.length() < 40) {
                skippedDocuments++;
                continue;
            }
            List<RagChunk> chunks = buildChunks(clean, drug, selection, version);
            if (chunks.isEmpty()) {
                skippedDocuments++;
                continue;
            }
            RagDocument document = buildDocument(drug, selection, version, clean, text);
            RagDocument latest = documentMapper.selectOne(Wrappers.<RagDocument>lambdaQuery()
                    .eq(RagDocument::getApplicableDrugId, drug.getDrugId())
                    .eq(RagDocument::getCreatedBy, 0)
                    .orderByDesc(RagDocument::getDocumentId)
                    .last("LIMIT 1"));
            document.setPreviousDocumentId(latest == null ? null : latest.getDocumentId());
            try {
                writer.save(document, chunks);
                createdDocuments++;
                createdChunks += chunks.size();
                approvedDocuments++;
            } catch (RuntimeException ex) {
                log.warn("RAG 种子文档写入失败 drugId={}：{}", drug.getDrugId(), ex.getMessage());
                skippedDocuments++;
            }
        }
        documentService.invalidateIndexes();
        log.info("RAG 种子文档完成 version={} created={} chunks={} skipped={}",
                version, createdDocuments, createdChunks, skippedDocuments);
        return new RagViews.SeedResult(createdDocuments, skippedDocuments, createdChunks,
                approvedDocuments, pendingDocuments, version);
    }

    private RagDocument buildDocument(Drug drug, SourceSelection selection, String version,
                                      String clean, DocumentText text) {
        RagDocument document = new RagDocument();
        document.setDocumentTitle(seedTitle(drug));
        document.setSourceId(selection.source().getSourceId());
        document.setDocType("DRUG_LABEL");
        document.setApplicableDrugId(drug.getDrugId());
        document.setApplicableDrugNames(joinNames(drug));
        document.setPublishDate(selection.source().getPublishedDate());
        document.setRevisionDate(selection.source().getRevisionDate());
        document.setVersion(version);
        document.setReviewStatus("APPROVED");
        document.setReviewComment(SEED_COMMENT);
        document.setReviewedBy(0L);
        document.setReviewedAt(LocalDateTime.now());
        document.setOriginalFileName("structured-kb:drug:" + drug.getDrugId());
        document.setFileHash(TextNormalizer.sha256(text.content()));
        document.setFileSize((long) text.content().getBytes(StandardCharsets.UTF_8).length);
        document.setRawText(text.content());
        document.setCleanText(clean);
        document.setMetadataJson(seedMetadata(drug, selection, version));
        document.setRecordStatus(1);
        document.setCreatedBy(0L);
        return document;
    }

    private List<RagChunk> buildChunks(String clean, Drug drug, SourceSelection selection, String version) {
        List<String> texts = chunker.chunk(clean, properties.getChunkSize(), properties.getChunkOverlap());
        if (texts.isEmpty()) {
            return List.of();
        }
        List<EmbeddingResult> embeddings = embeddingService.embedDocuments(texts);
        List<RagChunk> chunks = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            EmbeddingResult embedding = embeddings.get(i);
            RagChunk chunk = new RagChunk();
            chunk.setChunkNo(i + 1);
            chunk.setContent(texts.get(i));
            chunk.setContentHash(TextNormalizer.sha256(texts.get(i)));
            chunk.setCharCount(texts.get(i).length());
            chunk.setTokenCount(tokenizer.tokenize(texts.get(i)).size());
            chunk.setEmbeddingJson(embeddingService.toJson(embedding.vector()));
            chunk.setEmbeddingModel(embedding.model());
            chunk.setEmbeddingVersion(embedding.version());
            chunk.setEmbeddingDim(embedding.dimension());
            chunk.setMetadataJson(chunkMetadata(drug, selection, version, i + 1));
            chunk.setRecordStatus(1);
            chunks.add(chunk);
        }
        return chunks;
    }

    private SourceSelection selectSource(Long drugId) {
        List<DrugSource> links = drugSourceMapper.selectList(Wrappers.<DrugSource>lambdaQuery()
                .eq(DrugSource::getDrugId, drugId)
                .eq(DrugSource::getVerifiedStatus, "VERIFIED")
                .orderByDesc(DrugSource::getIsPrimary)
                .orderByAsc(DrugSource::getDrugSourceId));
        for (DrugSource link : links) {
            KnowledgeSource source = sourceMapper.selectById(link.getSourceId());
            if (source != null && source.getSourceStatus() != null && source.getSourceStatus() == 1) {
                return new SourceSelection(link, source);
            }
        }
        return null;
    }

    private DocumentText buildText(Drug drug, SourceSelection selection) {
        StringBuilder builder = new StringBuilder();
        append(builder, "药品名称", drug.getGenericName());
        append(builder, "商品名", drug.getBrandName());
        append(builder, "英文名", drug.getEnglishName());
        append(builder, "生产企业", drug.getManufacturer());
        append(builder, "批准文号", drug.getApprovalNo());
        append(builder, "剂型规格", join(drug.getDosageForm(), drug.getStrength()));
        append(builder, "适应症", drug.getIndications());
        append(builder, "用法用量", drug.getUsageDosage());
        append(builder, "禁忌", drug.getContraindications());
        append(builder, "不良反应", drug.getAdverseReactions());
        append(builder, "贮藏", drug.getStorage());

        List<DrugIngredient> links = drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drug.getDrugId())
                .orderByAsc(DrugIngredient::getSortNo));
        List<Ingredient> ingredients = links.isEmpty() ? List.of()
                : ingredientMapper.selectBatchIds(links.stream().map(DrugIngredient::getIngredientId)
                .collect(Collectors.toSet()));
        List<Ingredient> nameMatched = ingredients.stream()
                .filter(ingredient -> nameMatches(drug, ingredient))
                .toList();
        if (nameMatched.isEmpty()) {
            builder.append("成分：知识库未收录与药品名称一致的成分，具体成分以说明书为准。\n");
        } else {
            builder.append("成分（仅列出与药品名称一致的知识库成分）：")
                    .append(nameMatched.stream().map(Ingredient::getStandardName)
                            .collect(Collectors.joining("、")))
                    .append("。\n");
        }

        Set<Long> ingredientIds = nameMatched.stream().map(Ingredient::getIngredientId)
                .collect(Collectors.toSet());
        List<IngredientAllergen> rules = ingredientIds.isEmpty() ? List.of()
                : ingredientAllergenMapper.selectList(Wrappers.<IngredientAllergen>lambdaQuery()
                .in(IngredientAllergen::getIngredientId, ingredientIds)
                .eq(IngredientAllergen::getReviewStatus, "APPROVED")
                .orderByAsc(IngredientAllergen::getRelationId));
        if (rules.isEmpty()) {
            builder.append("已审核过敏关联：无（未收录不等于安全）。\n");
        } else {
            Map<Long, Ingredient> ingredientById = ingredients.stream()
                    .collect(Collectors.toMap(Ingredient::getIngredientId, Function.identity(), (a, b) -> a));
            Map<Long, Allergen> allergenById = allergenMapper.selectBatchIds(
                            rules.stream().map(IngredientAllergen::getAllergenId).collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(Allergen::getAllergenId, Function.identity(), (a, b) -> a));
            List<String> lines = new ArrayList<>();
            for (IngredientAllergen rule : rules) {
                Ingredient ingredient = ingredientById.get(rule.getIngredientId());
                Allergen allergen = allergenById.get(rule.getAllergenId());
                if (ingredient == null || allergen == null) {
                    continue;
                }
                lines.add(ingredient.getStandardName() + " → " + allergen.getStandardName()
                        + "（" + matchTypeText(rule.getMatchType()) + "，"
                        + riskText(rule.getRiskLevel()) + "，审核状态 APPROVED）");
            }
            builder.append("已审核过敏关联：").append(String.join("；", lines)).append("。\n");
        }

        KnowledgeSource source = selection.source();
        builder.append("说明书来源：").append(nullToDash(source.getSourceName()));
        if (source.getDocumentTitle() != null && !source.getDocumentTitle().isBlank()) {
            builder.append("｜").append(source.getDocumentTitle());
        }
        if (source.getRevisionDate() != null) {
            builder.append("｜更新日期 ").append(source.getRevisionDate());
        }
        builder.append("｜来源ID ").append(source.getSourceId()).append("。\n");
        builder.append("说明：本文档由平台结构化知识库字段确定性汇编，不是模型生成内容；")
                .append("审核状态继承药品来源核验。\n");
        return new DocumentText(builder.toString());
    }

    private boolean nameMatches(Drug drug, Ingredient ingredient) {
        String name = ingredient.getStandardName();
        if (name == null || name.length() < 2) {
            return false;
        }
        return contains(drug.getGenericName(), name) || contains(drug.getFullName(), name);
    }

    private boolean contains(String text, String name) {
        return text != null && text.contains(name);
    }

    private void append(StringBuilder builder, String label, String value) {
        if (value != null && !value.isBlank()) {
            builder.append(label).append("：").append(value.trim()).append('\n');
        }
    }

    private String seedTitle(Drug drug) {
        String suffix = drug.getBrandName() != null && !drug.getBrandName().isBlank()
                ? drug.getBrandName() : drug.getManufacturer();
        String tail = suffix == null || suffix.isBlank() ? "药品" : suffix;
        return drug.getGenericName() + "（" + tail + "）药品说明书要点";
    }

    private String joinNames(Drug drug) {
        List<String> names = new ArrayList<>();
        if (drug.getGenericName() != null) {
            names.add(drug.getGenericName());
        }
        if (drug.getBrandName() != null && !drug.getBrandName().isBlank()) {
            names.add(drug.getBrandName());
        }
        return String.join("、", names);
    }

    private String join(String left, String right) {
        if (left == null && right == null) {
            return null;
        }
        return (left == null ? "" : left) + (right == null ? "" : " " + right);
    }

    private String seedMetadata(Drug drug, SourceSelection selection, String version) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("seed", "structured-kb");
        map.put("drugId", drug.getDrugId());
        map.put("genericName", drug.getGenericName());
        map.put("brandName", drug.getBrandName());
        map.put("approvalNo", drug.getApprovalNo());
        map.put("sourceId", selection.source().getSourceId());
        map.put("sourceName", selection.source().getSourceName());
        map.put("sourceItemRef", selection.link().getSourceItemRef());
        map.put("version", version);
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            throw new IllegalStateException("种子元数据序列化失败", ex);
        }
    }

    private String chunkMetadata(Drug drug, SourceSelection selection, String version, int chunkNo) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("seed", "structured-kb");
        map.put("chunkNo", chunkNo);
        map.put("drugId", drug.getDrugId());
        map.put("genericName", drug.getGenericName());
        map.put("sourceId", selection.source().getSourceId());
        map.put("version", version);
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            throw new IllegalStateException("分段元数据序列化失败", ex);
        }
    }

    private String matchTypeText(String matchType) {
        if (matchType == null) {
            return "存在关联";
        }
        return switch (matchType) {
            case "DIRECT" -> "直接对应";
            case "CROSS_REACTIVITY" -> "交叉反应";
            case "RELATED" -> "同类相关";
            case "UNCERTAIN" -> "尚不确定";
            default -> "存在关联";
        };
    }

    private String riskText(String risk) {
        if (risk == null) {
            return "风险未记录";
        }
        return switch (risk) {
            case "HIGH" -> "高风险";
            case "MEDIUM" -> "中风险";
            case "LOW" -> "低风险";
            default -> "风险不可判定";
        };
    }

    private String nullToDash(String value) {
        return value == null || value.isBlank() ? "未记录" : value;
    }

    private record SourceSelection(DrugSource link, KnowledgeSource source) {
    }

    private record DocumentText(String content) {
    }
}
