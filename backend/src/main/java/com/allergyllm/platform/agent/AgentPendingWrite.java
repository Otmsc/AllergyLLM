package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 待确认写入草稿：工具六/七只产草稿，用户明确确认后才调用真实写入接口。
 */
@Data
@TableName("agent_pending_write")
public class AgentPendingWrite {

    @TableId(value = "pending_id", type = IdType.AUTO)
    private Long pendingId;

    private Long conversationId;

    private Long userId;

    /** MEDICATION / REACTION */
    private String toolName;

    private String draftJson;

    /** PENDING / EXECUTED / CANCELLED */
    private String status;

    private LocalDateTime createdAt;

    private LocalDateTime executedAt;
}
