package com.allergyllm.platform.profile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfileRequest(
        @NotBlank @Size(max = 50) String profileName,
        @NotBlank String relationToOwner,
        @Size(max = 255) String remark,
        Integer isDefault) {
}
