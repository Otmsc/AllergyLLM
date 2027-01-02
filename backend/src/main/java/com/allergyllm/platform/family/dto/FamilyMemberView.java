package com.allergyllm.platform.family.dto;

import com.allergyllm.platform.profile.ProfileAccess;

import java.time.LocalDateTime;

public record FamilyMemberView(
        Long accessId,
        Long userId,
        String username,
        String phone,
        String permissionCode,
        String memberRemark,
        String relationLabel,
        LocalDateTime grantedAt,
        Long grantedByUserId,
        String grantedByName,
        Integer accessStatus,
        LocalDateTime expiresAt,
        boolean expired) {

    public static FamilyMemberView from(ProfileAccess access, String username, String phone,
                                         String grantedByName, String relationLabel) {
        return new FamilyMemberView(access.getAccessId(), access.getUserId(), username, phone,
                access.getPermissionCode(), access.getMemberRemark(), relationLabel, access.getCreatedAt(),
                access.getGrantedByUserId(), grantedByName, access.getAccessStatus(),
                access.getExpiresAt(), isExpired(access));
    }

    public static boolean isExpired(ProfileAccess access) {
        return access.getExpiresAt() != null && !access.getExpiresAt().isAfter(LocalDateTime.now());
    }
}
