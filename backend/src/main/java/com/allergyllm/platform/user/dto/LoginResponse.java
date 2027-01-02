package com.allergyllm.platform.user.dto;

import com.allergyllm.platform.user.SysUser;

import java.time.LocalDateTime;

public record LoginResponse(String token, long expiresIn, UserView user) {

    public static LoginResponse of(String token, long expiresIn, SysUser user) {
        return new LoginResponse(token, expiresIn, UserView.from(user));
    }
}
