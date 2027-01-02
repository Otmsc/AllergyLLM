package com.allergyllm.platform.rag.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * RAG 检索与管理接口返回结构。formal=true 只表示来源已核验且文档/关系为 APPROVED，
 * 不代表对个体用药安全的最终判断。
 */
public final class RagViews {

    private RagViews() {
    }

    public record DocumentHit(Long documentId, Long chunkId, Integer chunkNo, String title, String docType,
                              Long applicableDrugId, String applicableDrugNames, Long sourceId,
                              String sourceName, String sourceType, String publisher, String documentTitle,
                              String sourceUrl, LocalDate publishDate, LocalDate revisionDate, String version,
                              String reviewStatus, boolean formal, String snippet, double score,
                              double bm25Score, double vectorScore, List<String> retrievalSources,
                              List<String> matchedEntities) {
    }

    public record EntityItem(String type, Long id, String name, String matchedBy, double confidence) {
    }

    public record RelationItem(Long relationId, Long drugId, String drugName, Long ingredientId,
                               String ingredientName, Long allergenId, String allergenName,
                               String matchType, String riskLevel, String matchBasis, String path,
                               String reviewStatus, boolean formal, EvidenceItem source) {
    }

    public record EvidenceItem(String evidenceType, Long documentId, Long chunkId, Long sourceId,
                               String sourceName, String sourceType, String publisher,
                               String documentTitle, String documentNo, String sourceUrl,
                               LocalDate revisionDate, String licenseNote, String linkedEntityType,
                               Long linkedEntityId, String verifiedStatus, boolean formal) {
    }

    public record Confidence(String level, double topScore, double coverage, int documentCount,
                             int relationCount, int bm25Candidates, int vectorCandidates,
                             int returnedDocuments, boolean conflictingEvidence,
                             List<String> conflictNotes, String reason, String embeddingProvider,
                             String embeddingModel, String embeddingVersion, int embeddingDimension,
                             boolean embeddingFallback, double bm25Weight, double vectorWeight,
                             int rrfK, double vectorMinScore, String vectorStore) {
    }

    public record RagSearchResponse(String query, String rewrittenQuery, List<DocumentHit> documents,
                                    List<EntityItem> entities, List<RelationItem> relations,
                                    List<EvidenceItem> evidence, Confidence confidence,
                                    boolean insufficientEvidence) {
    }

    public record RagStatusView(boolean embeddingRemoteConfigured, String embeddingProvider,
                                String embeddingModel, String embeddingVersion, int embeddingDimension,
                                int approvedDocuments, int approvedChunks, int pendingDocuments,
                                String vectorStore, String bm25Implementation, int dictionaryTerms,
                                String thresholds, String generatedAt) {
    }

    public record DocumentSummary(Long documentId, String documentTitle, String docType, Long sourceId,
                                  String sourceName, Long applicableDrugId, String applicableDrugNames,
                                  LocalDate publishDate, LocalDate revisionDate, String version,
                                  Long previousDocumentId, String reviewStatus, String reviewComment,
                                  Long reviewedBy, LocalDateTime reviewedAt, String originalFileName,
                                  String fileHash, Long fileSize, Integer chunkCount, String embeddingModel,
                                  String embeddingVersion, Integer recordStatus, LocalDateTime createdAt,
                                  LocalDateTime updatedAt) {
    }

    public record SourceOption(Long sourceId, String sourceName, String sourceType, String publisher,
                               String documentTitle, String documentNo, String sourceUrl,
                               LocalDate revisionDate, String licenseNote) {
    }

    public record ChunkView(Long chunkId, Integer chunkNo, String content, Integer charCount,
                            Integer tokenCount, String embeddingModel, String embeddingVersion,
                            Integer embeddingDim, Integer recordStatus) {
    }

    public record DocumentDetail(DocumentSummary summary, String cleanText,
                                 List<ChunkView> chunks, Map<String, Object> metadata) {
    }

    public record SeedResult(int createdDocuments, int skippedDocuments, int createdChunks,
                             int approvedDocuments, int pendingDocuments, String version) {
    }

    public record ReindexResult(int documents, int chunks, String embeddingModel,
                                String embeddingVersion) {
    }
}
