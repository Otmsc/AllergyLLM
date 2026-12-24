package com.hnucm.allergy.medication.dto;

import java.util.List;

public record TodayPlanView(
        MedicationPlanView plan,
        List<PlanSlotView> slots,
        int takenCount,
        int skippedCount,
        int pendingCount,
        int missedCount,
        int totalCount) {
}
