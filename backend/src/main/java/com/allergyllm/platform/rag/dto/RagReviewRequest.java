package com.allergyllm.platform.rag.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RagReviewRequest(
        @NotBlank(message = "不能为空")
        String reviewStatus,
        @Size(max = 500, message = "长度不能超过 500")
        String comment) {
}
