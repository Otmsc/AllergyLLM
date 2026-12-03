package com.hnucm.allergy.rag.retrieval;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.knowledge.KnowledgeSource;
import com.hnucm.allergy.mapper.KnowledgeSourceMapper;
import com.hnucm.allergy.mapper.RagChunkMapper;
import com.hnucm.allergy.mapper.RagDocumentMapper;
import com.hnucm.allergy.rag.RagChunk;
import com.hnucm.allergy.rag.RagDocument;
import com.hnucm.allergy.rag.RagProperties;
import com.hnucm.allergy.rag.dto.RagViews;
import com.hnucm.allergy.rag.embedding.EmbeddingResult;
import com.hnucm.allergy.rag.support.TextSnippet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 向量相似度检索。只比较与当前查询向量相同模型/版本的分段，避免模型切换后混用向量。
 */
@Component
public class VectorRetriever {

    private static final Logger log = LoggerFactory.getLogger(VectorRetriever.class);

    private final RagDocumentMapper documentMapper;
    private final RagChunkMapper chunkMapper;
    private final KnowledgeSourceMapper sourceMapper;
    private final RagProperties properties;
    private final ObjectMapper objectMapper;
    private final Map<String, float[]> vectorCache = new ConcurrentHashMap<>();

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
        vectorCache.clear();
    }

    public List<RetrievalHit> retrieve(EmbeddingResult queryEmbedding,
                                       List<RagViews.EntityItem> entities,
                                       int topN, Bm25Retriever.RagSearchFilter filter,
                                       Double requestedMinScore) {
        if (queryEmbedding == null || queryEmbedding.vector() == null
                || queryEmbedding.vector().length == 0) {
            return List.of();
        }
        List<RagDocument> documents = documentMapper.selectList(Wrappers.<RagDocument>lambdaQuery()
                .in(RagDocument::getReviewStatus, List.of("APPROVED", "PENDING"))
                .eq(RagDocument::getRecordStatus, 1)
                .orderByAsc(RagDocument::getDocumentId));
        documents = documents.stream().filter(filter::accepts).toList();
        if (documents.isEmpty()) {
            return List.of();
        }
        Set<Long> documentIds = documents.stream().map(RagDocument::getDocumentId)
                .collect(Collectors.toSet());
        List<RagChunk> chunks = chunkMapper.selectList(Wrappers.<RagChunk>lambdaQuery()
                .in(RagChunk::getDocumentId, documentIds)
                .eq(RagChunk::getRecordStatus, 1)
                .eq(RagChunk::getEmbeddingModel, queryEmbedding.model())
                .eq(RagChunk::getEmbeddingVersion, queryEmbedding.version())
                .isNotNull(RagChunk::getEmbeddingJson)
                .orderByAsc(RagChunk::getChunkId));
        if (chunks.isEmpty()) {
            return List.of();
        }
        Map<Long, RagDocument> documentById = documents.stream()
                .collect(Collectors.toMap(RagDocument::getDocumentId, Function.identity(), (a, b) -> a));
        Map<Long, KnowledgeSource> sources = loadSources(documents);
        double minScore = requestedMinScore != null ? requestedMinScore
                : properties.getEmbedding().getMinScore() >= 0
                ? properties.getEmbedding().getMinScore()
                : ("REMOTE".equals(queryEmbedding.provider()) ? 0.30 : 0.10);

        List<ScoredChunk> scored = new ArrayList<>();
        for (RagChunk chunk : chunks) {
            float[] vector = parseVector(chunk);
            if (vector == null || vector.length != queryEmbedding.vector().length) {
                continue;
            }
            double score = cosine(queryEmbedding.vector(), vector);
            if (score < minScore) {
                continue;
            }
            RagDocument document = documentById.get(chunk.getDocumentId());
            if (document == null) {
                continue;
            }
            EntityMatch match = matchEntities(document, chunk.getContent(), entities);
            scored.add(new ScoredChunk(chunk, document, sources.get(document.getSourceId()),
                    score, match));
        }
        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed()
                .thenComparing(item -> item.chunk().getChunkId()));
        return scored.stream().limit(topN).map(this::toHit).toList();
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
        String key = chunk.getChunkId() + ":" + chunk.getEmbeddingModel() + ":"
                + chunk.getEmbeddingVersion();
        float[] cached = vectorCache.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            float[] vector = objectMapper.readValue(chunk.getEmbeddingJson(), float[].class);
            vectorCache.put(key, vector);
            return vector;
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
}
