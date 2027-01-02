package com.allergyllm.platform.rag.retrieval;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.RagChunkMapper;
import com.allergyllm.platform.mapper.RagDocumentMapper;
import com.allergyllm.platform.rag.RagChunk;
import com.allergyllm.platform.rag.RagDocument;
import com.allergyllm.platform.rag.RagProperties;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.query.QueryUnderstandingService;
import com.allergyllm.platform.rag.support.TextSnippet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * BM25 关键词检索。对药名/成分/过敏原实体做结构化加权，确保精确匹配不被语义召回淹没。
 */
@Component
public class Bm25Retriever {

    private static final Logger log = LoggerFactory.getLogger(Bm25Retriever.class);

    private final RagDocumentMapper documentMapper;
    private final RagChunkMapper chunkMapper;
    private final KnowledgeSourceMapper sourceMapper;
    private final ChineseTokenizer tokenizer;
    private final RagProperties properties;

    private volatile IndexSnapshot index;

    public Bm25Retriever(RagDocumentMapper documentMapper, RagChunkMapper chunkMapper,
                         KnowledgeSourceMapper sourceMapper, ChineseTokenizer tokenizer,
                         RagProperties properties) {
        this.documentMapper = documentMapper;
        this.chunkMapper = chunkMapper;
        this.sourceMapper = sourceMapper;
        this.tokenizer = tokenizer;
        this.properties = properties;
    }

    public void invalidate() {
        index = null;
    }

    /**
     * 预热/重建索引：先在局部构建完整新快照，再一次性替换 volatile 引用，
     * 构建期间旧索引（若有）继续对外服务，检索侧永远读到不可变快照。
     */
    public int warmup() {
        long start = System.currentTimeMillis();
        IndexSnapshot fresh = build();
        this.index = fresh;
        int entries = fresh.entries().size();
        log.info("BM25 索引预热完成 entries={} elapsedMs={}", entries, System.currentTimeMillis() - start);
        return entries;
    }

    public List<RetrievalHit> retrieve(QueryUnderstandingService.QueryUnderstanding query,
                                       int topN, RagSearchFilter filter) {
        IndexSnapshot snapshot = index();
        if (snapshot.entries().isEmpty()) {
            return List.of();
        }
        List<String> queryTokens = new ArrayList<>(tokenizer.tokenize(query.rewritten()));
        for (RagViews.EntityItem entity : query.entities()) {
            queryTokens.addAll(tokenizer.tokenize(entity.name()));
        }
        Map<Long, Double> baseScores = snapshot.index().score(queryTokens);
        List<ScoredEntry> scored = new ArrayList<>();

        for (IndexedEntry entry : snapshot.entries()) {
            RagDocument document = entry.document();
            if (!filter.accepts(document)) {
                continue;
            }
            double base = baseScores.getOrDefault(entry.chunk().getChunkId(), 0.0);
            Boost boost = structuredBoost(entry, query.entities());
            if (base <= 0 && boost.score() <= 0) {
                continue;
            }
            double finalScore = base + boost.score();
            String snippet = TextSnippet.of(entry.chunk().getContent(),
                    snippetKeywords(query, boost.matchedEntities()), 260);
            scored.add(new ScoredEntry(entry, finalScore, boost.exact(), boost.matchedEntities(), snippet));
        }
        scored.sort(Comparator.comparingDouble(ScoredEntry::score).reversed()
                .thenComparing(entry -> entry.entry().document().getDocumentId()));

        return scored.stream().limit(topN).map(this::toHit).toList();
    }

    private Boost structuredBoost(IndexedEntry entry, List<RagViews.EntityItem> entities) {
        RagProperties.Bm25 config = properties.getBm25();
        double score = 0;
        boolean exact = false;
        Set<String> matched = new LinkedHashSet<>();
        String content = entry.chunk().getContent();
        String title = entry.document().getDocumentTitle();
        String drugNames = entry.document().getApplicableDrugNames();
        String structured = title + "\n" + (drugNames == null ? "" : drugNames);
        String haystack = structured + "\n" + content;

        for (RagViews.EntityItem entity : entities) {
            boolean contentHit = contains(haystack, entity.name());
            boolean structuredHit = contains(structured, entity.name());
            switch (entity.type()) {
                case "DRUG" -> {
                    boolean idHit = entity.id() != null
                            && entity.id().equals(entry.document().getApplicableDrugId());
                    if (idHit) {
                        score += config.getDrugExactBoost();
                        exact = true;
                        matched.add(entity.name());
                    } else if (contentHit) {
                        score += config.getDrugExactBoost() / 2;
                        matched.add(entity.name());
                        exact = exact || structuredHit;
                    }
                }
                case "INGREDIENT" -> {
                    if (contentHit) {
                        score += config.getIngredientExactBoost();
                        matched.add(entity.name());
                        exact = exact || structuredHit;
                    }
                }
                case "ALLERGEN" -> {
                    if (contentHit) {
                        score += config.getAllergenExactBoost();
                        matched.add(entity.name());
                        exact = exact || structuredHit;
                    }
                }
                case "CATEGORY" -> {
                    if (contentHit) {
                        score += config.getCategoryExactBoost();
                        matched.add(entity.name());
                        exact = exact || structuredHit;
                    }
                }
                default -> {
                }
            }
        }
        return new Boost(score, exact, List.copyOf(matched));
    }

