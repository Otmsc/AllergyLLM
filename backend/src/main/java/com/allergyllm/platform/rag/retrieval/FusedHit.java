package com.hnucm.allergy.rag.retrieval;

import java.util.List;

public record FusedHit(RetrievalHit hit, double score, double bm25Score, double vectorScore,
                       List<String> retrievalSources, List<String> matchedEntities) {
}
