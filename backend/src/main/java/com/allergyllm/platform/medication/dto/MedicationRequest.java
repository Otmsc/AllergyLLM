package com.allergyllm.platform.medication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record MedicationRequest(
        Long drugId,
        @NotBlank @Size(max = 150) String drugName,
        @Size(max = 100) String doseDesc,
        @Size(max = 100) String frequencyDesc,
        LocalDate startDate,
        LocalDate endDate,
        String medicationStatus,
        @Size(max = 500) String note) {
}
