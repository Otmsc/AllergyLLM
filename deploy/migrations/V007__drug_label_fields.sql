-- =====================================================================
-- 药安鉴 · 药品说明书字段迁移 V007
-- 背景：药品标签导入阶段在开发库为 drug 表增加了 8 个说明书字段，
--       但未沉淀为迁移脚本，导致权威 DDL 与代码实体不一致
--       （生产首次初始化导入知识种子时报 Unknown column 'full_name'）。
-- 原则：只新增列，不修改现有数据；脚本可重复执行（幂等）
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V007__drug_label_fields.sql
-- =====================================================================

-- 1. 完整名称
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'drug' AND COLUMN_NAME = 'full_name');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE drug ADD COLUMN full_name VARCHAR(255) NULL COMMENT ''药品完整名称'' AFTER brand_name',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 英文名
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'drug' AND COLUMN_NAME = 'english_name');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE drug ADD COLUMN english_name VARCHAR(150) NULL COMMENT ''英文名'' AFTER full_name',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. 图片 URL
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'drug' AND COLUMN_NAME = 'image_url');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE drug ADD COLUMN image_url VARCHAR(512) NULL COMMENT ''药品图片URL'' AFTER strength',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 4. 用法用量
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'drug' AND COLUMN_NAME = 'usage_dosage');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE drug ADD COLUMN usage_dosage TEXT NULL COMMENT ''用法用量（说明书原文）'' AFTER image_url',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5. 适应症
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'drug' AND COLUMN_NAME = 'indications');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE drug ADD COLUMN indications TEXT NULL COMMENT ''适应症（说明书原文）'' AFTER usage_dosage',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 6. 禁忌
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'drug' AND COLUMN_NAME = 'contraindications');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE drug ADD COLUMN contraindications TEXT NULL COMMENT ''禁忌（说明书原文）'' AFTER indications',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 7. 不良反应
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'drug' AND COLUMN_NAME = 'adverse_reactions');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE drug ADD COLUMN adverse_reactions TEXT NULL COMMENT ''不良反应（说明书原文）'' AFTER contraindications',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 8. 贮藏
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'drug' AND COLUMN_NAME = 'storage');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE drug ADD COLUMN storage TEXT NULL COMMENT ''贮藏（说明书原文）'' AFTER adverse_reactions',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 9. 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V007', '药品说明书字段（完整名称/英文名/图片/用法用量/适应症/禁忌/不良反应/贮藏）')
ON DUPLICATE KEY UPDATE description = VALUES(description);
