package com.allergyllm.platform.rag.retrieval;

import java.time.LocalDate;
import java.util.List;

public record RetrievalHit(Long chunkId, Long documentId, Integer chunkNo, String title, String docType,
                           Long applicableDrugId, String applicableDrugNames, Long sourceId,
                           String sourceName, String sourceType, String publisher, String documentTitle,
                           String sourceUrl, LocalDate publishDate, LocalDate revisionDate, String version,
                           String reviewStatus, String content, String contentHash, String snippet,
                           double bm25Score, double vectorScore, boolean exactEntityMatch,
                           List<String> matchedEntities) {
}
