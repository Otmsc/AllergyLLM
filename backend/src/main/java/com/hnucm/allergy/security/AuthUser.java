package com.hnucm.allergy.security;

public record AuthUser(Long userId, String username, String roleCode) {
}
