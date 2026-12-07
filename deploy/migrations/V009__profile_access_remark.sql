-- =====================================================================
-- 药安鉴 · 家属授权备注迁移 V009（DEC-058）
-- 背景：家属通过邀请码绑定档案后，档案所有者需要为成员设置备注
--       （如"妈妈""岳父"），便于区分多个家属账号。
-- 原则：只新增可空列，不修改现有数据；脚本可重复执行（幂等）
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V009__profile_access_remark.sql
-- =====================================================================

SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'profile_access' AND COLUMN_NAME = 'member_remark');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE profile_access ADD COLUMN member_remark VARCHAR(50) NULL COMMENT ''家属备注（档案所有者设置）'' AFTER permission_code',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V009', '家属授权备注 member_remark（DEC-058）')
ON DUPLICATE KEY UPDATE description = VALUES(description);
