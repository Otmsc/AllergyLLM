package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DrugUpsertRequest(
        @NotBlank(message = "通用名称不能为空")
        @Size(max = 150, message = "通用名称不能超过 150 字")
        String genericName,
        @Size(max = 150, message = "商品名称不能超过 150 字") String brandName,
        @Size(max = 255, message = "完整名称不能超过 255 字") String fullName,
        @Size(max = 150, message = "英文名称不能超过 150 字") String englishName,
        @Size(max = 150, message = "生产企业不能超过 150 字") String manufacturer,
        @Size(max = 80, message = "批准文号不能超过 80 字") String approvalNo,
        @Size(max = 50, message = "剂型不能超过 50 字") String dosageForm,
        @Size(max = 100, message = "规格不能超过 100 字") String strength,
        @Size(max = 512, message = "图片地址不能超过 512 字") String imageUrl,
        String usageDosage,
        String indications,
        String contraindications,
        String adverseReactions,
        String storage,
        @Size(max = 10, message = "地区代码不能超过 10 字") String regionCode,
        @Size(max = 50, message = "说明书版本不能超过 50 字") String labelVersion,
        @Min(value = 0, message = "drugStatus 只能为 0 或 1")
        @Max(value = 1, message = "drugStatus 只能为 0 或 1")
        Integer drugStatus,
        /* 别名全量列表：null 表示不改动现有别名；空列表表示清空；最多 20 个 */
        List<String> aliases) {
}
