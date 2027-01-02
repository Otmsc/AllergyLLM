package com.allergyllm.platform.user;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.security.JwtUtil;
import com.allergyllm.platform.user.dto.LoginRequest;
import com.allergyllm.platform.user.dto.LoginResponse;
import com.allergyllm.platform.user.dto.RegisterRequest;
import com.allergyllm.platform.user.dto.UserView;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class AuthService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final com.allergyllm.platform.security.RateLimitService rateLimitService;

    public AuthService(SysUserMapper userMapper, PasswordEncoder passwordEncoder, JwtUtil jwtUtil,
                       com.allergyllm.platform.security.RateLimitService rateLimitService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.rateLimitService = rateLimitService;
    }

    @Transactional
    public UserView register(RegisterRequest request) {
        if (userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, request.username())) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "用户名已存在");
        }
        assertUnique(request.phone(), SysUser::getPhone, "手机号已被使用");
        assertUnique(request.email(), SysUser::getEmail, "邮箱已被使用");

        SysUser user = new SysUser();
        user.setUsername(request.username());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setPhone(blankToNull(request.phone()));
        user.setEmail(blankToNull(request.email()));
        user.setRoleCode("USER");
        user.setAccountStatus(1);
        userMapper.insert(user);
        return UserView.from(user);
    }

    public LoginResponse login(LoginRequest request) {
        // DEC-076：15 分钟内失败 5 次锁定，防口令爆破
        if (rateLimitService.isLocked(request.username())) {
            throw new BizException(ErrorCode.TOO_MANY_REQUESTS, "登录失败次数过多，请 15 分钟后再试");
        }
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, request.username()));
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            rateLimitService.recordLoginFailure(request.username());
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (user.getAccountStatus() == null || user.getAccountStatus() != 1) {
            throw new BizException(ErrorCode.FORBIDDEN, "账号已被停用");
        }
        rateLimitService.clearLoginFailures(request.username());
        SysUser update = new SysUser();
        update.setUserId(user.getUserId());
        update.setLastLoginAt(LocalDateTime.now());
        userMapper.updateById(update);
        user.setLastLoginAt(update.getLastLoginAt());

        String token = jwtUtil.generate(user.getUserId(), user.getUsername(), user.getRoleCode());
        return LoginResponse.of(token, jwtUtil.expireSeconds(), user);
    }

    public UserView me(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "账号不存在");
        }
        return UserView.from(user);
    }

    private void assertUnique(String value,
                              com.baomidou.mybatisplus.core.toolkit.support.SFunction<SysUser, ?> column,
                              String message) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(column, value)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, message);
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
