package com.allergyllm.platform.ai.dto;

import java.time.LocalDateTime;

/**
 * AI 辅助建议返回结构。四段内容固定，前端按段落展示；规则判定结论不在此结构中，避免混淆。
 */
public record AiAdviceView(
        Long adviceId,
        Long screeningId,
        String provider,
        String modelName,
        String promptVersion,
        String requestStatus,
        String errorMessage,
        Integer latencyMs,
        String explanation,
        String alternatives,
        String seeDoctor,
        String emergency,
        String disclaimer,
        boolean fallbackUsed,
        LocalDateTime createdAt) {
}
