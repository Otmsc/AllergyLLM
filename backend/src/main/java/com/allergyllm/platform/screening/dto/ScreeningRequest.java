package com.hnucm.allergy.screening.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ScreeningRequest(
        @NotNull Long profileId,
        Long drugId,
        @Size(max = 150) String drugName) {
}
