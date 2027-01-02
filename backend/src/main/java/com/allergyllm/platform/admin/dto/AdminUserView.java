package com.allergyllm.platform.admin.dto;

import com.allergyllm.platform.user.SysUser;

import java.time.LocalDateTime;

public record AdminUserView(Long userId, String username, String phone, String email,
                            String roleCode, Integer accountStatus,
                            LocalDateTime lastLoginAt, LocalDateTime createdAt) {

    public static AdminUserView from(SysUser user) {
        return new AdminUserView(user.getUserId(), user.getUsername(), user.getPhone(), user.getEmail(),
                user.getRoleCode(), user.getAccountStatus(), user.getLastLoginAt(), user.getCreatedAt());
    }
}
