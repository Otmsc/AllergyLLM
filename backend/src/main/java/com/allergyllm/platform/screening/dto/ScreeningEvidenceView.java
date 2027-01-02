package com.allergyllm.platform.screening.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 统一证据包（DEC-103）：筛查结论 + 判定链 + 来源原文 + 数据缺口，供前端证据抽屉只读展示。 */
public record ScreeningEvidenceView(
        Long screeningId,
        Long profileId,
        String profileName,
        String drugName,
        String manufacturer,
        String strength,
        String inputDrugName,
        String matchStatus,
        String riskLevel,
        String resultSummary,
        Integer matchedCount,
        LocalDateTime createdAt,
        String operatorName,
        String generatedBy,
        String disclaimer,
        List<DetailItem> items,
        List<Gap> gaps) {

    public record DetailItem(Long detailId, Long relationId, String ingredientName, String ingredientRole,
                             String allergenName, String allergyRecord, String matchType, String riskLevel,
                             String matchBasis, String reason, String evidenceLevel, String evidenceQuote,
                             String evidenceLocator, String sourceName, String sourceType, String publisher,
                             String documentTitle, String documentNo, String sourceUrl, LocalDate revisionDate,
                             String sourceVerifiedStatus, String ruleReviewStatus, LocalDateTime reviewedAt,
                             String reviewedByName, boolean formal) {
    }

    public record Gap(String code, String severity, String message) {
    }
}
