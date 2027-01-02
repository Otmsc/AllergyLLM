package com.allergyllm.platform.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内限流与登录失败锁定（DEC-076，评审 P1：登录/注册/AI 无限流）。
 * 单实例部署口径；多实例时需外置（Redis 等），已在文档登记为已知限制。
 */
@Service
public class RateLimitService {

    private static final class Bucket {
        long windowStart;
        int count;
    }

    private static final class Failures {
        long firstAt;
        int count;
    }

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    /** 滑动窗口起点式计数：windowMs 内最多 max 次。 */
    public boolean allow(String key, int max, long windowMs) {
        long now = System.currentTimeMillis();
        Bucket bucket = buckets.compute(key, (k, b) -> {
            if (b == null || now - b.windowStart >= windowMs) {
                Bucket fresh = new Bucket();
                fresh.windowStart = now;
                fresh.count = 1;
                return fresh;
            }
            b.count++;
            return b;
        });
        return bucket.count <= max;
    }

    public void recordLoginFailure(String username) {
        long now = System.currentTimeMillis();
        failures.compute(username, (k, f) -> {
            if (f == null || now - f.firstAt >= 15 * 60_000L) {
                Failures fresh = new Failures();
                fresh.firstAt = now;
                fresh.count = 1;
                return fresh;
            }
            f.count++;
            return f;
        });
    }

    public boolean isLocked(String username) {
        Failures f = failures.get(username);
        return f != null && f.count >= 5 && System.currentTimeMillis() - f.firstAt < 15 * 60_000L;
    }

    public void clearLoginFailures(String username) {
        failures.remove(username);
    }

    @Scheduled(fixedDelay = 3_600_000L)
    public void cleanup() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Bucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue().windowStart > 24 * 3_600_000L) {
                it.remove();
            }
        }
        failures.entrySet().removeIf(e -> now - e.getValue().firstAt > 24 * 3_600_000L);
    }
}