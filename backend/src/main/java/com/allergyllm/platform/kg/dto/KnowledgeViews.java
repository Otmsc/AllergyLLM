package com.allergyllm.platform.kg.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 知识图谱查询返回结构。formal=true 表示来源已核验且规则为 APPROVED；
 * formal=false 的数据只能作为“待审核/不确定”，不得当作确定事实。
 */
public final class KnowledgeViews {

    private KnowledgeViews() {
    }

    public record CategoryItem(Long categoryId, String categoryCode, String categoryName,
                               String categoryType, String reviewStatus, boolean formal) {
    }

    public record EvidenceItem(Long sourceId, String sourceName, String sourceType, String publisher,
                               String documentTitle, String documentNo, String sourceUrl,
                               LocalDate revisionDate, String licenseNote, String linkedEntityType,
                               Long linkedEntityId, String verifiedStatus, boolean formal) {
    }

    /** 规则证据包（供前端证据抽屉展示：来源元数据 + 证据等级/原文/定位）。 */
    public record RuleEvidenceItem(Long relationId, Long ingredientId, String ingredientName,
                                   Long allergenId, String allergenName, String matchType,
                                   String riskLevel, String matchBasis, String reviewStatus,
                                   boolean formal, String evidenceLevel, String evidenceQuote,
                                   String evidenceLocator, EvidenceItem source) {
    }

    public record InstructionItem(Long instructionId, String sectionCode, String sectionTitle,
                                  String content, String labelVersion, String reviewStatus,
                                  boolean formal, EvidenceItem source) {
    }

    public record ReactionItem(Long reactionId, String reactionCode, String reactionName,
                               String reactionType, String severityCode, String description,
                               String relationType, String reviewStatus, boolean formal,
                               EvidenceItem source) {
    }

    public record RelationItem(Long relationId, Long ingredientId, String ingredientName,
                               Long allergenId, String allergenName, String matchType,
                               String riskLevel, String matchBasis, String reviewStatus,
                               boolean formal, EvidenceItem source, String evidenceLevel,
                               String evidenceQuote, String evidenceLocator) {
    }

    public record PathItem(RelationItem relation, EvidenceItem source, boolean formal) {
    }

    public record DrugSummary(Long drugId, String genericName, String brandName, String dosageForm,
                              String strength, String manufacturer, String approvalNo,
                              Integer drugStatus, String labelVersion, long ingredientCount,
                              long approvedRelationCount) {
    }

    public record IngredientItem(Long ingredientId, String standardName, String englishName,
                                 String ingredientType, String description, Integer recordStatus,
                                 List<CategoryItem> categories, long drugCount) {
    }

    public record DrugDetail(DrugSummary drug, List<IngredientItem> ingredients,
                             List<InstructionItem> instructions, List<EvidenceItem> evidence) {
    }

    public record IngredientDetail(IngredientItem ingredient, List<DrugSummary> drugs,
                                   List<RelationItem> allergens) {
    }

    public record AllergenDetail(Long allergenId, String standardName, String categoryCode,
                                 String description, String riskNote, Integer recordStatus,
                                 List<ReactionItem> reactions, List<EvidenceItem> evidence,
                                 long approvedRelationCount) {
    }

    public record PathResult(boolean found, String status, DrugSummary drug, Long allergenId,
                             String allergenName, List<PathItem> paths) {
    }

    public record ImportBatchView(Long batchId, String importType, String fileName, String fileHash,
                                  Integer totalRows, Integer successRows, Integer skippedRows,
                                  Integer failedRows, String status, Long operatorUserId,
                                  String errorFileName, LocalDateTime startedAt,
                                  LocalDateTime finishedAt, List<ImportErrorView> errors,
                                  Long retryOfBatchId, Integer retryCount, boolean canRetry) {
    }

    public record ImportBatchSummaryView(Long batchId, String importType, String fileName, String fileHash,
                                         Integer totalRows, Integer successRows, Integer skippedRows,
                                         Integer failedRows, String status, Long operatorUserId,
                                         String operatorName, String errorFileName,
                                         LocalDateTime startedAt, LocalDateTime finishedAt,
                                         Long retryOfBatchId, Integer retryCount, boolean canRetry) {
    }

    public record ImportErrorView(Integer rowNo, String columnName, String errorCode,
                                  String errorMessage, String severity, String rawData) {
    }
}
