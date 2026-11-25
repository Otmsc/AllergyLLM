-- =====================================================================
-- 示例数据（开发与演示用，非真实医学依据）
-- 依赖：先执行 schema.sql
-- 说明：仅用于验证核心筛查链路；密码哈希为占位值，无法用于登录
-- =====================================================================

USE allergy_llm;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

TRUNCATE TABLE knowledge_audit_log;
TRUNCATE TABLE adverse_reaction;
TRUNCATE TABLE medication_record;
TRUNCATE TABLE ai_advice_record;
TRUNCATE TABLE screening_detail;
TRUNCATE TABLE screening_record;
TRUNCATE TABLE ingredient_allergen;
TRUNCATE TABLE drug_ingredient;
TRUNCATE TABLE ingredient_alias;
TRUNCATE TABLE ingredient;
TRUNCATE TABLE drug_source;
TRUNCATE TABLE drug_alias;
TRUNCATE TABLE drug;
TRUNCATE TABLE knowledge_source;
TRUNCATE TABLE profile_allergy;
TRUNCATE TABLE allergen_alias;
TRUNCATE TABLE allergen;
TRUNCATE TABLE profile_access;
TRUNCATE TABLE user_profile;
TRUNCATE TABLE sys_user;

SET FOREIGN_KEY_CHECKS = 1;

-- 账户：admin / alice / bob（占位哈希，阶段 2 由注册接口生成真实 bcrypt）
INSERT INTO sys_user (user_id, username, password_hash, phone, email, role_code, account_status) VALUES
(1, 'admin', '$2a$10$PLACEHOLDERHASHPLACEHOLDERHASHPLACEHOLDERHASH000000000000', '13800000000', 'admin@example.com', 'ADMIN', 1),
(2, 'alice', '$2a$10$PLACEHOLDERHASHPLACEHOLDERHASHPLACEHOLDERHASH000000000000', '13800000001', 'alice@example.com', 'USER', 1),
(3, 'bob',   '$2a$10$PLACEHOLDERHASHPLACEHOLDERHASHPLACEHOLDERHASH000000000000', '13800000002', 'bob@example.com',   'USER', 1);

-- 健康档案：alice 本人档案 + 其子档案；bob 获只读授权
INSERT INTO user_profile (profile_id, owner_user_id, linked_user_id, profile_name, relation_to_owner, remark, is_default, profile_status) VALUES
(1, 2, NULL, 'Alice 本人', 'SELF',  '示例档案', 1, 1),
(2, 2, NULL, 'Alice 之子', 'CHILD', '儿童档案示例', 0, 1);

INSERT INTO profile_access (access_id, profile_id, user_id, permission_code, granted_by_user_id, access_status) VALUES
(1, 1, 3, 'VIEW', 2, 1);

-- 过敏原
INSERT INTO allergen (allergen_id, standard_name, category_code, description, risk_note, record_status) VALUES
(1, '青霉素类', 'DRUG', 'β-内酰胺类抗生素过敏原', '曾出现严重反应者应避免自行用药', 1),
(2, '头孢菌素类', 'DRUG', '头孢类抗生素过敏原', '与青霉素类可能存在交叉过敏', 1),
(3, '磺胺类', 'DRUG', '磺胺类抗菌药过敏原', NULL, 1),
(4, '乳糖', 'FOOD', '乳糖不耐受相关', '乳糖不耐受不等于过敏', 1);

INSERT INTO allergen_alias (allergen_id, alias_name, language_code) VALUES
(1, '盘尼西林', 'zh-CN'),
(1, '青霉素', 'zh-CN'),
(2, '头孢', 'zh-CN');

