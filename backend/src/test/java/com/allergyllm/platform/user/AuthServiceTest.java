package com.allergyllm.platform.user;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.security.JwtUtil;
import com.allergyllm.platform.user.dto.LoginRequest;
import com.allergyllm.platform.user.dto.RegisterRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private SysUserMapper userMapper;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userMapper, passwordEncoder,
                new JwtUtil("0123456789abcdef0123456789abcdef", 2),
                new com.allergyllm.platform.security.RateLimitService());
    }

    @Test
    void registerWithExistingUsernameShouldConflict() {
        when(userMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("alice", "password123", null, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    void loginWithWrongPasswordShouldBeUnauthorized() {
        SysUser user = new SysUser();
        user.setUserId(2L);
        user.setUsername("alice");
        user.setPasswordHash(passwordEncoder.encode("correct-password"));
        user.setRoleCode("USER");
        user.setAccountStatus(1);
        when(userMapper.selectOne(any())).thenReturn(user);

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice", "wrong-password")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    void loginWithCorrectPasswordShouldReturnToken() {
        SysUser user = new SysUser();
        user.setUserId(3L);
        user.setUsername("bob");
        user.setPasswordHash(passwordEncoder.encode("correct-password"));
        user.setRoleCode("USER");
        user.setAccountStatus(1);
        when(userMapper.selectOne(any())).thenReturn(user);

        var response = authService.login(new LoginRequest("bob", "correct-password"));
        assertThat(response.token()).isNotBlank();
        assertThat(response.user().userId()).isEqualTo(3L);
    }

    @Test
    void fiveFailuresShouldLockLoginForWindow() {
        // DEC-076 回归：15 分钟内失败 5 次后锁定（42901）
        when(userMapper.selectOne(any())).thenReturn(null);
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.login(new LoginRequest("bob", "wrong")))
                    .isInstanceOf(BizException.class);
        }
        assertThatThrownBy(() -> authService.login(new LoginRequest("bob", "wrong")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TOO_MANY_REQUESTS);
    }
}
