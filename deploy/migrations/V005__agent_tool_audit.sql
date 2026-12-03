-- =====================================================================
-- 药安鉴 · AI Agent 工具调用审计与待确认写入迁移 V005
-- 目标：新增工具调用审计表与待确认写入草稿表，支撑单 Agent 受控工具调用
-- 原则：只新增表/列，不修改现有数据；脚本可重复执行
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V005__agent_tool_audit.sql
-- =====================================================================

-- 1. 工具调用审计：记录每次 Agent 工具调用的归属、脱敏参数、状态与耗时
CREATE TABLE IF NOT EXISTS ai_tool_call_log (
    log_id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '审计主键',
    conversation_id  BIGINT UNSIGNED NULL COMMENT '所属会话（可空：非会话场景的调用）',
    user_id          BIGINT UNSIGNED NOT NULL COMMENT '调用用户（来自后端认证上下文）',
    tool_name        VARCHAR(50) NOT NULL COMMENT '工具名（白名单内）',
    tool_params_json JSON NULL COMMENT '脱敏后的调用参数快照（不含敏感信息）',
    call_status      VARCHAR(20) NOT NULL COMMENT 'SUCCESS / FAILED / DENIED',
    error_message    VARCHAR(500) NULL COMMENT '失败/拒绝原因',
    duration_ms      INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '执行耗时（毫秒）',
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (log_id),
    KEY idx_tool_log_user (user_id, created_at),
    KEY idx_tool_log_conv (conversation_id),
    CONSTRAINT fk_tool_log_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'AI Agent 工具调用审计日志';

-- 2. 待确认写入草稿：用药/反应记录整理后先落草稿，用户明确确认后才真实写入
CREATE TABLE IF NOT EXISTS agent_pending_write (
    pending_id      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '草稿主键',
    conversation_id BIGINT UNSIGNED NOT NULL COMMENT '产生草稿的会话',
    user_id         BIGINT UNSIGNED NOT NULL COMMENT '草稿归属用户（来自后端认证上下文）',
    tool_name       VARCHAR(30) NOT NULL COMMENT 'MEDICATION / REACTION',
    draft_json      JSON NOT NULL COMMENT '结构化待确认内容',
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / EXECUTED / CANCELLED',
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    executed_at     DATETIME NULL COMMENT '确认写入时间',
    PRIMARY KEY (pending_id),
    KEY idx_pending_user_conv (user_id, conversation_id, status),
    KEY idx_pending_status (status),
    CONSTRAINT fk_pending_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'Agent 待确认写入草稿（用户确认后才落业务表）';

-- 3. ai_conversation_message 增列：工具调用摘要快照（幂等：information_schema 判断）
SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'ai_conversation_message'
      AND COLUMN_NAME = 'tool_calls_json');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE ai_conversation_message ADD COLUMN tool_calls_json JSON NULL COMMENT ''Agent 工具调用摘要快照''',
    'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4. 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V005', 'AI Agent 工具调用审计与待确认写入草稿')
ON DUPLICATE KEY UPDATE description = VALUES(description);