-- 个人过敏记录
INSERT INTO profile_allergy (profile_allergy_id, profile_id, allergen_id, reaction_desc, severity_code, record_status, source_type, confirmed_date, note) VALUES
(1, 1, 1, '服用阿莫西林后出现皮疹、瘙痒', 'HIGH', 'CONFIRMED', 'CLINICAL_RECORD', '2023-05-10', '门诊病历记录'),
(2, 2, 2, '服用头孢后出现轻度荨麻疹', 'MEDIUM', 'SUSPECTED', 'SELF_REPORTED', NULL, '待医生确认'),
(3, 1, 4, '饮奶后腹胀', 'LOW', 'CONFIRMED', 'SELF_REPORTED', '2022-08-01', '乳糖不耐受');

-- 知识来源
INSERT INTO knowledge_source (source_id, source_name, source_type, publisher, document_title, document_no, published_date, revision_date, license_note, created_by, source_status) VALUES
(1, '国家药品监督管理局药品说明书', 'REGULATORY_LABEL', '国家药品监督管理局', '阿莫西林胶囊说明书', '国药准字示例', '2023-01-01', '2023-06-01', '仅用于课程设计演示', 1, 1),
(2, '中国药典 2020 年版', 'OFFICIAL_DATABASE', '国家药典委员会', '中国药典二部', NULL, '2020-05-01', NULL, '仅引用条目名称，不复制正文', 1, 1);

-- 药品
INSERT INTO drug (drug_id, generic_name, brand_name, manufacturer, approval_no, dosage_form, strength, region_code, label_version, drug_status) VALUES
(1, '阿莫西林胶囊', '阿莫仙', '示例制药有限公司', '国药准字H00000001', '胶囊剂', '0.25g', 'CN', '2023-06', 1),
(2, '头孢克肟片', NULL, '示例制药有限公司', '国药准字H00000002', '片剂', '0.1g', 'CN', '2022-11', 1),
(3, '布洛芬缓释胶囊', '芬必得', '示例制药有限公司', '国药准字H00000003', '胶囊剂', '0.3g', 'CN', '2023-03', 1);

INSERT INTO drug_alias (drug_id, alias_name, alias_type, source_id) VALUES
(1, '阿莫仙', 'BRAND', 1);

INSERT INTO drug_source (drug_id, source_id, source_item_ref, is_primary, verified_status, verified_by, verified_at) VALUES
(1, 1, '成分项', 1, 'VERIFIED', 1, '2026-01-10 10:00:00'),
(2, 2, '二部·头孢克肟', 1, 'VERIFIED', 1, '2026-01-10 10:00:00'),
(3, 2, '二部·布洛芬', 1, 'PENDING', NULL, NULL);

-- 成分
INSERT INTO ingredient (ingredient_id, standard_name, english_name, ingredient_type, description, record_status) VALUES
(1, '阿莫西林', 'Amoxicillin', 'ACTIVE', '青霉素类抗生素', 1),
(2, '头孢克肟', 'Cefixime', 'ACTIVE', '第三代头孢菌素', 1),
(3, '布洛芬', 'Ibuprofen', 'ACTIVE', '非甾体抗炎药', 1),
(4, '乳糖', 'Lactose', 'EXCIPIENT', '常用填充剂', 1),
(5, '淀粉', 'Starch', 'EXCIPIENT', '常用填充剂', 1);

INSERT INTO ingredient_alias (ingredient_id, alias_name, language_code) VALUES
(1, '羟氨苄青霉素', 'zh-CN'),
(2, '头孢克肟三水合物', 'zh-CN');

-- 药品成分
INSERT INTO drug_ingredient (drug_ingredient_id, drug_id, ingredient_id, ingredient_role, content_desc, sort_no) VALUES
(1, 1, 1, 'ACTIVE', '0.25g/粒', 1),
(2, 1, 5, 'EXCIPIENT', NULL, 2),
(3, 2, 2, 'ACTIVE', '0.1g/片', 1),
(4, 2, 4, 'EXCIPIENT', NULL, 2),
(5, 3, 3, 'ACTIVE', '0.3g/粒', 1),
(6, 3, 5, 'EXCIPIENT', NULL, 2);

