package com.allergyllm.platform.family.dto;

import jakarta.validation.constraints.NotBlank;

public record AcceptInvitationRequest(@NotBlank String inviteCode) {
}
