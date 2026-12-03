package com.hnucm.allergy.conversation.dto;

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

    public record MessageView(Long messageId, String role, String content, List<CitationView> citations,
                              List<RelatedDrugView> relatedDrugs, RiskResultView riskResult,
                              String warning, String evidenceStatus, String llmProvider,
                              String llmModel, boolean fallback, LocalDateTime createdAt) {
    }
}
