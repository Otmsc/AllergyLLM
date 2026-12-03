package com.hnucm.allergy.llm;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 大模型服务门面：统一入口 + 非流式重试（网络/5xx 可重试，401/参数错误不重试）。
 * 更换模型只需替换注入的 LlmProvider 实现。
 */
@Service
public class LlmService {

    private static final Logger log = LoggerFactory.getLogger(LlmService.class);

    private final LlmProvider provider;
    private final LlmProperties properties;

    public LlmService(LlmProvider provider, LlmProperties properties) {
        this.provider = provider;
        this.properties = properties;
    }

    public boolean available() {
        return provider.available();
    }

    public String providerName() {
        return provider.name();
    }

    public String model() {
        return provider.model();
    }

    /**
     * 非流式调用，失败按策略重试；重试耗尽后抛出 LlmException，由上层降级。
     */
    public LlmReply chat(List<LlmTurn> messages) {
        LlmException last = null;
        int attempts = 1 + Math.max(0, properties.getMaxRetries());
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                return provider.chat(messages);
            } catch (LlmException ex) {
                last = ex;
                boolean retryable = isRetryable(ex) && attempt < attempts;
                log.warn("模型调用失败（第 {} 次，{}），{}：{}", attempt, ex.kind(),
                        retryable ? "将重试" : "不再重试", ex.getMessage());
                if (!retryable) {
                    break;
                }
                sleep(properties.getRetryBackoffMs() * attempt);
            }
        }
        throw last;
    }

    /** 流式调用不做重试；异常通过 sink.onError 回调。返回可取消句柄。 */
    public StreamHandle stream(List<LlmTurn> messages, LlmProvider.StreamSink sink) {
        if (!provider.available()) {
            sink.onError(new LlmException("NOT_CONFIGURED", "未配置 LLM API Key"));
            return StreamHandle.none();
        }
        return provider.stream(messages, sink);
    }

    private boolean isRetryable(LlmException ex) {
        return switch (ex.kind()) {
            case "TIMEOUT", "NETWORK" -> true;
            case "UNAUTHORIZED", "NOT_CONFIGURED", "API_ERROR" -> false;
            default -> ex.kind().startsWith("HTTP_5");
        };
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new LlmException("INTERRUPTED", "重试等待被中断", ex);
        }
    }
}
