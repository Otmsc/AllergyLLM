package com.allergyllm.platform.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RuleReviewRequest(
        @NotBlank(message = "reviewStatus 不能为空") String reviewStatus,
        @Size(max = 500, message = "审核意见不能超过 500 字") String changeReason,
        Boolean forceReview) {

    /** 兼容旧构造。 */
    public RuleReviewRequest(String reviewStatus, String changeReason) {
        this(reviewStatus, changeReason, null);
    }
}
