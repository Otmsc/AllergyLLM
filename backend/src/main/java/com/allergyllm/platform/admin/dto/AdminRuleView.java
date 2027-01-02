package com.allergyllm.platform.admin.dto;

import java.time.LocalDateTime;

public record AdminRuleView(Long relationId, Long ingredientId, String ingredientName,
                            Long allergenId, String allergenName, String matchType, String riskLevel,
                            String matchBasis, Long sourceId, String sourceName, String reviewStatus,
                            Long reviewedBy, String reviewedByName, LocalDateTime reviewedAt,
                            LocalDateTime createdAt, String sourceVerifiedStatus,
                            String evidenceLevel, String evidenceQuote, String evidenceLocator,
                            String aiStatus, String aiDecision, java.math.BigDecimal aiConfidence,
                            String aiSummary, LocalDateTime aiUpdatedAt) {

    /** 兼容旧构造（不含证据与 AI 预审字段）。 */
    public AdminRuleView(Long relationId, Long ingredientId, String ingredientName,
                         Long allergenId, String allergenName, String matchType, String riskLevel,
                         String matchBasis, Long sourceId, String sourceName, String reviewStatus,
                         Long reviewedBy, String reviewedByName, LocalDateTime reviewedAt,
                         LocalDateTime createdAt, String sourceVerifiedStatus) {
        this(relationId, ingredientId, ingredientName, allergenId, allergenName, matchType, riskLevel,
                matchBasis, sourceId, sourceName, reviewStatus, reviewedBy, reviewedByName, reviewedAt,
                createdAt, sourceVerifiedStatus, null, null, null, null, null, null, null, null);
    }
}