    private boolean contains(String text, String name) {
        return name != null && name.length() >= 2 && text.contains(name);
    }

    private List<String> snippetKeywords(QueryUnderstandingService.QueryUnderstanding query,
                                         List<String> matchedEntities) {
        List<String> keywords = new ArrayList<>(matchedEntities);
        query.entities().stream().map(RagViews.EntityItem::name).limit(6).forEach(keywords::add);
        return keywords;
    }

    private RetrievalHit toHit(ScoredEntry scored) {
        IndexedEntry entry = scored.entry();
        RagDocument document = entry.document();
        RagChunk chunk = entry.chunk();
        KnowledgeSource source = entry.source();
        return new RetrievalHit(chunk.getChunkId(), document.getDocumentId(), chunk.getChunkNo(),
                document.getDocumentTitle(), document.getDocType(), document.getApplicableDrugId(),
                document.getApplicableDrugNames(), document.getSourceId(),
                source == null ? null : source.getSourceName(),
                source == null ? null : source.getSourceType(),
                source == null ? null : source.getPublisher(),
                source == null ? null : source.getDocumentTitle(),
                source == null ? null : source.getSourceUrl(),
                document.getPublishDate(), document.getRevisionDate(), document.getVersion(),
                document.getReviewStatus(), chunk.getContent(), chunk.getContentHash(),
                scored.snippet(), scored.score(), 0, scored.exact(), scored.matchedEntities());
    }

    private IndexSnapshot index() {
        IndexSnapshot current = index;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (index == null) {
                index = build();
            }
            return index;
        }
    }

    private IndexSnapshot build() {
        List<RagDocument> documents = documentMapper.selectList(Wrappers.<RagDocument>lambdaQuery()
                .in(RagDocument::getReviewStatus, List.of("APPROVED", "PENDING"))
                .eq(RagDocument::getRecordStatus, 1)
                .orderByAsc(RagDocument::getDocumentId));
        if (documents.isEmpty()) {
            return new IndexSnapshot(new Bm25Index(List.of(), 1.2, 0.75), List.of());
        }
        Set<Long> documentIds = documents.stream().map(RagDocument::getDocumentId)
                .collect(Collectors.toSet());
        List<RagChunk> chunks = chunkMapper.selectList(Wrappers.<RagChunk>lambdaQuery()
                .in(RagChunk::getDocumentId, documentIds)
                .eq(RagChunk::getRecordStatus, 1)
                .orderByAsc(RagChunk::getChunkId));
        Map<Long, KnowledgeSource> sources = loadSources(documents);
        Map<Long, RagDocument> documentById = documents.stream()
                .collect(Collectors.toMap(RagDocument::getDocumentId, Function.identity(), (a, b) -> a));

        List<IndexedEntry> entries = new ArrayList<>();
        List<Bm25Index.DocumentInput> inputs = new ArrayList<>();
        for (RagChunk chunk : chunks) {
            RagDocument document = documentById.get(chunk.getDocumentId());
            if (document == null) {
                continue;
            }
            IndexedEntry entry = new IndexedEntry(document, chunk, sources.get(document.getSourceId()));
            entries.add(entry);
            List<String> tokens = new ArrayList<>(tokenizer.tokenize(document.getDocumentTitle()));
            tokens.addAll(tokenizer.tokenize(document.getDocumentTitle()));
            tokens.addAll(tokenizer.tokenize(document.getApplicableDrugNames()));
            tokens.addAll(tokenizer.tokenize(chunk.getContent()));
            inputs.add(new Bm25Index.DocumentInput(chunk.getChunkId(), tokens));
        }
        Bm25Index bm25 = new Bm25Index(inputs, properties.getBm25().getK1(), properties.getBm25().getB());
        return new IndexSnapshot(bm25, List.copyOf(entries));
    }

    private Map<Long, KnowledgeSource> loadSources(List<RagDocument> documents) {
        Set<Long> sourceIds = documents.stream().map(RagDocument::getSourceId)
                .filter(id -> id != null).collect(Collectors.toSet());
        if (sourceIds.isEmpty()) {
            return Map.of();
        }
        return sourceMapper.selectBatchIds(sourceIds).stream()
                .collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity(), (a, b) -> a));
    }

    public record RagSearchFilter(String docType, Long drugId, boolean includeUnreviewed) {

        public boolean accepts(RagDocument document) {
            if (document == null || document.getRecordStatus() == null || document.getRecordStatus() != 1) {
                return false;
            }
            if ("REJECTED".equals(document.getReviewStatus())) {
                return false;
            }
            if (!includeUnreviewed && !"APPROVED".equals(document.getReviewStatus())) {
                return false;
            }
            if (docType != null && !docType.isBlank() && !docType.equalsIgnoreCase(document.getDocType())) {
                return false;
            }
            return drugId == null || drugId.equals(document.getApplicableDrugId());
        }
    }

    private record IndexedEntry(RagDocument document, RagChunk chunk, KnowledgeSource source) {
    }

    private record ScoredEntry(IndexedEntry entry, double score, boolean exact,
                               List<String> matchedEntities, String snippet) {
    }

    private record Boost(double score, boolean exact, List<String> matchedEntities) {
    }

    private record IndexSnapshot(Bm25Index index, List<IndexedEntry> entries) {
    }
}
