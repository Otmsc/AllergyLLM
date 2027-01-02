package com.allergyllm.platform.llm;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * LLM 调用用量与延迟统计（DEC-069，V010）。
 * 只记录用量/延迟/归属，不记录问题与回答正文，避免敏感信息扩散。
 */
@Data
@TableName("ai_llm_usage")
public class AiLlmUsage {

    @TableId(value = "usage_id", type = IdType.AUTO)
    private Long usageId;

    private Long conversationId;

    private Long userId;

    /** AGENT / AGENT_STREAM / CHAT / CHAT_STREAM / ASSISTANT / UNKNOWN */
    private String purpose;

    private String provider;

    private String model;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    /** 流式首 token 延迟（毫秒）；非流式为空。 */
    private Long firstTokenMs;

    private Integer elapsedMs;

    private LocalDateTime createdAt;
}
