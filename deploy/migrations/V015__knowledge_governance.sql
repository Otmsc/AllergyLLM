-- =====================================================================
-- 知识治理迁移 V015（DEC-083：方案 2 规则版本/图谱 + 方案 6 管理端治理）
-- 背景：导入批次队列需要保留原始上传文件以支持失败重试，并记录重试来源批次。
-- 原则：只新增可空列/带默认值列，不改历史数据；脚本可重复执行（幂等）。
-- 执行：mysql --default-character-set=utf8mb4 -uroot -p allergy_llm < V015__knowledge_governance.sql
-- =====================================================================

SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'knowledge_import_batch' AND COLUMN_NAME = 'file_content');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE knowledge_import_batch ADD COLUMN file_content MEDIUMBLOB NULL COMMENT ''原始上传文件内容（仅用于失败重试，不对外返回）'' AFTER error_file_name',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'knowledge_import_batch' AND COLUMN_NAME = 'retry_of_batch_id');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE knowledge_import_batch ADD COLUMN retry_of_batch_id BIGINT UNSIGNED NULL COMMENT ''重试来源批次；首次导入为空'' AFTER file_content',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'knowledge_import_batch' AND COLUMN_NAME = 'retry_count');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE knowledge_import_batch ADD COLUMN retry_count INT UNSIGNED NOT NULL DEFAULT 0 COMMENT ''累计重试次数'' AFTER retry_of_batch_id',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V015', '导入批次原始文件/重试链路（DEC-083 知识治理）')
ON DUPLICATE KEY UPDATE description = VALUES(description);
