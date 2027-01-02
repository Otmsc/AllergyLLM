package com.allergyllm.platform.medication.dto;

import com.allergyllm.platform.medication.MedicationPlan;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

public record MedicationPlanView(
        Long planId,
        Long profileId,
        Long drugId,
        String drugName,
        String doseDesc,
        String frequencyDesc,
        Integer timesPerDay,
        List<String> scheduleTimes,
        LocalDate startDate,
        LocalDate endDate,
        String planStatus,
        String note,
        boolean reminderEnabled,
        boolean alarmEnabled,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static MedicationPlanView from(MedicationPlan plan) {
        return new MedicationPlanView(plan.getPlanId(), plan.getProfileId(), plan.getDrugId(),
                plan.getDrugNameSnapshot(), plan.getDoseDesc(), plan.getFrequencyDesc(),
                plan.getTimesPerDay(), splitTimes(plan.getScheduleTimes()), plan.getStartDate(),
                plan.getEndDate(), plan.getPlanStatus(), plan.getNote(),
                plan.getReminderEnabled() == null || plan.getReminderEnabled() != 0,
                plan.getAlarmEnabled() != null && plan.getAlarmEnabled() != 0,
                plan.getCreatedAt(), plan.getUpdatedAt());
    }

    public static List<String> splitTimes(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }
}
