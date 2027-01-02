package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 药品/成分与知识来源的关联请求。
 * verifiedStatus：PENDING / VERIFIED / REJECTED，缺省 PENDING。
 */
public record SourceLinkRequest(
        @NotNull(message = "sourceId 不能为空") Long sourceId,
        @Size(max = 200, message = "来源条目定位不能超过 200 字") String sourceItemRef,
        Integer isPrimary,
        String verifiedStatus) {
}
