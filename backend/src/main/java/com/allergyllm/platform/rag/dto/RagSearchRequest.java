package com.allergyllm.platform.rag.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RagSearchRequest(
        @NotBlank(message = "不能为空")
        @Size(max = 500, message = "长度不能超过 500")
        String query,

        @Min(value = 1, message = "最小为 1")
        @Max(value = 20, message = "最大为 20")
        Integer topK,

        String docType,
        Long drugId,
        Boolean includeUnreviewed,
        Double minVectorScore) {
}
