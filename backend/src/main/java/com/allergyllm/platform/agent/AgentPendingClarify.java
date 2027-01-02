package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 症状追问待回答状态（DEC-106）：一次会话只保留最新一条，30 分钟有效。 */
@Data
@TableName("agent_pending_clarify")
public class AgentPendingClarify {

    @TableId(value = "clarify_id", type = IdType.AUTO)
    private Long clarifyId;

    private Long conversationId;

    private Long userId;

    private String kind;

    private Integer roundNo;

    private String payloadJson;

    private LocalDateTime expiresAt;

    private LocalDateTime createdAt;
}
