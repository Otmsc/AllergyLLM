package com.allergyllm.platform.profile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record AllergyRequest(
        @NotNull Long allergenId,
        @Size(max = 500) String reactionDesc,
        @NotBlank String severityCode,
        @NotBlank String recordStatus,
        @NotBlank String sourceType,
        LocalDate confirmedDate,
        @Size(max = 500) String note) {
}
