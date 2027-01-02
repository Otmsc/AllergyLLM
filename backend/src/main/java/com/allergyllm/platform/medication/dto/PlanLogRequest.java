package com.allergyllm.platform.medication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record PlanLogRequest(
        LocalDate date,
        @NotBlank String slotTime,
        String logStatus,
        @Size(max = 300) String note) {
}
