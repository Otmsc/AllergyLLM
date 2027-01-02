package com.allergyllm.platform.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 轻量健康探测接口（DEC-109）：仅供前端在后端重启/冷启动期间探测服务是否就绪。
 * 不访问数据库、不写日志，避免用 GET /api/auth/login 之类只支持 POST 的接口探测时产生 500。
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    @GetMapping
    public ApiResponse<Map<String, String>> health() {
        return ApiResponse.ok(Map.of("status", "UP"));
    }
}
