package com.hnucm.allergy.family.dto;

public record InvitationView(
        String inviteCode,
        Long profileId,
        String profileName,
        String permissionCode,
        long expireSeconds) {
}
