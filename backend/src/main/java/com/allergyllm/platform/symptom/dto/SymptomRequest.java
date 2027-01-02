package com.allergyllm.platform.symptom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SymptomRequest(
        Long profileId,
        @NotBlank @Size(max = 1000) String symptomText) {
}
