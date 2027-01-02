package com.allergyllm.platform.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private final JwtUtil jwtUtil = new JwtUtil("0123456789abcdef0123456789abcdef", 2);
    private final javax.crypto.SecretKey sameKey = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
            "0123456789abcdef0123456789abcdef".getBytes(java.nio.charset.StandardCharsets.UTF_8));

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

    @Test
    void tokenWithoutTypShouldBeRejected() {
        // DEC-076 回归：旧式无 typ 令牌（含历史邀请码形态）不得作为登录 Bearer
        String legacy = io.jsonwebtoken.Jwts.builder()
                .setSubject("42")
                .claim("profileId", 7L)
                .claim("permission", "VIEW")
                .setExpiration(new java.util.Date(System.currentTimeMillis() + 3600_000))
                .signWith(sameKey, io.jsonwebtoken.SignatureAlgorithm.HS256)
                .compact();
        assertThatThrownBy(() -> jwtUtil.parse(legacy))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("令牌类型无效");
    }

    @Test
    void inviteTypTokenShouldBeRejected() {
        String invite = io.jsonwebtoken.Jwts.builder()
                .setSubject("42")
                .claim("typ", "invite")
                .setExpiration(new java.util.Date(System.currentTimeMillis() + 3600_000))
                .signWith(sameKey, io.jsonwebtoken.SignatureAlgorithm.HS256)
                .compact();
        assertThatThrownBy(() -> jwtUtil.parse(invite))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("令牌类型无效");
    }
}
