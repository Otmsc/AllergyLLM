package com.allergyllm.platform.medication.dto;

import java.time.LocalDate;
import java.util.List;

public record TodayView(
        LocalDate date,
        int totalSlots,
        int takenSlots,
        int skippedSlots,
        int pendingSlots,
        int missedSlots,
        int adherenceRate,
        List<TodayPlanView> plans) {
}
