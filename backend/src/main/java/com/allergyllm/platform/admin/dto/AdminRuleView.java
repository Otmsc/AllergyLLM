package com.hnucm.allergy.admin.dto;

import java.time.LocalDateTime;

public record AdminRuleView(Long relationId, Long ingredientId, String ingredientName,
                            Long allergenId, String allergenName, String matchType, String riskLevel,
                            String matchBasis, Long sourceId, String sourceName, String reviewStatus,
                            Long reviewedBy, String reviewedByName, LocalDateTime reviewedAt,
                            LocalDateTime createdAt, String sourceVerifiedStatus) {
}
