package com.allergyllm.platform.medication.dto;

import com.allergyllm.platform.medication.AdverseReaction;

import java.time.LocalDateTime;

public record ReactionView(Long reactionId, Long medicationId, String drugName,
                           LocalDateTime occurredAt, String symptomDesc, String severityCode,
                           String outcomeDesc, String reportSource, String note,
                           LocalDateTime createdAt) {

    public static ReactionView from(AdverseReaction reaction) {
        return new ReactionView(reaction.getReactionId(), reaction.getMedicationId(),
                reaction.getDrugNameSnapshot(), reaction.getOccurredAt(), reaction.getSymptomDesc(),
                reaction.getSeverityCode(), reaction.getOutcomeDesc(), reaction.getReportSource(),
                reaction.getNote(), reaction.getCreatedAt());
    }
}
