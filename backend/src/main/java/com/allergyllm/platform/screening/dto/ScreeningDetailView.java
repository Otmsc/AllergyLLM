package com.allergyllm.platform.screening.dto;

import com.allergyllm.platform.screening.ScreeningDetail;

public record ScreeningDetailView(Long detailId, String ingredientName, String ingredientRole,
                                  String allergenName, String allergyRecord, String matchBasis,
                                  String sourceTitle, String matchStatus, String matchType,
                                  String reason, String severityCode, String recordStatus,
                                  Long ingredientId, Long allergenId, Long relationId,
                                  String evidenceLevel, String evidenceQuote, String evidenceLocator) {

    /** 兼容旧构造（无证据字段）。 */
    public ScreeningDetailView(Long detailId, String ingredientName, String ingredientRole,
                               String allergenName, String allergyRecord, String matchBasis,
                               String sourceTitle, String matchStatus, String matchType,
                               String reason, String severityCode, String recordStatus,
                               Long ingredientId, Long allergenId, Long relationId) {
        this(detailId, ingredientName, ingredientRole, allergenName, allergyRecord, matchBasis,
                sourceTitle, matchStatus, matchType, reason, severityCode, recordStatus,
                ingredientId, allergenId, relationId, null, null, null);
    }

    public static ScreeningDetailView from(ScreeningDetail detail) {
        return new ScreeningDetailView(detail.getDetailId(), detail.getIngredientNameSnapshot(),
                detail.getIngredientRoleSnapshot(), detail.getAllergenNameSnapshot(),
                detail.getAllergyRecordSnapshot(), detail.getMatchBasisSnapshot(),
                detail.getSourceTitleSnapshot(), detail.getMatchStatus(), detail.getMatchType(),
                detail.getReason(), detail.getSeverityCode(), detail.getRecordStatus(),
                detail.getIngredientId(), detail.getAllergenId(), detail.getRelationId(),
                detail.getEvidenceLevelSnapshot(), detail.getEvidenceQuoteSnapshot(),
                detail.getEvidenceLocatorSnapshot());
    }
}
