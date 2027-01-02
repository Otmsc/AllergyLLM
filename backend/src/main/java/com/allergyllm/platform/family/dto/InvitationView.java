package com.allergyllm.platform.family.dto;

public record InvitationView(
        String inviteCode,
        Long profileId,
        String profileName,
        String permissionCode,
        long expireSeconds) {
}
