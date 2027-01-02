package com.allergyllm.platform.rag.retrieval;

import java.util.List;

public record FusedHit(RetrievalHit hit, double score, double bm25Score, double vectorScore,
                       List<String> retrievalSources, List<String> matchedEntities) {
}
