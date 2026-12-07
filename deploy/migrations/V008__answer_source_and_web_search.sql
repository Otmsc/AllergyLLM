-- =====================================================================
-- 药安鉴 · AI 助手通用知识兜底 + CRAG 外部增强迁移 V008
-- 目标：
--   1) ai_conversation_message 增加 answer_source 列（回答来源四+一态标注）
--   2) 新增 ai_web_search_usage 外部搜索配额表（单用户/全局每日限额，原子扣减）
-- 原则：只新增列/表，不修改现有数据；脚本可重复执行
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V008__answer_source_and_web_search.sql
-- =====================================================================

-- 1. 回答来源标注（RULE_ENGINE / KNOWLEDGE_BASE / LLM_GENERAL / LOCAL_TEMPLATE / EXTERNAL_AUGMENTED）
SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'ai_conversation_message'
      AND COLUMN_NAME = 'answer_source');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE ai_conversation_message ADD COLUMN answer_source VARCHAR(20) NULL COMMENT ''回答来源（RULE_ENGINE/KNOWLEDGE_BASE/LLM_GENERAL/LOCAL_TEMPLATE/EXTERNAL_AUGMENTED）''',
    'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 外部搜索配额表：user_id=0 行为全局计数；主键 (user_id, usage_date) 保证并发原子扣减
CREATE TABLE IF NOT EXISTS ai_web_search_usage (
    user_id     BIGINT NOT NULL COMMENT '用户 ID；0 表示全局计数行',
    usage_date  DATE   NOT NULL COMMENT '计数日期（服务器本地时区）',
    used_count  INT    NOT NULL DEFAULT 0 COMMENT '当日已发起的外部搜索次数（含失败）',
    updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, usage_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'AI 助手外部搜索每日配额（单用户/全局）';

-- 3. 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V008', 'AI 回答来源标注列与外部搜索配额表')
ON DUPLICATE KEY UPDATE description = VALUES(description);
