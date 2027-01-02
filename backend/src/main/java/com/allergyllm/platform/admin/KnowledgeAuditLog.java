package com.allergyllm.platform.admin;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库变更审计日志（对应 knowledge_audit_log 表）。
 * before_data / after_data 以 JSON 字符串保存快照，避免多表共用主键时无法建立单一外键。
 */
@Data
@TableName("knowledge_audit_log")
public class KnowledgeAuditLog {

    @TableId(value = "audit_id", type = IdType.AUTO)
    private Long auditId;

    private Long operatorUserId;

    private String entityType;

    private Long entityId;

    private String operationType;

    private String beforeData;

    private String afterData;

    private String changeReason;

    private LocalDateTime createdAt;
}
