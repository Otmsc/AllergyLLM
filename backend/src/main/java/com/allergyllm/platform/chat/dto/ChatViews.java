package com.allergyllm.platform.chat.dto;

import com.allergyllm.platform.conversation.dto.ConversationViews;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class ChatViews {

    private ChatViews() {
    }

    public record ChatRequest(
            @NotBlank(message = "不能为空")
            @Size(max = 500, message = "长度不能超过 500")
            String message,

            Long conversationId,

            @Min(value = 1, message = "最小为 1")
            @Max(value = 10, message = "最大为 10")
            Integer topK,

            Long profileId,
            Long drugId) {
    }

    public record ChatReplyView(String answer, List<ConversationViews.CitationView> citations,
                                List<ConversationViews.RelatedDrugView> relatedDrugs,
                                ConversationViews.RiskResultView riskResult, String warning,
                                Long conversationId, String provider, String model,
                                boolean fallback, boolean insufficientEvidence) {
    }

    public record AiStatusView(boolean modelConfigured, String provider, String model,
                               String baseUrl, int timeoutMs, int maxRetries,
                               boolean fallbackEnabled, String disclaimer) {
    }
}
