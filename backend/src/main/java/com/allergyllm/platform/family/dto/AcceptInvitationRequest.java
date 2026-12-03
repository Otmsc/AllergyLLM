package com.hnucm.allergy.family.dto;

import jakarta.validation.constraints.NotBlank;

public record AcceptInvitationRequest(@NotBlank String inviteCode) {
}
