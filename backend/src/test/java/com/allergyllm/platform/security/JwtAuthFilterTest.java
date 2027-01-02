package com.allergyllm.platform.security;

import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证令牌与数据库账号状态/角色的一致性（BUG-013）。
 */
class JwtAuthFilterTest {

    private final JwtUtil jwtUtil = mock(JwtUtil.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final JwtAuthFilter filter = new JwtAuthFilter(jwtUtil, userMapper);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        return request;
    }

    private SysUser user(String role, int status) {
        SysUser user = new SysUser();
        user.setUserId(5L);
        user.setUsername("alice");
        user.setRoleCode(role);
        user.setAccountStatus(status);
        return user;
    }

    @Test
    void disabledAccountTokenShouldBeIgnored() throws Exception {
        when(jwtUtil.parse("token")).thenReturn(new AuthUser(5L, "alice", "USER"));
        when(userMapper.selectById(5L)).thenReturn(user("USER", 0));

        filter.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void missingAccountTokenShouldBeIgnored() throws Exception {
        when(jwtUtil.parse("token")).thenReturn(new AuthUser(5L, "alice", "USER"));
        when(userMapper.selectById(5L)).thenReturn(null);

        filter.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void enabledAccountShouldUseCurrentDatabaseRole() throws Exception {
        when(jwtUtil.parse("token")).thenReturn(new AuthUser(5L, "alice", "USER"));
        when(userMapper.selectById(5L)).thenReturn(user("ADMIN", 1));

        filter.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_ADMIN");
    }
}
