-- =====================================================================
-- DEC-044 知识丰富：登记科普知识汇编来源（仅数据，不改表结构）
-- 依据：中国药典2020年版、WHO/IUIS 过敏原命名数据库、WAO 严重过敏反应指南、
--       EAACI/NIAID 食物过敏指南、中华医学会变态反应学分会共识等公开权威资料，
--       由平台整理撰写并逐篇经管理员审核（用户授权 DEC-044）。
-- 执行：mysql -uroot -p allergy_llm < scripts/dec044_knowledge_source.sql
-- =====================================================================

USE allergy_llm;
SET NAMES utf8mb4;

INSERT INTO knowledge_source (source_name, source_type, publisher, source_url, document_title,
                              published_date, revision_date, retrieved_at, license_note, source_status)
SELECT '药安鉴科普知识汇编（权威来源整理）', 'MANUAL_REVIEW',
       '药安鉴平台（管理员审核）', NULL,
       '过敏与用药安全科普知识汇编', '2026-12-05', NULL, NOW(),
       '依据公开权威资料（中国药典2020年版、WHO/IUIS过敏原命名数据库、WAO严重过敏反应指南、EAACI/NIAID食物过敏指南、中华医学会变态反应学分会共识等）由平台整理撰写，逐篇经管理员审核后发布；不复制任何来源正文。', 1
WHERE NOT EXISTS (SELECT 1 FROM knowledge_source WHERE source_name = '药安鉴科普知识汇编（权威来源整理）');

SELECT source_id, source_name, source_type FROM knowledge_source
WHERE source_name = '药安鉴科普知识汇编（权威来源整理）';
