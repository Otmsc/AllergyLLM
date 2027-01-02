package com.allergyllm.platform.rag.retrieval;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.RagChunkMapper;
import com.allergyllm.platform.mapper.RagDocumentMapper;
import com.allergyllm.platform.rag.RagChunk;
import com.allergyllm.platform.rag.RagDocument;
import com.allergyllm.platform.rag.RagProperties;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.embedding.EmbeddingResult;
import com.allergyllm.platform.rag.support.TextSnippet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 向量相似度检索。构建期把全部可检索分段的向量解析进不可变快照，查询期只做内存
 * 余弦比对，不再每次查询访问数据库。只比较与当前查询向量相同模型/版本的分段，
 * 避免模型切换后混用向量。
 */
@Component
public class VectorRetriever {

    private static final Logger log = LoggerFactory.getLogger(VectorRetriever.class);

    private final RagDocumentMapper documentMapper;
    private final RagChunkMapper chunkMapper;
    private final KnowledgeSourceMapper sourceMapper;
    private final RagProperties properties;
    private final ObjectMapper objectMapper;

    private volatile VectorSnapshot snapshot;

    public VectorRetriever(RagDocumentMapper documentMapper, RagChunkMapper chunkMapper,
                           KnowledgeSourceMapper sourceMapper, RagProperties properties,
                           ObjectMapper objectMapper) {
        this.documentMapper = documentMapper;
        this.chunkMapper = chunkMapper;
        this.sourceMapper = sourceMapper;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public void invalidate() {
        snapshot = null;
    }

    /**
     * 预热/重建：先在局部构建完整新快照，再一次性替换 volatile 引用，
     * 构建期间旧快照（若有）继续对外服务，检索侧永远读到不可变快照。
     */
    public int warmup() {
        long start = System.currentTimeMillis();
        VectorSnapshot fresh = build();
        this.snapshot = fresh;
        int entries = fresh.entries().size();
        log.info("向量快照预热完成 entries={} elapsedMs={}", entries, System.currentTimeMillis() - start);
        return entries;
    }

    public List<RetrievalHit> retrieve(EmbeddingResult queryEmbedding,
                                       List<RagViews.EntityItem> entities,
                                       int topN, Bm25Retriever.RagSearchFilter filter,
                                       Double requestedMinScore) {
        if (queryEmbedding == null || queryEmbedding.vector() == null
                || queryEmbedding.vector().length == 0) {
            return List.of();
        }
        VectorSnapshot current = snapshot();
        if (current.entries().isEmpty()) {
            return List.of();
        }
        double minScore = requestedMinScore != null ? requestedMinScore
                : properties.getEmbedding().getMinScore() >= 0
                ? properties.getEmbedding().getMinScore()
                : ("REMOTE".equals(queryEmbedding.provider()) ? 0.30 : 0.10);

        List<ScoredChunk> scored = new ArrayList<>();
        for (VectorEntry entry : current.entries()) {
            RagChunk chunk = entry.chunk();
            if (!Objects.equals(chunk.getEmbeddingModel(), queryEmbedding.model())
                    || !Objects.equals(chunk.getEmbeddingVersion(), queryEmbedding.version())) {
                continue;
            }
            RagDocument document = entry.document();
            if (!filter.accepts(document)) {
                continue;
            }
            float[] vector = entry.vector();
            if (vector.length != queryEmbedding.vector().length) {
                continue;
            }
            double score = cosine(queryEmbedding.vector(), vector);
            if (score < minScore) {
                continue;
            }
            EntityMatch match = matchEntities(document, chunk.getContent(), entities);
            scored.add(new ScoredChunk(chunk, document, entry.source(), score, match));
        }
        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed()
                .thenComparing(item -> item.chunk().getChunkId()));
        return scored.stream().limit(topN).map(this::toHit).toList();
    }

