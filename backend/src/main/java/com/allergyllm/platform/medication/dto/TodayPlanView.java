package com.allergyllm.platform.medication.dto;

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
