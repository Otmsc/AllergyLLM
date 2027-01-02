package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AllergenUpsertRequest(
        @NotBlank(message = "过敏原标准名称不能为空")
        @Size(max = 100, message = "过敏原标准名称不能超过 100 字")
        String standardName,
        String categoryCode,
        @Size(max = 500, message = "过敏原说明不能超过 500 字") String description,
        @Size(max = 500, message = "提示说明不能超过 500 字") String riskNote,
        @Min(value = 0, message = "recordStatus 只能为 0 或 1")
        @Max(value = 1, message = "recordStatus 只能为 0 或 1")
        Integer recordStatus,
        /* 别名全量列表：null 表示不改动现有别名；空列表表示清空；最多 20 个 */
        List<String> aliases) {
}
