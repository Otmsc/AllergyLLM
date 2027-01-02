package com.allergyllm.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 入口限流（DEC-076）：登录 20 次/分/IP、注册 5 次/时/IP、AI 60 次/分/IP
 * + AI 每用户 100 次/日 + 全局 2000 次/日（LLM 费用熔断）。超限返回 42901。
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;

    public RateLimitFilter(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String ip = clientIp(request);
        String limitKey = null;
        int max = 0;
        long window = 0;
        if ("POST".equalsIgnoreCase(request.getMethod()) && path.endsWith("/api/auth/login")) {
            limitKey = "login:" + ip;
            max = 20;
            window = 60_000L;
        } else if ("POST".equalsIgnoreCase(request.getMethod()) && path.endsWith("/api/auth/register")) {
            limitKey = "register:" + ip;
            max = 5;
            window = 3_600_000L;
        } else if (path.startsWith("/api/ai/")) {
            limitKey = "ai:" + ip;
            max = 60;
            window = 60_000L;
            if (!rateLimitService.allow("ai-day-global", 2000, 24 * 3_600_000L)) {
                reject(response, "今日 AI工具 调用总量已达上限，请稍后再试");
                return;
            }
            AuthUser user = currentUser();
            if (user != null && !rateLimitService.allow("ai-day-user:" + user.userId(), 100, 24 * 3_600_000L)) {
                reject(response, "今日 AI助手 问答次数已达上限（100 次/日），请明日再试");
                return;
            }
        }
        if (limitKey != null && !rateLimitService.allow(limitKey, max, window)) {
            reject(response, "请求过于频繁，请稍后再试");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private AuthUser currentUser() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AuthUser user ? user : null;
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private static void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(429);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":42901,\"message\":\"" + message + "\",\"data\":null}");
    }
}