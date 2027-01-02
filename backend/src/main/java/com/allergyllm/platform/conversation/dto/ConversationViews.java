package com.allergyllm.platform.conversation.dto;

import com.allergyllm.platform.symptom.dto.SymptomClarifyView;

import java.time.LocalDateTime;
import java.util.List;

public final class ConversationViews {

    private ConversationViews() {
    }

    public record ConversationView(Long conversationId, String title, Integer messageCount,
                                   Integer recordStatus, LocalDateTime createdAt,
                                   LocalDateTime updatedAt) {
    }

    public record CitationView(String type, String title, String sourceName, String sourceType,
                               String reviewStatus, boolean formal, String url) {
    }

    public record RelatedDrugView(Long drugId, String name) {
    }

    public record RiskResultView(Long drugId, String drugName, String matchStatus, String riskLevel,
                                 String resultSummary, Integer matchedCount) {
    }

    /** 风险明细：只来自规则引擎工具四的结构化结果（四态/命中成分/过敏原/依据/需核实信息）。 */
    public record HitView(String ingredientName, String allergenName, String allergySeverity,
                          String allergyRecordStatus, String matchType, String matchBasis,
                          String sourceTitle, String reason) {
    }

    public record RiskDetailsView(Long drugId, String drugName, String engineMatchStatus,
                                  String riskLevel, Integer matchedCount, String resultSummary,
                                  String riskState, String riskStateText, String nextStep,
                                  String unknownInfo, List<HitView> hits) {
    }

    /** 证据：来源名称/文档标题/对应内容片段/来源类型/审核状态。 */
    public record EvidenceView(String type, String title, String sourceName, String sourceType,
                               String reviewStatus, boolean formal, String url, String snippet) {
    }

    public record MessageView(Long messageId, String role, String content, List<CitationView> citations,
                              List<RelatedDrugView> relatedDrugs, RiskResultView riskResult,
                              RiskDetailsView riskDetails, List<EvidenceView> evidence,
                              String warning, String evidenceStatus, String llmProvider,
                              String llmModel, boolean fallback, String answerSource,
                              SymptomClarifyView clarify, String reasoning,
                              LocalDateTime createdAt) {
    }
}
