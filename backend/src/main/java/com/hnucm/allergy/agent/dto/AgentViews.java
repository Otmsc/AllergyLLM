package com.hnucm.allergy.agent.dto;

import com.hnucm.allergy.conversation.dto.ConversationViews;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AgentViews {

    private AgentViews() {
    }

    public record AgentChatRequest(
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

    public record ToolCallView(String toolName, String status, long durationMs, String errorMessage) {
    }

    /**
     * riskResult 只来自规则引擎；needClarification=true 表示信息不足需要追问；
     * toolCalls 为本次请求实际发生的工具调用摘要。
     */
    public record AgentReplyView(String answer, List<ConversationViews.CitationView> citations,
                                 List<ConversationViews.RelatedDrugView> relatedDrugs,
                                 ConversationViews.RiskResultView riskResult, String warning,
                                 Long conversationId, String provider, String model,
                                 boolean fallback, boolean insufficientEvidence,
                                 boolean needClarification, List<ToolCallView> toolCalls) {
    }
}