-- 成分-过敏原规则（仅 APPROVED 参与正式筛查）
INSERT INTO ingredient_allergen (relation_id, ingredient_id, allergen_id, match_type, risk_level, match_basis, source_id, review_status, reviewed_by, reviewed_at) VALUES
(1, 1, 1, 'DIRECT', 'HIGH', '阿莫西林属青霉素类，与档案中青霉素类过敏直接对应', 1, 'APPROVED', 1, '2026-01-11 09:00:00'),
(2, 2, 2, 'DIRECT', 'MEDIUM', '头孢克肟属头孢菌素类', 2, 'APPROVED', 1, '2026-01-11 09:10:00'),
(3, 2, 1, 'CROSS_REACTIVITY', 'MEDIUM', '头孢菌素类与青霉素类存在交叉过敏可能，需人工确认', 2, 'PENDING', NULL, NULL);

-- 筛查记录（示例：alice 查阿莫西林）
INSERT INTO screening_record (screening_id, profile_id, operator_user_id, drug_id, input_drug_name, drug_name_snapshot, manufacturer_snapshot, strength_snapshot, label_version_snapshot, match_status, risk_level, matched_count, result_summary) VALUES
(1, 1, 2, 1, '阿莫西林', '阿莫西林胶囊', '示例制药有限公司', '0.25g', '2023-06', 'MATCHED', 'HIGH', 1, '命中 1 条：阿莫西林与青霉素类过敏直接相关');

INSERT INTO screening_detail (detail_id, screening_id, ingredient_id, drug_ingredient_id, profile_allergy_id, allergen_id, relation_id, ingredient_name_snapshot, ingredient_role_snapshot, allergen_name_snapshot, allergy_record_snapshot, match_basis_snapshot, source_title_snapshot, match_status, match_type, reason, source_id) VALUES
(1, 1, 1, 1, 1, 1, 1, '阿莫西林', 'ACTIVE', '青霉素类', '皮疹、瘙痒（HIGH，已确认）', '阿莫西林属青霉素类，与档案中青霉素类过敏直接对应', '阿莫西林胶囊说明书', 'HIT', 'DIRECT', '成分与过敏原直接匹配', 1);

-- AI 辅助建议（示例文本，仅用于结构演示）
INSERT INTO ai_advice_record (advice_id, screening_id, provider, model_name, prompt_version, input_summary, response_text, request_status, error_message, prompt_tokens, completion_tokens, latency_ms) VALUES
(1, 1, 'example-provider', 'example-model', 'v0.1', '{"riskLevel":"HIGH","hitCount":1,"matchTypes":["DIRECT"]}', '本次筛查命中 1 条规则：阿莫西林属于青霉素类，与您档案中已确认的青霉素过敏直接相关。该结果仅表示规则层面的关联，不构成诊断。建议携带过敏史信息咨询医生或药师，不要自行调整用药；如出现呼吸困难、面唇肿胀等情况请立即就医。', 'SUCCESS', NULL, 120, 180, 850);

-- 用药记录与反应日志（扩展功能示例）
INSERT INTO medication_record (medication_id, profile_id, drug_id, drug_name_snapshot, dose_desc, frequency_desc, start_date, end_date, medication_status, note, created_by) VALUES
(1, 1, 1, '阿莫西林胶囊', '0.25g', '每日三次', '2023-05-08', '2023-05-10', 'COMPLETED', '服药第 2 天出现皮疹', 2);

INSERT INTO adverse_reaction (reaction_id, profile_id, medication_id, drug_name_snapshot, occurred_at, symptom_desc, severity_code, outcome_desc, report_source, note) VALUES
(1, 1, 1, '阿莫西林胶囊', '2023-05-09 20:00:00', '四肢皮疹伴瘙痒', 'HIGH', '停药并就诊后缓解', 'USER', '与档案记录一致');

-- 审计日志示例
INSERT INTO knowledge_audit_log (operator_user_id, entity_type, entity_id, operation_type, before_data, after_data, change_reason) VALUES
(1, 'RULE', 1, 'REVIEW', NULL, '{"reviewStatus":"APPROVED"}', '依据说明书核对通过');
