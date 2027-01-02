package com.allergyllm.platform.admin.dto;

public record AdminStatsView(long userCount, long activeUserCount, long profileCount,
                             long drugCount, long ingredientCount, long allergenCount,
                             long pendingRuleCount, long approvedRuleCount, long rejectedRuleCount,
                             long screeningCount, long highRiskScreeningCount,
                             long mediumRiskScreeningCount, long lowRiskScreeningCount,
                             long unknownRiskScreeningCount) {
}
