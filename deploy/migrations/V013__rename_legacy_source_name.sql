-- =====================================================================
-- 通用说明：清除历史知识来源名称中的旧项目名（仅数据回填，幂等）
-- 处理：knowledge_source 中 old source_name / publisher 含旧名者改为中性名称
-- 执行：mysql -uroot -p allergy_llm < V013__rename_legacy_source_name.sql
-- =====================================================================

SET NAMES utf8mb4;

UPDATE knowledge_source
SET source_name = '用药科普知识汇编（权威来源整理）'
WHERE source_name LIKE '%科普知识汇编（权威来源整理）'
  AND source_name <> '用药科普知识汇编（权威来源整理）';

UPDATE knowledge_source
SET publisher = '平台（管理员审核）'
WHERE publisher LIKE '%平台（管理员审核）'
  AND publisher <> '平台（管理员审核）';

-- 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V013', '历史知识来源名称去品牌化（用药科普知识汇编）')
ON DUPLICATE KEY UPDATE description = VALUES(description);
