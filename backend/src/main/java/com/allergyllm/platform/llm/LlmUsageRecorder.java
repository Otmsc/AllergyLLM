package com.allergyllm.platform.llm;

import com.allergyllm.platform.mapper.AiLlmUsageMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * LLM 用量落库（DEC-069 阶段四）。旁路审计能力：
 * 任何落库失败只告警，绝不影响问答主链路；disabled() 供旧构造器与测试使用。
 */
@Component
public class LlmUsageRecorder {

    private static final Logger log = LoggerFactory.getLogger(LlmUsageRecorder.class);

    private final AiLlmUsageMapper mapper;

    public LlmUsageRecorder(AiLlmUsageMapper mapper) {
        this.mapper = mapper;
    }

    public static LlmUsageRecorder disabled() {
        return new LlmUsageRecorder(null);
    }

    public void record(LlmUsageContext.Context context, String provider, String model,
                       LlmUsage usage, Long firstTokenMs, long elapsedMs) {
        if (mapper == null) {
            return;
        }
        try {
            AiLlmUsage row = new AiLlmUsage();
            row.setConversationId(context == null ? null : context.conversationId());
            row.setUserId(context == null ? null : context.userId());
            row.setPurpose(context == null || context.purpose() == null ? "UNKNOWN" : context.purpose());
            row.setProvider(provider);
            row.setModel(model);
            if (usage != null) {
                row.setPromptTokens(usage.promptTokens());
                row.setCompletionTokens(usage.completionTokens());
                row.setTotalTokens(usage.totalTokens());
            }
            row.setFirstTokenMs(firstTokenMs);
            row.setElapsedMs((int) Math.min(Integer.MAX_VALUE, Math.max(0, elapsedMs)));
            row.setCreatedAt(LocalDateTime.now());
            mapper.insert(row);
        } catch (Exception ex) {
            log.warn("LLM 用量落库失败（不影响问答主链路）：{}", ex.getMessage());
        }
    }
}
