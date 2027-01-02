package com.allergyllm.platform.medication.dto;

import com.allergyllm.platform.medication.MedicationPlanLog;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record PlanLogView(
        Long logId,
        Long planId,
        LocalDate planDate,
        String slotTime,
        String logStatus,
        String note,
        Long recordedBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static PlanLogView from(MedicationPlanLog log) {
        return new PlanLogView(log.getLogId(), log.getPlanId(), log.getPlanDate(), log.getSlotTime(),
                log.getLogStatus(), log.getNote(), log.getRecordedBy(), log.getCreatedAt(),
                log.getUpdatedAt());
    }
}
