package com.hnucm.allergy.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record IngredientUpsertRequest(
        @NotBlank(message = "成分标准名称不能为空")
        @Size(max = 100, message = "成分标准名称不能超过 100 字")
        String standardName,
        @Size(max = 150, message = "英文名不能超过 150 字") String englishName,
        String ingredientType,
        @Size(max = 500, message = "成分说明不能超过 500 字") String description,
        @Min(value = 0, message = "recordStatus 只能为 0 或 1")
        @Max(value = 1, message = "recordStatus 只能为 0 或 1")
        Integer recordStatus) {
}
