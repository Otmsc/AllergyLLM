package com.hnucm.allergy.screening.dto;

import com.hnucm.allergy.screening.ScreeningDetail;

public record ScreeningDetailView(Long detailId, String ingredientName, String ingredientRole,
                                  String allergenName, String allergyRecord, String matchBasis,
                                  String sourceTitle, String matchStatus, String matchType,
                                  String reason, String severityCode, String recordStatus,
                                  Long ingredientId, Long allergenId, Long relationId) {

    public static ScreeningDetailView from(ScreeningDetail detail) {
        return new ScreeningDetailView(detail.getDetailId(), detail.getIngredientNameSnapshot(),
                detail.getIngredientRoleSnapshot(), detail.getAllergenNameSnapshot(),
                detail.getAllergyRecordSnapshot(), detail.getMatchBasisSnapshot(),
                detail.getSourceTitleSnapshot(), detail.getMatchStatus(), detail.getMatchType(),
                detail.getReason(), detail.getSeverityCode(), detail.getRecordStatus(),
                detail.getIngredientId(), detail.getAllergenId(), detail.getRelationId());
    }
}
