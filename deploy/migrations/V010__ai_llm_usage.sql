-- =====================================================================
-- 药安鉴 · LLM 调用用量统计迁移 V010（DEC-069 阶段四）
-- 背景：AI 工程化需要 token 消耗、调用延迟与成本估算的可观测数据；
--       新增 ai_llm_usage 表记录每次大模型调用（含流式首 token 延迟）。
-- 原则：只新增表，不修改现有数据；脚本可重复执行（幂等）；
--       不记录问题/回答正文，仅记录用量与延迟，避免敏感信息扩散。
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V010__ai_llm_usage.sql
-- =====================================================================

CREATE TABLE IF NOT EXISTS ai_llm_usage (
    usage_id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用量记录 ID',
    conversation_id   BIGINT       NULL COMMENT '关联会话 ID（无会话上下文时为空）',
    user_id           BIGINT       NULL COMMENT '调用用户 ID（无上下文时为空）',
    purpose           VARCHAR(30)  NOT NULL DEFAULT 'UNKNOWN' COMMENT '调用用途：AGENT/AGENT_STREAM/CHAT/CHAT_STREAM/ASSISTANT/UNKNOWN',
    provider          VARCHAR(50)  NOT NULL COMMENT '模型提供方标识，如 DEEPSEEK',
    model             VARCHAR(100) NOT NULL COMMENT '模型名称',
    prompt_tokens     INT          NULL COMMENT '输入 token 数（接口未返回时为空）',
    completion_tokens INT          NULL COMMENT '输出 token 数（接口未返回时为空）',
    total_tokens      INT          NULL COMMENT '总 token 数（接口未返回时为空）',
    first_token_ms    BIGINT       NULL COMMENT '流式首 token 延迟（毫秒；非流式为空）',
    elapsed_ms        INT          NOT NULL DEFAULT 0 COMMENT '调用总耗时（毫秒）',
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
    PRIMARY KEY (usage_id),
    KEY idx_llm_usage_created (created_at),
    KEY idx_llm_usage_conversation (conversation_id),
    KEY idx_llm_usage_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = 'LLM 调用用量与延迟统计（DEC-069，定期清理随审计保留策略）';

-- 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V010', 'LLM 调用用量统计 ai_llm_usage（DEC-069）')
ON DUPLICATE KEY UPDATE description = VALUES(description);
