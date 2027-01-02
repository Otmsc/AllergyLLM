package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 外部候选药品导入请求：keyword 用于重新拉取候选，externalId 指定要导入的一条。
 */
public record ExternalImportRequest(
        @NotBlank(message = "keyword 不能为空")
        @Size(max = 150, message = "keyword 不能超过 150 字")
        String keyword,
        @NotBlank(message = "externalId 不能为空")
        @Size(max = 200, message = "externalId 不能超过 200 字")
        String externalId) {
}
