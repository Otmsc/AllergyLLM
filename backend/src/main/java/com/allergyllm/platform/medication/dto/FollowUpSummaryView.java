package com.allergyllm.platform.medication.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 复诊摘要：汇总档案过敏史、当前用药、用药计划与近期筛查/反应，供就诊沟通与打印导出。
 * 只做信息汇总，不生成诊断或用药建议。
 */
public record FollowUpSummaryView(
        Long profileId,
        String profileName,
        String relationToOwner,
        String permission,
        LocalDateTime generatedAt,
        int allergyTotal,
        int confirmedAllergyCount,
        int activeMedicationCount,
        int activePlanCount,
        List<AllergyItem> allergies,
        List<MedicationItem> activeMedications,
        List<PlanItem> plans,
        List<ScreeningItem> recentScreenings,
        List<ReactionItem> recentReactions,
        AdherenceView adherence,
        String disclaimer) {

    public record AllergyItem(
            Long profileAllergyId,
            String allergenName,
            String reactionDesc,
            String severityCode,
            String recordStatus,
            String sourceType,
            LocalDate confirmedDate) {
    }

    public record MedicationItem(
            Long medicationId,
            String drugName,
            String doseDesc,
            String frequencyDesc,
            LocalDate startDate,
            LocalDate endDate,
            String medicationStatus) {
    }

    public record PlanItem(
            Long planId,
            String drugName,
            String doseDesc,
            String frequencyDesc,
            List<String> scheduleTimes,
            LocalDate startDate,
            LocalDate endDate,
            String planStatus) {
    }

    public record ScreeningItem(
            Long screeningId,
            String drugName,
            String matchStatus,
            String riskLevel,
            Integer matchedCount,
            String resultSummary,
            LocalDateTime createdAt) {
    }

    public record ReactionItem(
            Long reactionId,
            String drugName,
            LocalDateTime occurredAt,
            String symptomDesc,
            String severityCode,
            String outcomeDesc) {
    }
}
