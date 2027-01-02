package com.allergyllm.platform.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 规则 AI 预审报告视图。 */
public record RuleAiPreReviewView(Long relationId, String ruleHash, String aiStatus, String decision,
                                  BigDecimal confidence, String summary,
                                  List<Finding> findings, String suggestedMatchType,
                                  String suggestedRiskLevel, String model, String promptVersion,
                                  String errorMessage, Long forcedBy, String forcedReason,
                                  LocalDateTime reviewedAt, LocalDateTime updatedAt) {

    public record Finding(String severity, String code, String field, String message, String suggestion) {
    }
}
