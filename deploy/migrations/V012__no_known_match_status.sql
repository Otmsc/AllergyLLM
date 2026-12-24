-- =====================================================================
-- 筛查零命中状态口径统一迁移 V012（DEC-076 外部评审整改 P1-5）
-- 背景：规则引擎零命中（未命中任何已审核规则）此前落库为 match_status='MATCHED'
--       + risk_level='UNKNOWN'，与文档「NO_KNOWN_MATCH」口径不一致，易被误读为已有命中。
-- 处理：代码已将零命中改为独立状态 NO_KNOWN_MATCH；本迁移仅回填历史数据。
-- 原则：幂等（重复执行影响 0 行）；不改变风险等级与命中数量。
-- 执行：mysql -uroot -p allergy_llm < V012__no_known_match_status.sql
-- =====================================================================

UPDATE screening_record
SET match_status = 'NO_KNOWN_MATCH'
WHERE match_status = 'MATCHED'
  AND risk_level = 'UNKNOWN'
  AND matched_count = 0;

-- 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V012', '筛查零命中状态统一为 NO_KNOWN_MATCH（历史 MATCHED+UNKNOWN+0 命中回填）')
ON DUPLICATE KEY UPDATE description = VALUES(description);
