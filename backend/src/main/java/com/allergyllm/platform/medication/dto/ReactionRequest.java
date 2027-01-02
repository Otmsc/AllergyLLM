package com.allergyllm.platform.medication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record ReactionRequest(
        Long medicationId,
        @Size(max = 150) String drugName,
        LocalDateTime occurredAt,
        @NotBlank @Size(max = 1000) String symptomDesc,
        String severityCode,
        @Size(max = 500) String outcomeDesc,
        String reportSource,
        @Size(max = 500) String note) {
}
