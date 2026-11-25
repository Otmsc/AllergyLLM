package com.hnucm.allergy.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private final JwtUtil jwtUtil = new JwtUtil("0123456789abcdef0123456789abcdef", 2);

    @Test
    void generateAndParseShouldKeepClaims() {
        String token = jwtUtil.generate(42L, "alice", "USER");
        AuthUser user = jwtUtil.parse(token);
        assertThat(user.userId()).isEqualTo(42L);
        assertThat(user.username()).isEqualTo("alice");
        assertThat(user.roleCode()).isEqualTo("USER");
    }

    @Test
    void tamperedTokenShouldFail() {
        String token = jwtUtil.generate(1L, "bob", "USER");
        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertThatThrownBy(() -> jwtUtil.parse(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretShouldBeRejected() {
        assertThatThrownBy(() -> new JwtUtil("short-secret", 2))
                .isInstanceOf(IllegalStateException.class);
    }
}
