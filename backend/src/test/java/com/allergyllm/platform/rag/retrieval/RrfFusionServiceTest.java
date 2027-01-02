package com.allergyllm.platform.rag.retrieval;

import com.allergyllm.platform.rag.RagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RrfFusionServiceTest {

    private RrfFusionService fusionService;

    @BeforeEach
    void setUp() {
        RagProperties properties = new RagProperties();
        properties.getFusion().setMinRelativeScore(0.35);
        fusionService = new RrfFusionService(properties);
    }

    @Test
    void mergesBothRetrieversAndRewardsExactEntityMatch() {
        RetrievalHit exact = hit(1, 1, "阿莫西林胶囊说明书", "hash-1", 20, 0.4, true,
                List.of("阿莫西林胶囊"));
        RetrievalHit vectorOnly = hit(2, 2, "布洛芬说明书", "hash-2", 0, 0.8, false, List.of());

        List<FusedHit> result = fusionService.fuse(
                List.of(exact, hit(3, 3, "其他药品", "hash-3", 5, 0, false, List.of())),
                List.of(vectorOnly, exact), 5);

        assertThat(result).isNotEmpty();
        assertThat(result.get(0).hit().chunkId()).isEqualTo(1L);
        assertThat(result.get(0).retrievalSources()).contains("BM25", "VECTOR");
    }

    @Test
    void deduplicatesSameDocumentAndSameTitle() {
        RetrievalHit first = hit(1, 10, "阿莫西林胶囊（阿莫仙）药品说明书要点", "hash-1",
                12, 0.5, true, List.of("阿莫西林胶囊"));
        RetrievalHit sameDocumentOtherChunk = hit(2, 10, "阿莫西林胶囊（阿莫仙）药品说明书要点",
                "hash-2", 8, 0.4, true, List.of("阿莫西林胶囊"));
        RetrievalHit sameTitleOtherDocument = hit(3, 11, "阿莫西林胶囊（阿莫仙）药品说明书要点",
                "hash-3", 7, 0.3, true, List.of("阿莫西林胶囊"));

        List<FusedHit> result = fusionService.fuse(
                List.of(first, sameDocumentOtherChunk, sameTitleOtherDocument), List.of(), 5);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).hit().chunkId()).isEqualTo(1L);
    }

    @Test
    void dropsWeakSemanticNoiseWithoutEntityMatch() {
        RetrievalHit relevant = hit(1, 1, "阿莫西林胶囊说明书", "hash-1", 20, 0.4, true,
                List.of("阿莫西林胶囊"));
        RetrievalHit noise = hit(2, 2, "布地奈德气雾剂说明书", "hash-2", 0, 0.2, false, List.of());

        List<FusedHit> result = fusionService.fuse(List.of(relevant), List.of(noise), 5);

        assertThat(result).extracting(item -> item.hit().chunkId()).containsExactly(1L);
    }

    private RetrievalHit hit(long chunkId, long documentId, String title, String hash,
                             double bm25Score, double vectorScore, boolean exact,
                             List<String> entities) {
        return new RetrievalHit(chunkId, documentId, 1, title, "DRUG_LABEL", documentId,
                "阿莫西林胶囊", 1L, "国家药品监督管理局药品说明书", "REGULATORY_LABEL",
                "国家药品监督管理局", "阿莫西林胶囊说明书", null, null, null, "v1",
                "APPROVED", "正文", hash, "摘要", bm25Score, vectorScore, exact, entities);
    }
}