    private VectorSnapshot snapshot() {
        VectorSnapshot current = snapshot;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (snapshot == null) {
                snapshot = build();
            }
            return snapshot;
        }
    }

    private VectorSnapshot build() {
        List<RagDocument> documents = documentMapper.selectList(Wrappers.<RagDocument>lambdaQuery()
                .in(RagDocument::getReviewStatus, List.of("APPROVED", "PENDING"))
                .eq(RagDocument::getRecordStatus, 1)
                .orderByAsc(RagDocument::getDocumentId));
        if (documents.isEmpty()) {
            return new VectorSnapshot(List.of());
        }
        Set<Long> documentIds = documents.stream().map(RagDocument::getDocumentId)
                .collect(Collectors.toSet());
        List<RagChunk> chunks = chunkMapper.selectList(Wrappers.<RagChunk>lambdaQuery()
                .in(RagChunk::getDocumentId, documentIds)
                .eq(RagChunk::getRecordStatus, 1)
                .isNotNull(RagChunk::getEmbeddingJson)
                .orderByAsc(RagChunk::getChunkId));
        Map<Long, RagDocument> documentById = documents.stream()
                .collect(Collectors.toMap(RagDocument::getDocumentId, Function.identity(), (a, b) -> a));
        Map<Long, KnowledgeSource> sources = loadSources(documents);
        List<VectorEntry> entries = new ArrayList<>();
        for (RagChunk chunk : chunks) {
            RagDocument document = documentById.get(chunk.getDocumentId());
            if (document == null) {
                continue;
            }
            float[] vector = parseVector(chunk);
            if (vector == null || vector.length == 0) {
                continue;
            }
            entries.add(new VectorEntry(document, chunk, sources.get(document.getSourceId()), vector));
        }
        return new VectorSnapshot(List.copyOf(entries));
    }

    private EntityMatch matchEntities(RagDocument document, String content,
                                      List<RagViews.EntityItem> entities) {
        Set<String> matched = new LinkedHashSet<>();
        boolean exact = false;
        String structured = document.getDocumentTitle() + "\n"
                + (document.getApplicableDrugNames() == null ? "" : document.getApplicableDrugNames());
        String haystack = structured + "\n" + content;
        for (RagViews.EntityItem entity : entities) {
            if (entity.name() != null && entity.name().length() >= 2 && haystack.contains(entity.name())) {
                matched.add(entity.name());
                boolean titleHit = structured.contains(entity.name());
                boolean drugIdHit = "DRUG".equals(entity.type()) && entity.id() != null
                        && entity.id().equals(document.getApplicableDrugId());
                if (titleHit || drugIdHit) {
                    exact = true;
                }
            }
        }
        return new EntityMatch(List.copyOf(matched), exact);
    }

    private RetrievalHit toHit(ScoredChunk scored) {
        RagChunk chunk = scored.chunk();
        RagDocument document = scored.document();
        KnowledgeSource source = scored.source();
        String snippet = TextSnippet.of(chunk.getContent(), scored.match().names(), 260);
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
                snippet, 0, scored.score(), scored.match().exact(), scored.match().names());
    }

    private float[] parseVector(RagChunk chunk) {
        try {
            return objectMapper.readValue(chunk.getEmbeddingJson(), float[].class);
        } catch (Exception ex) {
            log.warn("分段向量解析失败 chunkId={}：{}", chunk.getChunkId(), ex.getMessage());
            return null;
        }
    }

    private double cosine(float[] left, float[] right) {
        double dot = 0;
        double leftNorm = 0;
        double rightNorm = 0;
        for (int i = 0; i < left.length; i++) {
            dot += left[i] * right[i];
            leftNorm += left[i] * left[i];
            rightNorm += right[i] * right[i];
        }
        if (leftNorm <= 0 || rightNorm <= 0) {
            return 0;
        }
        return Math.max(-1, Math.min(1, dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm))));
    }

    private Map<Long, KnowledgeSource> loadSources(List<RagDocument> documents) {
        Set<Long> ids = documents.stream().map(RagDocument::getSourceId)
                .filter(id -> id != null).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return sourceMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity(), (a, b) -> a));
    }

    private record ScoredChunk(RagChunk chunk, RagDocument document, KnowledgeSource source,
                               double score, EntityMatch match) {
    }

    private record EntityMatch(List<String> names, boolean exact) {
    }

    private record VectorEntry(RagDocument document, RagChunk chunk, KnowledgeSource source,
                               float[] vector) {
    }

    private record VectorSnapshot(List<VectorEntry> entries) {
    }
}
