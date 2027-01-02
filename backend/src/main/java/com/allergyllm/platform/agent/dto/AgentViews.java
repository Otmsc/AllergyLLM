package com.allergyllm.platform.agent.dto;

import com.allergyllm.platform.conversation.dto.ConversationViews;
import com.allergyllm.platform.symptom.dto.SymptomClarifyView;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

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
            Long drugId,

            /** DEC-106：回答上一轮症状追问卡片（clarifyId + 所选选项）；answers 为空表示「跳过，直接分析」。 */
            ClarifyAnswerRequest clarify) {

        /** 兼容旧调用：不带追问回答。 */
        public AgentChatRequest(String message, Long conversationId, Integer topK, Long profileId, Long drugId) {
            this(message, conversationId, topK, profileId, drugId, null);
        }
    }

    public record ClarifyAnswerRequest(Long clarifyId, List<ClarifyAnswerItem> answers) {
    }

    public record ClarifyAnswerItem(String questionId, String optionId) {
    }

    public record ToolCallView(String toolName, String status, long durationMs,
                               String errorMessage, Map<String, Object> data) {
    }

    /**
     * riskResult 只来自规则引擎；riskDetails 为同一引擎结果的明细（命中成分/过敏原/依据/需核实信息）；
     * evidence 为可展开的证据列表；needClarification=true 表示信息不足需要追问；
     * toolCalls 为本次请求实际发生的工具调用摘要（草稿/写入类调用含结构化 data）。
     * answerSource 标注回答来源：RULE_ENGINE / KNOWLEDGE_BASE / LLM_GENERAL /
     * LOCAL_TEMPLATE / EXTERNAL_AUGMENTED（外部增强，未经审核）。
     */
    public record AgentReplyView(String answer, List<ConversationViews.CitationView> citations,
                                 List<ConversationViews.RelatedDrugView> relatedDrugs,
                                 ConversationViews.RiskResultView riskResult,
                                 ConversationViews.RiskDetailsView riskDetails,
                                 List<ConversationViews.EvidenceView> evidence,
                                 String warning, Long conversationId, String provider, String model,
                                 boolean fallback, boolean insufficientEvidence,
                                 boolean needClarification, List<ToolCallView> toolCalls,
                                 String answerSource, SymptomClarifyView clarify,
                                 String reasoning) {
    }
}
