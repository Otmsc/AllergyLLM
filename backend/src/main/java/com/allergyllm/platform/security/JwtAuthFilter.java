package com.allergyllm.platform.security;

import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);

    private final JwtUtil jwtUtil;
    private final SysUserMapper userMapper;

    public JwtAuthFilter(JwtUtil jwtUtil, SysUserMapper userMapper) {
        this.jwtUtil = jwtUtil;
        this.userMapper = userMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                AuthUser tokenUser = jwtUtil.parse(token);
                SysUser dbUser = userMapper.selectById(tokenUser.userId());
                if (dbUser == null || dbUser.getAccountStatus() == null || dbUser.getAccountStatus() != 1) {
                    // 账号已停用或不存在时，令牌立即失效（BUG-013）
                    log.debug("账号不存在或已停用，忽略令牌 userId={}", tokenUser.userId());
                    SecurityContextHolder.clearContext();
                } else {
                    // 角色以数据库当前值为准，管理员调整角色后无需重新登录
                    String roleCode = dbUser.getRoleCode() == null ? tokenUser.roleCode() : dbUser.getRoleCode();
                    AuthUser user = new AuthUser(dbUser.getUserId(), dbUser.getUsername(), roleCode);
                    var authentication = new UsernamePasswordAuthenticationToken(
                            user, null, List.of(new SimpleGrantedAuthority("ROLE_" + roleCode)));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception ex) {
                log.debug("令牌解析失败: {}", ex.getMessage());
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
