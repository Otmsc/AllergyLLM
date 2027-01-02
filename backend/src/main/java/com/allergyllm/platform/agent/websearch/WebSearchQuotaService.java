package com.allergyllm.platform.agent.websearch;

import com.allergyllm.platform.mapper.AiWebSearchUsageMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 外部搜索防滥用限额（确定性实现，无需 Redis）：
 * 1) 单用户最小间隔（内存时间戳，重启丢失可接受）；
 * 2) 全局每日上限（user_id=0 计数行，防多账号薅额度）；
 * 3) 单用户每日配额。
 * 扣减为条件 UPDATE，并发下不超发；按「实际发起的搜索链」计数，
 * 失败/超时不返还（防止用超时刷免费请求）；用户扣减失败时回滚全局计数。
 */
@Service
public class WebSearchQuotaService {

    private final AiWebSearchUsageMapper usageMapper;
    private final WebSearchProperties properties;
    private final ConcurrentHashMap<Long, Long> lastAttemptAt = new ConcurrentHashMap<>();

    public WebSearchQuotaService(AiWebSearchUsageMapper usageMapper, WebSearchProperties properties) {
        this.usageMapper = usageMapper;
        this.properties = properties;
    }

    /** 通过返回 null（配额已原子扣减）；拒绝返回原因文案。 */
    public String tryAcquire(long userId) {
        long now = System.currentTimeMillis();
        Long last = lastAttemptAt.get(userId);
        if (last != null && now - last < properties.getMinIntervalMs()) {
            return "外部检索请求过于频繁，请稍后再试。";
        }
        LocalDate today = LocalDate.now();
        usageMapper.ensureRow(0L, today);
        usageMapper.ensureRow(userId, today);
        if (usageMapper.incrementIfBelow(0L, today, properties.getGlobalDailyLimit()) == 0) {
            return "今日平台外部检索总额度已用完，本次回答基于模型通用知识。";
        }
        if (usageMapper.incrementIfBelow(userId, today, properties.getPerUserDailyLimit()) == 0) {
            usageMapper.decrement(0L, today);
            return "今日个人外部检索额度已用完（" + properties.getPerUserDailyLimit()
                    + " 次/日），本次回答基于模型通用知识。";
        }
        lastAttemptAt.put(userId, now);
        return null;
    }
}
