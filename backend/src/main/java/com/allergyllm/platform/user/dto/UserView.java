package com.allergyllm.platform.user.dto;

import com.allergyllm.platform.user.SysUser;

import java.time.LocalDateTime;

public record UserView(Long userId, String username, String phone, String email,
                       String roleCode, Integer accountStatus, LocalDateTime lastLoginAt) {

    public static UserView from(SysUser user) {
        return new UserView(user.getUserId(), user.getUsername(), user.getPhone(), user.getEmail(),
                user.getRoleCode(), user.getAccountStatus(), user.getLastLoginAt());
    }
}
