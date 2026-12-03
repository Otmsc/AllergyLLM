-- =====================================================================
-- 药安鉴 · AI 助手前端体验数据列迁移 V006
-- 目标：ai_conversation_message 增加风险明细与证据快照列，支撑前端
--       风险结果卡片与证据展示组件（结构化数据，非仅文本）
-- 原则：只新增列，不修改现有数据；脚本可重复执行
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V006__agent_risk_details.sql
-- =====================================================================

-- 1. 风险明细快照（命中成分/过敏原/依据/来源/需核实信息，来自规则引擎工具四）
SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'ai_conversation_message'
      AND COLUMN_NAME = 'risk_details_json');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE ai_conversation_message ADD COLUMN risk_details_json JSON NULL COMMENT ''风险明细快照（规则引擎四态/命中成分/过敏原/依据）''',
    'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 证据快照（来源名称/文档标题/对应内容/审核状态，来自知识库检索与规则命中）
SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'ai_conversation_message'
      AND COLUMN_NAME = 'evidence_json');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE ai_conversation_message ADD COLUMN evidence_json JSON NULL COMMENT ''证据快照（来源/标题/片段/审核状态）''',
    'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V006', 'AI 会话消息风险明细与证据快照列')
ON DUPLICATE KEY UPDATE description = VALUES(description);
