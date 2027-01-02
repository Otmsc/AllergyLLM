package com.allergyllm.platform.rag.retrieval;

import com.allergyllm.platform.rag.RagProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * RRF 融合：score = Σ weight/(k+rank)，再乘以来源权重与精确实体命中系数。
 * 融合后按内容哈希和文档去重，并过滤相对低质量结果。
 */
@Component
public class RrfFusionService {

    private final RagProperties properties;

    public RrfFusionService(RagProperties properties) {
        this.properties = properties;
    }

    public List<FusedHit> fuse(List<RetrievalHit> bm25Hits, List<RetrievalHit> vectorHits, int topK) {
        return fuse(bm25Hits, vectorHits, topK, false);
    }

    public List<FusedHit> fuse(List<RetrievalHit> bm25Hits, List<RetrievalHit> vectorHits,
                               int topK, boolean hasEntityAnchors) {
        Map<Long, MutableCandidate> candidates = new HashMap<>();
        for (int i = 0; i < bm25Hits.size(); i++) {
            RetrievalHit hit = bm25Hits.get(i);
            MutableCandidate candidate = candidates.computeIfAbsent(hit.chunkId(),
                    key -> new MutableCandidate(hit));
            candidate.bm25Rank = i + 1;
            candidate.bm25Score = hit.bm25Score();
            candidate.exact = candidate.exact || hit.exactEntityMatch();
            candidate.matchedEntities.addAll(hit.matchedEntities());
            candidate.retrievalSources.add("BM25");
        }
        for (int i = 0; i < vectorHits.size(); i++) {
            RetrievalHit hit = vectorHits.get(i);
            MutableCandidate candidate = candidates.computeIfAbsent(hit.chunkId(),
                    key -> new MutableCandidate(hit));
            candidate.vectorRank = i + 1;
            candidate.vectorScore = hit.vectorScore();
            candidate.exact = candidate.exact || hit.exactEntityMatch();
            candidate.matchedEntities.addAll(hit.matchedEntities());
            candidate.retrievalSources.add("VECTOR");
        }
        if (candidates.isEmpty()) {
            return List.of();
        }

        RagProperties.Fusion config = properties.getFusion();
        List<FusedHit> fused = new ArrayList<>();
        for (MutableCandidate candidate : candidates.values()) {
            double rrf = 0;
            if (candidate.bm25Rank > 0) {
                rrf += config.getBm25Weight() / (config.getRrfK() + candidate.bm25Rank);
            }
            if (candidate.vectorRank > 0) {
                rrf += config.getVectorWeight() / (config.getRrfK() + candidate.vectorRank);
            }
            double score = rrf * sourceWeight(candidate.hit.sourceType())
                    * (candidate.exact ? 1.5 : 1.0);
            fused.add(new FusedHit(candidate.hit, score, candidate.bm25Score, candidate.vectorScore,
                    List.copyOf(candidate.retrievalSources), List.copyOf(candidate.matchedEntities)));
        }
        fused.sort(Comparator.comparingDouble(FusedHit::score).reversed()
                .thenComparing(item -> item.hit().documentId()));

        double maxScore = fused.get(0).score();
        double floor = maxScore * config.getMinRelativeScore();
        Set<String> contentHashes = new LinkedHashSet<>();
        Set<Long> documentIds = new LinkedHashSet<>();
        Set<String> titleKeys = new LinkedHashSet<>();
        List<FusedHit> result = new ArrayList<>();
        for (FusedHit item : fused) {
            boolean lowQuality = item.score() < floor && !item.hit().exactEntityMatch();
            // 没有任何药名/成分/过敏原命中，且 BM25 与向量都很弱：视为低质量噪声
            boolean weakSemantic = item.matchedEntities().isEmpty()
                    && item.bm25Score() < 8.0 && item.vectorScore() < 0.35;
            // 问题里已经识别出药品/成分/过敏原时，完全不含这些实体的文档不得仅凭通用词入选
            boolean unmatchedEntity = hasEntityAnchors && item.matchedEntities().isEmpty()
                    && !item.hit().exactEntityMatch();
            if (lowQuality || weakSemantic || unmatchedEntity) {
                continue;
            }
            String hash = item.hit().contentHash();
            if (hash != null && !contentHashes.add(hash)) {
                continue;
            }
            if (!documentIds.add(item.hit().documentId())) {
                continue;
            }
            String titleKey = item.hit().title() == null ? "" : item.hit().title();
            if (!titleKeys.add(titleKey)) {
                continue;
            }
            result.add(item);
            if (result.size() >= topK) {
                break;
            }
        }
        return result;
    }

    private double sourceWeight(String sourceType) {
        if (sourceType == null) {
            return 0.80;
        }
        return switch (sourceType) {
            case "REGULATORY_LABEL", "OFFICIAL_DATABASE" -> 1.0;
            case "PUBLIC_DATABASE" -> 0.85;
            default -> 0.80;
        };
    }

    private static final class MutableCandidate {
        private final RetrievalHit hit;
        private final Set<String> matchedEntities = new LinkedHashSet<>();
        private final Set<String> retrievalSources = new LinkedHashSet<>();
        private int bm25Rank;
        private int vectorRank;
        private double bm25Score;
        private double vectorScore;
        private boolean exact;

        private MutableCandidate(RetrievalHit hit) {
            this.hit = hit;
        }
    }
}
