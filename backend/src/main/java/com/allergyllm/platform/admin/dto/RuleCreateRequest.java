package com.hnucm.allergy.admin.dto;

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
        Long sourceId) {
}
