-- =====================================================================
-- 药安鉴 · AI 基础问答会话迁移 V004
-- 目标：新增 AI 会话与消息表，支撑多轮问答、证据引用与风险快照
-- 原则：只新增表，不修改/删除现有业务数据；脚本可重复执行
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V004__ai_conversation.sql
-- =====================================================================

-- 1. AI 会话：必须与用户绑定，删除为软删除（结束会话）
CREATE TABLE IF NOT EXISTS ai_conversation (
    conversation_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '会话主键',
    user_id         BIGINT UNSIGNED NOT NULL COMMENT '会话所有者',
    title           VARCHAR(120) NULL COMMENT '会话标题（取首条问题前 120 字）',
    record_status   TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 进行中 / 0 已结束或删除',
    message_count   INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '消息条数冗余，用于列表展示',
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (conversation_id),
    KEY idx_conv_user_status (user_id, record_status),
    KEY idx_conv_updated (user_id, updated_at),
    CONSTRAINT fk_conv_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'AI 问答会话';

-- 2. AI 会话消息：保存问答、引用证据、相关药品与风险快照
CREATE TABLE IF NOT EXISTS ai_conversation_message (
    message_id        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '消息主键',
    conversation_id   BIGINT UNSIGNED NOT NULL COMMENT '所属会话',
    role              VARCHAR(20) NOT NULL COMMENT 'USER / ASSISTANT',
    content           TEXT NOT NULL COMMENT '消息正文',
    citations_json    JSON NULL COMMENT '引用证据快照',
    related_drugs_json JSON NULL COMMENT '相关药品快照',
    risk_result_json  JSON NULL COMMENT '风险筛查结果快照（未调用筛查服务时为 NULL）',
    warning           VARCHAR(500) NULL COMMENT '安全提示',
    evidence_status   VARCHAR(20) NOT NULL DEFAULT 'SUFFICIENT' COMMENT 'SUFFICIENT / INSUFFICIENT',
    llm_provider      VARCHAR(50) NULL COMMENT '回答提供方：DEEPSEEK / LOCAL_FALLBACK',
    llm_model         VARCHAR(100) NULL COMMENT '模型名称',
    fallback          TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '1 模型失败降级为本地模板',
    token_count       INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '消息字符数近似',
    record_status     TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 有效 / 0 删除',
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (message_id),
    KEY idx_msg_conv (conversation_id, message_id),
    CONSTRAINT fk_msg_conv FOREIGN KEY (conversation_id) REFERENCES ai_conversation (conversation_id)
        ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'AI 问答消息';

INSERT INTO knowledge_schema_version (version, description)
VALUES ('V004', 'AI 基础问答会话与消息表')
ON DUPLICATE KEY UPDATE description = VALUES(description);
