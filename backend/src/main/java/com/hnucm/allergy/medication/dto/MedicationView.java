package com.hnucm.allergy.medication.dto;

import com.hnucm.allergy.medication.MedicationRecord;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record MedicationView(Long medicationId, Long drugId, String drugName, String doseDesc,
                             String frequencyDesc, LocalDate startDate, LocalDate endDate,
                             String medicationStatus, String note, LocalDateTime createdAt,
                             LocalDateTime updatedAt) {

    public static MedicationView from(MedicationRecord record) {
        return new MedicationView(record.getMedicationId(), record.getDrugId(),
                record.getDrugNameSnapshot(), record.getDoseDesc(), record.getFrequencyDesc(),
                record.getStartDate(), record.getEndDate(), record.getMedicationStatus(),
                record.getNote(), record.getCreatedAt(), record.getUpdatedAt());
    }
}
