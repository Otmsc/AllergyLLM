package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RuleCreateRequest(
        @NotNull(message = "ingredientId 不能为空") Long ingredientId,
        @NotNull(message = "allergenId 不能为空") Long allergenId,
        String matchType,
        String riskLevel,
        @NotBlank(message = "匹配依据不能为空")
        @Size(max = 500, message = "匹配依据不能超过 500 字")
        String matchBasis,
        Long sourceId,
        String evidenceLevel,
        @Size(max = 1000, message = "证据原文摘录不能超过 1000 字") String evidenceQuote,
        @Size(max = 300, message = "原文定位不能超过 300 字") String evidenceLocator) {

    /** 兼容旧构造（无证据字段）。 */
    public RuleCreateRequest(Long ingredientId, Long allergenId, String matchType, String riskLevel,
                             String matchBasis, Long sourceId) {
        this(ingredientId, allergenId, matchType, riskLevel, matchBasis, sourceId, null, null, null);
    }
}
