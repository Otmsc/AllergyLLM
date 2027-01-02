package com.allergyllm.platform.family.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InvitationRequest(
        String permissionCode,
        @Size(max = 100) String note,
        Long expireHours,
        Long expireMinutes) {
}
