package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Agent 工具调用审计日志。参数只存脱敏快照，不记录不必要的敏感数据。
 */
@Data
@TableName("ai_tool_call_log")
public class AiToolCallLog {

    @TableId(value = "log_id", type = IdType.AUTO)
    private Long logId;

    private Long conversationId;

    private Long userId;

    private String toolName;

    private String toolParamsJson;

    /** SUCCESS / FAILED / DENIED */
    private String callStatus;

    private String errorMessage;

    private Integer durationMs;

    private LocalDateTime createdAt;
}
