package com.allergyllm.platform.security;

public record AuthUser(Long userId, String username, String roleCode) {
}
