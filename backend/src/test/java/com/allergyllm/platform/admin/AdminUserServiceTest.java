package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.AdminUserView;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock(lenient = true) private SysUserMapper userMapper;
    @Mock(lenient = true) private PasswordEncoder passwordEncoder;
    private AdminUserService service;

    @BeforeEach
    void setUp() {
        service = new AdminUserService(userMapper, passwordEncoder);
    }

    private SysUser user(Long id, String name, String role, int status) {
        SysUser user = new SysUser();
        user.setUserId(id);
        user.setUsername(name);
        user.setRoleCode(role);
        user.setAccountStatus(status);
        return user;
    }

    @Test
    void shouldRejectDisablingSelf() {
        when(userMapper.selectById(9L)).thenReturn(user(9L, "admin", "ADMIN", 1));

        assertThatThrownBy(() -> service.updateStatus(9L, 9L, 0))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void shouldKeepAtLeastOneEnabledAdmin() {
        when(userMapper.selectById(1L)).thenReturn(user(1L, "admin", "ADMIN", 1));
        when(userMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.updateStatus(2L, 1L, 0))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void shouldDisableNormalUser() {
        when(userMapper.selectById(5L)).thenReturn(user(5L, "alice", "USER", 1));

        AdminUserView view = service.updateStatus(9L, 5L, 0);

        assertThat(view.accountStatus()).isZero();
        verify(userMapper).updateById(any(SysUser.class));
    }

    @Test
    void shouldRejectUnknownUser() {
        when(userMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.updateStatus(9L, 99L, 1))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void shouldRejectInvalidStatus() {
        assertThatThrownBy(() -> service.updateStatus(9L, 5L, 2))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void resetPasswordShouldEncodeAndPersist() {
        when(userMapper.selectById(7L)).thenReturn(user(7L, "user1", "USER", 1));
        when(passwordEncoder.encode("241825303")).thenReturn("$2a$stored");
        when(userMapper.updateById(any(SysUser.class))).thenReturn(1);

        AdminUserView view = service.resetPassword(1L, 7L, "241825303");

        assertThat(view.userId()).isEqualTo(7L);
        verify(passwordEncoder).encode("241825303");
        verify(userMapper).updateById(any(SysUser.class));
    }

    @Test
    void resetPasswordShouldRejectTooShortOrTooLong() {
        assertThatThrownBy(() -> service.resetPassword(1L, 7L, "123"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        assertThatThrownBy(() -> service.resetPassword(1L, 7L, null))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void resetPasswordShouldRejectUnknownUser() {
        when(userMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.resetPassword(1L, 404L, "241825303"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
