package com.allergyllm.platform.rag.document;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.RagChunkMapper;
import com.allergyllm.platform.mapper.RagDocumentMapper;
import com.allergyllm.platform.rag.RagChunk;
import com.allergyllm.platform.rag.RagDocument;
import com.allergyllm.platform.rag.RagProperties;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.embedding.EmbeddingResult;
import com.allergyllm.platform.rag.embedding.EmbeddingService;
import com.allergyllm.platform.rag.query.KnowledgeDictionary;
import com.allergyllm.platform.rag.retrieval.Bm25Retriever;
import com.allergyllm.platform.rag.retrieval.ChineseTokenizer;
import com.allergyllm.platform.rag.retrieval.VectorRetriever;
import com.allergyllm.platform.rag.support.TextNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RagDocumentService {

    private static final Logger log = LoggerFactory.getLogger(RagDocumentService.class);
    private static final int MAX_PAGE_SIZE = 50;
    private static final Set<String> REVIEW_STATUSES = Set.of("APPROVED", "REJECTED", "PENDING");

    private final RagDocumentMapper documentMapper;
    private final RagChunkMapper chunkMapper;
    private final KnowledgeSourceMapper sourceMapper;
    private final DocumentParseService parseService;
    private final TextCleaner textCleaner;
    private final DocumentChunker chunker;
    private final DocumentMetadataExtractor metadataExtractor;
    private final RagDocumentWriter writer;
    private final EmbeddingService embeddingService;
    private final ChineseTokenizer tokenizer;
    private final KnowledgeDictionary dictionary;
    private final Bm25Retriever bm25Retriever;
    private final VectorRetriever vectorRetriever;
    private final RagProperties properties;
    private final ObjectMapper objectMapper;

    public RagDocumentService(RagDocumentMapper documentMapper, RagChunkMapper chunkMapper,
                              KnowledgeSourceMapper sourceMapper, DocumentParseService parseService,
                              TextCleaner textCleaner, DocumentChunker chunker,
                              DocumentMetadataExtractor metadataExtractor, RagDocumentWriter writer,
                              EmbeddingService embeddingService, ChineseTokenizer tokenizer,
                              KnowledgeDictionary dictionary, Bm25Retriever bm25Retriever,
                              VectorRetriever vectorRetriever, RagProperties properties,
                              ObjectMapper objectMapper) {
        this.documentMapper = documentMapper;
        this.chunkMapper = chunkMapper;
        this.sourceMapper = sourceMapper;
        this.parseService = parseService;
        this.textCleaner = textCleaner;
        this.chunker = chunker;
        this.metadataExtractor = metadataExtractor;
        this.writer = writer;
        this.embeddingService = embeddingService;
        this.tokenizer = tokenizer;
        this.dictionary = dictionary;
        this.bm25Retriever = bm25Retriever;
        this.vectorRetriever = vectorRetriever;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public RagViews.DocumentDetail upload(Long userId, MultipartFile file, String documentTitle,
                                          Long sourceId, String docType, Long applicableDrugId,
                                          String applicableDrugNames, LocalDate publishDate,
                                          LocalDate revisionDate, String version, String rawText) {
        KnowledgeSource source = requireSource(sourceId);
        if (applicableDrugId != null && dictionary.drug(applicableDrugId) == null) {
            throw new BizException(ErrorCode.VALIDATION, "适用药品不存在或已停用");
        }
        byte[] bytes;
        String originalFileName;
        try {
            if (file != null && !file.isEmpty()) {
                bytes = file.getBytes();
                originalFileName = file.getOriginalFilename();
            } else if (rawText != null && !rawText.isBlank()) {
                bytes = rawText.getBytes(StandardCharsets.UTF_8);
                originalFileName = null;
            } else {
                throw new BizException(ErrorCode.VALIDATION, "请上传文档或粘贴文本内容");
            }
        } catch (IOException ex) {
            throw new BizException(ErrorCode.VALIDATION, "读取上传文件失败");
        }

        DocumentParser.ParseOutcome outcome;
        try {
            outcome = parseService.parseWithOutcome(originalFileName, bytes);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.VALIDATION, "文档解析失败：" + ex.getMessage());
        }
        String raw = outcome.text();
        if (outcome.ocrApplied()) {
            log.warn("上传文档使用 OCR 提取文本 file={}，入库后需人工逐字核对再审核", originalFileName);
        }
        String clean = textCleaner.clean(raw);
        if (clean.length() < 30) {
            throw new BizException(ErrorCode.VALIDATION, "文档清洗后有效内容不足 30 字，无法建立检索分段");
        }
        if (clean.length() > properties.getMaxUploadTextChars()) {
            throw new BizException(ErrorCode.VALIDATION,
                    "文档内容超过 " + properties.getMaxUploadTextChars() + " 字上限");
        }

        DocumentMetadataExtractor.ExtractResult metadata = metadataExtractor.extract(
                documentTitle, docType, clean, originalFileName, applicableDrugId, applicableDrugNames);
        String fileHash = TextNormalizer.sha256(bytes);
        RagDocument latest = latestVersion(metadata.title(), sourceId);
        String resolvedVersion = version == null || version.isBlank()
                ? nextVersion(latest) : version.trim();
        String storedPath = saveOriginalFile(originalFileName, bytes);

        RagDocument document = new RagDocument();
        document.setDocumentTitle(metadata.title());
        document.setSourceId(source.getSourceId());
        document.setDocType(metadata.docType());
        document.setApplicableDrugId(metadata.applicableDrugId());
        document.setApplicableDrugNames(metadata.applicableDrugNames());
        document.setPublishDate(publishDate);
        document.setRevisionDate(revisionDate);
        document.setVersion(resolvedVersion);
        document.setReviewStatus("PENDING");
        document.setReviewComment(null);
        document.setOriginalFileName(originalFileName);
        document.setFileHash(fileHash);
        document.setStoredPath(storedPath);
        document.setFileSize((long) bytes.length);
        document.setRawText(raw);
        document.setCleanText(clean);
        document.setPreviousDocumentId(latest == null ? null : latest.getDocumentId());
        document.setRecordStatus(1);
        document.setCreatedBy(userId);
        document.setMetadataJson(metadataJson(metadata, originalFileName, fileHash, userId,
                outcome.ocrApplied()));

        List<String> chunkTexts = chunker.chunk(clean,
                properties.getChunkSize(), properties.getChunkOverlap());
        if (chunkTexts.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "未能生成有效检索分段");
        }
        List<RagChunk> chunks = buildChunks(chunkTexts, metadata);
        try {
            writer.save(document, chunks);
        } catch (RuntimeException ex) {
            deleteQuietly(storedPath);
            throw ex;
        }
        invalidateIndexes();
        log.info("RAG 文档上传成功 documentId={} chunks={} sourceId={} 审核状态=PENDING",
                document.getDocumentId(), chunks.size(), sourceId);
        return detail(document.getDocumentId());
    }

    public PageView<RagViews.DocumentSummary> list(String keyword, String reviewStatus,
                                                   String docType, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();
        IPage<RagDocument> result = documentMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<RagDocument>lambdaQuery()
                        .and(!kw.isEmpty(), wrapper -> wrapper
                                .like(RagDocument::getDocumentTitle, kw)
                                .or().like(RagDocument::getApplicableDrugNames, kw)
                                .or().like(RagDocument::getOriginalFileName, kw))
                        .eq(reviewStatus != null && !reviewStatus.isBlank(),
                                RagDocument::getReviewStatus,
                                reviewStatus == null ? null : reviewStatus.toUpperCase())
                        .eq(docType != null && !docType.isBlank(), RagDocument::getDocType,
                                docType == null ? null : docType.toUpperCase())
                        .orderByDesc(RagDocument::getDocumentId));
        List<RagViews.DocumentSummary> items = buildSummaries(result.getRecords());
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    public RagViews.DocumentDetail detail(Long documentId) {
        RagDocument document = requireDocument(documentId);
        List<RagChunk> chunks = chunkMapper.selectList(Wrappers.<RagChunk>lambdaQuery()
                .eq(RagChunk::getDocumentId, documentId)
                .eq(RagChunk::getRecordStatus, 1)
                .orderByAsc(RagChunk::getChunkNo));
        List<RagViews.DocumentSummary> summaries = buildSummaries(List.of(document));
        return new RagViews.DocumentDetail(summaries.get(0), document.getCleanText(),
                chunks.stream().map(this::toChunkView).toList(), parseMetadata(document.getMetadataJson()));
    }

    public RagViews.DocumentDetail review(Long documentId, String reviewStatus, String comment,
                                          Long reviewerId) {
        RagDocument document = requireDocument(documentId);
        String status = reviewStatus == null ? "" : reviewStatus.trim().toUpperCase();
        if (!REVIEW_STATUSES.contains(status)) {
            throw new BizException(ErrorCode.VALIDATION, "reviewStatus 仅支持 APPROVED/REJECTED/PENDING");
        }
        if ("APPROVED".equals(status)) {
            requireSource(document.getSourceId());
            List<RagChunk> chunks = chunkMapper.selectList(Wrappers.<RagChunk>lambdaQuery()
                    .eq(RagChunk::getDocumentId, documentId)
                    .eq(RagChunk::getRecordStatus, 1)
                    .orderByAsc(RagChunk::getChunkNo));
            if (chunks.isEmpty()) {
                throw new BizException(ErrorCode.CONFLICT, "文档没有可检索分段，无法审核通过");
            }
            String model = embeddingService.configuredModel();
            String version = embeddingService.configuredVersion();
            boolean needEmbedding = chunks.stream().anyMatch(chunk -> chunk.getEmbeddingJson() == null
                    || !model.equals(chunk.getEmbeddingModel())
                    || !version.equals(chunk.getEmbeddingVersion()));
            if (needEmbedding) {
                List<EmbeddingResult> embeddings = embeddingService.embedDocumentsStrict(
                        chunks.stream().map(RagChunk::getContent).toList());
                for (int i = 0; i < chunks.size(); i++) {
                    EmbeddingResult embedding = embeddings.get(i);
                    RagChunk chunk = chunks.get(i);
                    chunk.setEmbeddingJson(embeddingService.toJson(embedding.vector()));
                    chunk.setEmbeddingModel(embedding.model());
                    chunk.setEmbeddingVersion(embedding.version());
                    chunk.setEmbeddingDim(embedding.dimension());
                    chunkMapper.updateById(chunk);
                }
            }
        }
        document.setReviewStatus(status);
        document.setReviewComment(comment);
        document.setReviewedBy(reviewerId);
        document.setReviewedAt(LocalDateTime.now());
        documentMapper.updateById(document);
        invalidateIndexes();
        log.info("RAG 文档审核 documentId={} status={} reviewer={}", documentId, status, reviewerId);
        return detail(documentId);
    }

    public void disable(Long documentId) {
        RagDocument document = requireDocument(documentId);
        document.setRecordStatus(0);
        document.setReviewStatus("PENDING");
        documentMapper.updateById(document);
        invalidateIndexes();
        log.info("RAG 文档停用 documentId={}", documentId);
    }

    public RagViews.ReindexResult reindexAll() {
        List<RagDocument> documents = documentMapper.selectList(Wrappers.<RagDocument>lambdaQuery()
                .eq(RagDocument::getRecordStatus, 1)
                .orderByAsc(RagDocument::getDocumentId));
        if (documents.isEmpty()) {
            return new RagViews.ReindexResult(0, 0, embeddingService.configuredModel(),
                    embeddingService.configuredVersion());
        }
        List<RagChunk> chunks = chunkMapper.selectList(Wrappers.<RagChunk>lambdaQuery()
                .in(RagChunk::getDocumentId, documents.stream().map(RagDocument::getDocumentId).toList())
                .eq(RagChunk::getRecordStatus, 1)
                .orderByAsc(RagChunk::getChunkId));
        if (!chunks.isEmpty()) {
            List<EmbeddingResult> embeddings = embeddingService.embedDocumentsStrict(
                    chunks.stream().map(RagChunk::getContent).toList());
            for (int i = 0; i < chunks.size(); i++) {
                EmbeddingResult embedding = embeddings.get(i);
                RagChunk chunk = chunks.get(i);
                chunk.setEmbeddingJson(embeddingService.toJson(embedding.vector()));
                chunk.setEmbeddingModel(embedding.model());
                chunk.setEmbeddingVersion(embedding.version());
                chunk.setEmbeddingDim(embedding.dimension());
                chunkMapper.updateById(chunk);
            }
        }
        invalidateIndexes();
        String model = chunks.isEmpty() ? embeddingService.configuredModel()
                : chunks.get(0).getEmbeddingModel();
        String version = chunks.isEmpty() ? embeddingService.configuredVersion()
                : chunks.get(0).getEmbeddingVersion();
        log.info("RAG 向量重建完成 documents={} chunks={} model={}", documents.size(), chunks.size(), model);
        return new RagViews.ReindexResult(documents.size(), chunks.size(), model, version);
    }

    public List<RagViews.SourceOption> listSources() {
        return sourceMapper.selectList(Wrappers.<KnowledgeSource>lambdaQuery()
                        .eq(KnowledgeSource::getSourceStatus, 1)
                        .orderByAsc(KnowledgeSource::getSourceId))
                .stream()
                .map(source -> new RagViews.SourceOption(source.getSourceId(), source.getSourceName(),
                        source.getSourceType(), source.getPublisher(), source.getDocumentTitle(),
                        source.getDocumentNo(), source.getSourceUrl(), source.getRevisionDate(),
                        source.getLicenseNote()))
                .toList();
    }

    public long countApprovedDocuments() {
        return documentMapper.selectCount(Wrappers.<RagDocument>lambdaQuery()
                .eq(RagDocument::getReviewStatus, "APPROVED")
                .eq(RagDocument::getRecordStatus, 1));
    }

    public long countPendingDocuments() {
        return documentMapper.selectCount(Wrappers.<RagDocument>lambdaQuery()
                .eq(RagDocument::getReviewStatus, "PENDING")
                .eq(RagDocument::getRecordStatus, 1));
    }

    public long countApprovedChunks(List<Long> approvedDocumentIds) {
        if (approvedDocumentIds.isEmpty()) {
            return 0;
        }
        return chunkMapper.selectCount(Wrappers.<RagChunk>lambdaQuery()
                .in(RagChunk::getDocumentId, approvedDocumentIds)
                .eq(RagChunk::getRecordStatus, 1));
    }

    public void invalidateIndexes() {
        bm25Retriever.invalidate();
        vectorRetriever.invalidate();
        dictionary.refresh();
    }

    private List<RagChunk> buildChunks(List<String> texts, DocumentMetadataExtractor.ExtractResult metadata) {
        List<EmbeddingResult> embeddings = embeddingService.embedDocumentsStrict(texts);
        List<RagChunk> chunks = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            String content = texts.get(i);
            EmbeddingResult embedding = embeddings.get(i);
            RagChunk chunk = new RagChunk();
            chunk.setChunkNo(i + 1);
            chunk.setContent(content);
            chunk.setContentHash(TextNormalizer.sha256(content));
            chunk.setCharCount(content.length());
            chunk.setTokenCount(tokenizer.tokenize(content).size());
            chunk.setEmbeddingJson(embeddingService.toJson(embedding.vector()));
            chunk.setEmbeddingModel(embedding.model());
            chunk.setEmbeddingVersion(embedding.version());
            chunk.setEmbeddingDim(embedding.dimension());
            chunk.setMetadataJson(chunkMetadata(metadata, i + 1));
            chunk.setRecordStatus(1);
            chunks.add(chunk);
        }
        return chunks;
    }

    private String chunkMetadata(DocumentMetadataExtractor.ExtractResult metadata, int chunkNo) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("chunkNo", chunkNo);
        map.put("docType", metadata.docType());
        map.put("applicableDrugId", metadata.applicableDrugId());
        map.put("applicableDrugNames", metadata.applicableDrugNames());
        return writeJson(map);
    }

    private String metadataJson(DocumentMetadataExtractor.ExtractResult metadata, String originalFileName,
                                String fileHash, Long userId, boolean ocrApplied) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("docType", metadata.docType());
        map.put("applicableDrugId", metadata.applicableDrugId());
        map.put("applicableDrugNames", metadata.applicableDrugNames());
        map.put("originalFileName", originalFileName);
        map.put("fileHash", fileHash);
        map.put("uploadedBy", userId);
        map.put("parser", "text/docx/pdf");
        if (ocrApplied) {
            map.put("ocr", true);
            map.put("ocrNote", "OCR 提取，低置信度，需人工逐字核对");
        }
        return writeJson(map);
    }

    private String writeJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            throw new IllegalStateException("元数据序列化失败", ex);
        }
    }

    private Map<String, Object> parseMetadata(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private List<RagViews.DocumentSummary> buildSummaries(List<RagDocument> documents) {
        if (documents.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = documents.stream().map(RagDocument::getDocumentId).collect(Collectors.toSet());
        Map<Long, List<RagChunk>> chunksByDocument = chunkMapper.selectList(Wrappers.<RagChunk>lambdaQuery()
                        .in(RagChunk::getDocumentId, ids)
                        .eq(RagChunk::getRecordStatus, 1))
                .stream().collect(Collectors.groupingBy(RagChunk::getDocumentId));
        Set<Long> sourceIds = documents.stream().map(RagDocument::getSourceId).collect(Collectors.toSet());
        Map<Long, KnowledgeSource> sources = sourceMapper.selectBatchIds(sourceIds).stream()
                .collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity(), (a, b) -> a));
        return documents.stream().map(document -> {
            List<RagChunk> chunks = chunksByDocument.getOrDefault(document.getDocumentId(), List.of());
            RagChunk first = chunks.isEmpty() ? null : chunks.get(0);
            KnowledgeSource source = sources.get(document.getSourceId());
            return new RagViews.DocumentSummary(document.getDocumentId(), document.getDocumentTitle(),
                    document.getDocType(), document.getSourceId(),
                    source == null ? null : source.getSourceName(), document.getApplicableDrugId(),
                    document.getApplicableDrugNames(), document.getPublishDate(),
                    document.getRevisionDate(), document.getVersion(), document.getPreviousDocumentId(),
                    document.getReviewStatus(), document.getReviewComment(), document.getReviewedBy(),
                    document.getReviewedAt(), document.getOriginalFileName(), document.getFileHash(),
                    document.getFileSize(), chunks.size(), first == null ? null : first.getEmbeddingModel(),
                    first == null ? null : first.getEmbeddingVersion(), document.getRecordStatus(),
                    document.getCreatedAt(), document.getUpdatedAt());
        }).toList();
    }

    private RagViews.ChunkView toChunkView(RagChunk chunk) {
        return new RagViews.ChunkView(chunk.getChunkId(), chunk.getChunkNo(), chunk.getContent(),
                chunk.getCharCount(), chunk.getTokenCount(), chunk.getEmbeddingModel(),
                chunk.getEmbeddingVersion(), chunk.getEmbeddingDim(), chunk.getRecordStatus());
    }

    private KnowledgeSource requireSource(Long sourceId) {
        KnowledgeSource source = sourceId == null ? null : sourceMapper.selectById(sourceId);
        if (source == null) {
            throw new BizException(ErrorCode.VALIDATION, "知识来源不存在");
        }
        if (source.getSourceStatus() == null || source.getSourceStatus() != 1) {
            throw new BizException(ErrorCode.VALIDATION, "知识来源已停用，不能用于正式文档");
        }
        return source;
    }

    private RagDocument requireDocument(Long documentId) {
        RagDocument document = documentId == null ? null : documentMapper.selectById(documentId);
        if (document == null || document.getRecordStatus() == null || document.getRecordStatus() != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "RAG 文档不存在或已停用");
        }
        return document;
    }

    private RagDocument latestVersion(String title, Long sourceId) {
        return documentMapper.selectOne(Wrappers.<RagDocument>lambdaQuery()
                .eq(RagDocument::getDocumentTitle, title)
                .eq(RagDocument::getSourceId, sourceId)
                .orderByDesc(RagDocument::getDocumentId)
                .last("LIMIT 1"));
    }

    private String nextVersion(RagDocument latest) {
        if (latest == null || latest.getVersion() == null) {
            return "v1";
        }
        String value = latest.getVersion().trim();
        if (value.matches("v\\d+")) {
            return "v" + (Integer.parseInt(value.substring(1)) + 1);
        }
        long count = documentMapper.selectCount(Wrappers.<RagDocument>lambdaQuery()
                .eq(RagDocument::getDocumentTitle, latest.getDocumentTitle())
                .eq(RagDocument::getSourceId, latest.getSourceId()));
        return "v" + (count + 1);
    }

    private String saveOriginalFile(String originalFileName, byte[] bytes) {
        if (originalFileName == null || originalFileName.isBlank()) {
            return null;
        }
        try {
            Path directory = Paths.get(properties.getUploadDir()).toAbsolutePath().normalize();
            Files.createDirectories(directory);
            String safeName = originalFileName.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
            Path target = directory.resolve(UUID.randomUUID() + "_" + safeName);
            Files.write(target, bytes);
            return target.toString();
        } catch (IOException ex) {
            throw new BizException(ErrorCode.INTERNAL, "原始文件保存失败");
        }
    }

    private void deleteQuietly(String path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(Paths.get(path));
        } catch (IOException ex) {
            log.warn("清理上传文件失败 path={}：{}", path, ex.getMessage());
        }
    }
}
