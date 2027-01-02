package com.allergyllm.platform.rag;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.rag.dto.RagSearchRequest;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.embedding.EmbeddingResult;
import com.allergyllm.platform.rag.embedding.EmbeddingService;
import com.allergyllm.platform.rag.query.ConflictDetector;
import com.allergyllm.platform.rag.query.DrugEntityGuard;
import com.allergyllm.platform.rag.query.QueryUnderstandingService;
import com.allergyllm.platform.rag.query.RagGraphEnhancer;
import com.allergyllm.platform.rag.retrieval.Bm25Retriever;
import com.allergyllm.platform.rag.retrieval.FusedHit;
import com.allergyllm.platform.rag.retrieval.RetrievalHit;
import com.allergyllm.platform.rag.retrieval.RrfFusionService;
import com.allergyllm.platform.rag.retrieval.VectorRetriever;
import com.allergyllm.platform.security.AuthUser;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RagSearchService {

    private final QueryUnderstandingService queryUnderstandingService;
    private final EmbeddingService embeddingService;
    private final Bm25Retriever bm25Retriever;
    private final VectorRetriever vectorRetriever;
    private final RrfFusionService fusionService;
    private final RagGraphEnhancer graphEnhancer;
    private final ConflictDetector conflictDetector;
    private final DrugEntityGuard drugEntityGuard;
    private final RagProperties properties;

    public RagSearchService(QueryUnderstandingService queryUnderstandingService,
                            EmbeddingService embeddingService, Bm25Retriever bm25Retriever,
                            VectorRetriever vectorRetriever, RrfFusionService fusionService,
                            RagGraphEnhancer graphEnhancer, ConflictDetector conflictDetector,
                            DrugEntityGuard drugEntityGuard, RagProperties properties) {
        this.queryUnderstandingService = queryUnderstandingService;
        this.embeddingService = embeddingService;
        this.bm25Retriever = bm25Retriever;
        this.vectorRetriever = vectorRetriever;
        this.fusionService = fusionService;
        this.graphEnhancer = graphEnhancer;
        this.conflictDetector = conflictDetector;
        this.drugEntityGuard = drugEntityGuard;
        this.properties = properties;
    }

    public RagViews.RagSearchResponse search(AuthUser user, RagSearchRequest request) {
        boolean includeUnreviewed = Boolean.TRUE.equals(request.includeUnreviewed());
        if (includeUnreviewed && !"ADMIN".equals(user.roleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可检索未审核文档或关系");
        }
        boolean bm25Enabled = properties.getFusion().isBm25Enabled();
        boolean vectorEnabled = properties.getFusion().isVectorEnabled();
        if (!bm25Enabled && !vectorEnabled) {
            throw new BizException(ErrorCode.VALIDATION, "BM25 与向量检索通道不能同时关闭");
        }
        int topK = request.topK() == null ? properties.getDefaultTopK()
                : Math.min(Math.max(request.topK(), 1), properties.getMaxTopK());
        int candidateK = Math.min(Math.max(topK * 5, 20), properties.getMaxCandidates());
        Bm25Retriever.RagSearchFilter filter = new Bm25Retriever.RagSearchFilter(
                request.docType(), request.drugId(), includeUnreviewed);

        QueryUnderstandingService.QueryUnderstanding query =
                queryUnderstandingService.understand(request.query());
        // DEC-069 消融评测：向量通道关闭时不发起 Embedding 调用，占位结果标记 DISABLED
        EmbeddingResult queryEmbedding = vectorEnabled
                ? embeddingService.embedQuery(query.rewritten())
                : new EmbeddingResult(new float[0], "disabled", "disabled", 0, "DISABLED", false);
        double vectorMinScore = resolveVectorMinScore(request.minVectorScore(), queryEmbedding);

        List<RetrievalHit> bm25Hits = bm25Enabled
                ? bm25Retriever.retrieve(query, candidateK, filter) : List.of();
        List<RetrievalHit> vectorHits = vectorEnabled
                ? vectorRetriever.retrieve(queryEmbedding, query.entities(), candidateK, filter, vectorMinScore)
                : List.of();
        List<FusedHit> fused = fusionService.fuse(bm25Hits, vectorHits, topK,
                !query.entities().isEmpty());
        List<RagViews.DocumentHit> documents = fused.stream().map(this::toDocumentHit).toList();
        List<RagViews.RelationItem> relations = graphEnhancer.enhance(query.entities(),
                includeUnreviewed);

        ConflictDetector.Result conflict = conflictDetector.detect(documents, query.entities());
        double topScore = topScore(documents);
        double coverage = coverage(query.entities(), documents);
        long formalRelations = relations.stream().filter(RagViews.RelationItem::formal).count();
        String level = confidenceLevel(documents, topScore, coverage, formalRelations, conflict.detected());
        boolean insufficient = insufficient(documents, topScore, coverage, formalRelations);
        // B2 库外药名守卫：语义/子串误召回的库外药名（BUG-045），在无图谱关系且零覆盖时诚实拒答
        if (!insufficient && formalRelations == 0 && coverage == 0
                && drugEntityGuard.isOutOfKnowledgeDrug(query.cleaned(), query.entities(), documents)) {
            insufficient = true;
            level = "INSUFFICIENT";
        }
        String reason = reason(documents, relations, topScore, insufficient, queryEmbedding);

        RagViews.Confidence confidence = new RagViews.Confidence(level, round(topScore), round(coverage),
                documents.size(), relations.size(), bm25Hits.size(), vectorHits.size(), documents.size(),
                conflict.detected(), conflict.notes(), reason, queryEmbedding.provider(),
                queryEmbedding.model(), queryEmbedding.version(), queryEmbedding.dimension(),
                queryEmbedding.fallback(), properties.getFusion().getBm25Weight(),
                properties.getFusion().getVectorWeight(), properties.getFusion().getRrfK(),
                vectorMinScore, vectorEnabled
                        ? "MySQL ai_rag_chunk.embedding_json（余弦相似度）"
                        : "DISABLED（向量通道已关闭）");

        List<RagViews.EvidenceItem> evidence = mergeEvidence(documents, relations);
        return new RagViews.RagSearchResponse(request.query(), query.rewritten(), documents,
                query.entities(), relations, evidence, confidence, insufficient);
    }

    private double resolveVectorMinScore(Double requested, EmbeddingResult embedding) {
        if (requested != null) {
            return requested;
        }
        if (properties.getEmbedding().getMinScore() >= 0) {
            return properties.getEmbedding().getMinScore();
        }
        return "REMOTE".equals(embedding.provider()) ? 0.30 : 0.10;
    }

    private RagViews.DocumentHit toDocumentHit(FusedHit fused) {
        RetrievalHit hit = fused.hit();
        return new RagViews.DocumentHit(hit.documentId(), hit.chunkId(), hit.chunkNo(), hit.title(),
                hit.docType(), hit.applicableDrugId(), hit.applicableDrugNames(), hit.sourceId(),
                hit.sourceName(), hit.sourceType(), hit.publisher(), hit.documentTitle(), hit.sourceUrl(),
                hit.publishDate(), hit.revisionDate(), hit.version(), hit.reviewStatus(),
                "APPROVED".equals(hit.reviewStatus()), hit.snippet(), round(fused.score()),
                round(fused.bm25Score()), round(fused.vectorScore()), fused.retrievalSources(),
                fused.matchedEntities());
    }

    private List<RagViews.EvidenceItem> mergeEvidence(List<RagViews.DocumentHit> documents,
                                                      List<RagViews.RelationItem> relations) {
        Map<String, RagViews.EvidenceItem> unique = new LinkedHashMap<>();
        for (RagViews.DocumentHit document : documents) {
            RagViews.EvidenceItem evidence = new RagViews.EvidenceItem("RAG_DOCUMENT",
                    document.documentId(), document.chunkId(), document.sourceId(), document.sourceName(),
                    document.sourceType(), document.publisher(), document.documentTitle(), null,
                    document.sourceUrl(), document.revisionDate(), null, "RAG_DOCUMENT",
                    document.documentId(), document.reviewStatus(), document.formal());
            unique.putIfAbsent(evidenceKey(evidence), evidence);
        }
        for (RagViews.RelationItem relation : relations) {
            RagViews.EvidenceItem source = relation.source();
            if (source == null) {
                continue;
            }
            unique.putIfAbsent(evidenceKey(source), source);
        }
        List<RagViews.EvidenceItem> evidence = new ArrayList<>(unique.values());
        evidence.sort(Comparator.comparing((RagViews.EvidenceItem item) -> !item.formal())
                .thenComparing(item -> item.documentId() == null ? Long.MAX_VALUE : item.documentId())
                .thenComparing(item -> item.sourceId() == null ? Long.MAX_VALUE : item.sourceId()));
        return evidence.size() > 60 ? evidence.subList(0, 60) : evidence;
    }

    private String evidenceKey(RagViews.EvidenceItem evidence) {
        return evidence.evidenceType() + ":" + evidence.sourceId() + ":"
                + evidence.linkedEntityType() + ":" + evidence.linkedEntityId() + ":"
                + evidence.documentId();
    }

    private double topScore(List<RagViews.DocumentHit> documents) {
        double max = 0;
        for (RagViews.DocumentHit document : documents) {
            double bm25Normalized = 1 - Math.exp(-document.bm25Score() / 12.0);
            max = Math.max(max, Math.max(bm25Normalized, document.vectorScore()));
        }
        return max;
    }

    private double coverage(List<RagViews.EntityItem> entities, List<RagViews.DocumentHit> documents) {
        if (entities.isEmpty() || documents.isEmpty()) {
            return 0;
        }
        String haystack = documents.stream()
                .map(document -> document.title() + " " + (document.snippet() == null ? "" : document.snippet()))
                .reduce("", (left, right) -> left + " " + right);
        long found = entities.stream()
                .filter(entity -> entity.name() != null && haystack.contains(entity.name()))
                .count();
        return (double) found / entities.size();
    }

    private String confidenceLevel(List<RagViews.DocumentHit> documents, double topScore,
                                   double coverage, long formalRelations, boolean conflict) {
        if (documents.isEmpty() && formalRelations == 0) {
            return "INSUFFICIENT";
        }
        if (documents.isEmpty()) {
            return "MEDIUM";
        }
        String level;
        if (topScore >= properties.getFusion().getHighThreshold()
                && (coverage >= 0.5 || formalRelations > 0)) {
            level = "HIGH";
        } else if (topScore >= properties.getFusion().getMediumThreshold() || formalRelations > 0) {
            level = "MEDIUM";
        } else {
            level = "LOW";
        }
        if (conflict && "HIGH".equals(level)) {
            return "MEDIUM";
        }
        return level;
    }

    private boolean insufficient(List<RagViews.DocumentHit> documents, double topScore,
                                 double coverage, long formalRelations) {
        if (documents.isEmpty() && formalRelations == 0) {
            return true;
        }
        return formalRelations == 0 && coverage == 0
                && topScore < properties.getFusion().getMediumThreshold();
    }

    private String reason(List<RagViews.DocumentHit> documents, List<RagViews.RelationItem> relations,
                          double topScore, boolean insufficient, EmbeddingResult embedding) {
        String ablation = ablationSuffix();
        if (insufficient) {
            return "未检索到足够的已审核证据，不能据此判断用药安全；未命中不等于安全。" + ablation;
        }
        long formalRelations = relations.stream().filter(RagViews.RelationItem::formal).count();
        String base = "命中 " + documents.size() + " 篇已审核文档、" + formalRelations
                + " 条已审核图谱关系；最高相关度 " + String.format("%.3f", topScore) + "。";
        if ("DISABLED".equals(embedding.provider())) {
            return base + ablation;
        }
        if (embedding.fallback()) {
            return base + " 远程 Embedding 不可用，本次使用本地哈希向量降级，语义召回可能受限。";
        }
        if ("LOCAL_HASH".equals(embedding.provider())) {
            return base + " 当前未配置远程 Embedding，使用本地哈希向量，仅支持词面相近召回。";
        }
        return base + ablation;
    }

    private String ablationSuffix() {
        StringBuilder suffix = new StringBuilder();
        if (!properties.getFusion().isBm25Enabled()) {
            suffix.append(" 本次为消融评测：BM25 通道已关闭。");
        }
        if (!properties.getFusion().isVectorEnabled()) {
            suffix.append(" 本次为消融评测：向量通道已关闭。");
        }
        return suffix.toString();
    }

    private double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
