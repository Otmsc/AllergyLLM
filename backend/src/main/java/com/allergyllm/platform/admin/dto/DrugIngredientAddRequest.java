package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DrugIngredientAddRequest(
        @NotNull(message = "ingredientId 不能为空") Long ingredientId,
        String ingredientRole,
        @Size(max = 100, message = "含量描述不能超过 100 字") String contentDesc,
        Integer sortNo) {
}
