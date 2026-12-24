-- =====================================================================
-- 药物过敏风险智能筛查与安全用药平台 数据库结构
-- 依据：数据库设计说明书 3.3.2（20 张表）
-- 环境：MySQL 8.0，utf8mb4 / utf8mb4_0900_ai_ci，InnoDB
-- 说明：本文件为阶段 1 交付的权威 DDL，字段与约束须与说明书一致
-- =====================================================================

CREATE DATABASE IF NOT EXISTS allergy_llm
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE allergy_llm;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- 1. 用户账户表
DROP TABLE IF EXISTS sys_user;
CREATE TABLE sys_user (
    user_id        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户账户主键',
    username       VARCHAR(50)  NOT NULL COMMENT '登录用户名',
    password_hash  VARCHAR(255) NOT NULL COMMENT '密码哈希值',
    phone          VARCHAR(20)  NULL COMMENT '手机号',
    email          VARCHAR(100) NULL COMMENT '电子邮箱',
    role_code      VARCHAR(20)  NOT NULL DEFAULT 'USER' COMMENT 'USER 普通用户 / ADMIN 管理员',
    account_status TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    last_login_at  DATETIME NULL COMMENT '最近登录时间',
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_user_username (username),
    UNIQUE KEY uk_user_phone (phone),
    UNIQUE KEY uk_user_email (email),
    KEY idx_user_role (role_code),
    KEY idx_user_status (account_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户账户';

-- 2. 用户健康档案表
DROP TABLE IF EXISTS user_profile;
CREATE TABLE user_profile (
    profile_id        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '健康档案主键',
    owner_user_id     BIGINT UNSIGNED NOT NULL COMMENT '档案所有者账户',
    linked_user_id    BIGINT UNSIGNED NULL COMMENT '绑定的成员账户；本人档案为空',
    profile_name      VARCHAR(50) NOT NULL COMMENT '档案显示名称',
    relation_to_owner VARCHAR(20) NOT NULL DEFAULT 'SELF' COMMENT 'SELF/PARENT/CHILD/SPOUSE/OTHER',
    remark            VARCHAR(255) NULL COMMENT '档案备注',
    is_default        TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '1 默认档案 / 0 否',
    profile_status    TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 正常 / 0 停用',
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (profile_id),
    UNIQUE KEY uk_profile_linked_user (linked_user_id),
    KEY idx_profile_owner (owner_user_id),
    CONSTRAINT fk_profile_owner FOREIGN KEY (owner_user_id) REFERENCES sys_user (user_id),
    CONSTRAINT fk_profile_linked_user FOREIGN KEY (linked_user_id) REFERENCES sys_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户健康档案';

-- 3. 档案共享授权表
DROP TABLE IF EXISTS profile_access;
CREATE TABLE profile_access (
    access_id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '授权记录主键',
    profile_id        BIGINT UNSIGNED NOT NULL COMMENT '被授权访问的档案',
    user_id           BIGINT UNSIGNED NOT NULL COMMENT '获得授权的账户',
    permission_code   VARCHAR(20) NOT NULL DEFAULT 'VIEW' COMMENT 'VIEW 只读 / EDIT 可编辑',
    member_remark     VARCHAR(50) NULL COMMENT '家属备注（档案所有者设置）',
    granted_by_user_id BIGINT UNSIGNED NOT NULL COMMENT '授权操作人账户',
    access_status     TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 有效 / 0 已撤销',
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (access_id),
    UNIQUE KEY uk_access_profile_user (profile_id, user_id),
    KEY idx_access_user (user_id),
    KEY idx_access_status (access_status),
    CONSTRAINT fk_access_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id),
    CONSTRAINT fk_access_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id),
    CONSTRAINT fk_access_granted_by FOREIGN KEY (granted_by_user_id) REFERENCES sys_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='档案共享授权';

-- 4. 过敏原信息表
DROP TABLE IF EXISTS allergen;
CREATE TABLE allergen (
    allergen_id   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '过敏原主键',
    standard_name VARCHAR(100) NOT NULL COMMENT '过敏原标准名称',
    category_code VARCHAR(30)  NOT NULL DEFAULT 'DRUG' COMMENT 'DRUG/FOOD/OTHER',
    description   VARCHAR(500) NULL COMMENT '过敏原说明',
    risk_note     VARCHAR(500) NULL COMMENT '知识库提示说明，不作为诊断结论',
    record_status TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (allergen_id),
    UNIQUE KEY uk_allergen_name (standard_name),
    KEY idx_allergen_category (category_code),
    KEY idx_allergen_status (record_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='过敏原信息';

-- 5. 过敏原别名表
DROP TABLE IF EXISTS allergen_alias;
CREATE TABLE allergen_alias (
    alias_id      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '别名记录主键',
    allergen_id   BIGINT UNSIGNED NOT NULL COMMENT '对应标准过敏原',
    alias_name    VARCHAR(100) NOT NULL COMMENT '过敏原别名',
    language_code VARCHAR(10)  NOT NULL DEFAULT 'zh-CN' COMMENT '语言代码',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (alias_id),
    UNIQUE KEY uk_allergen_alias (allergen_id, alias_name),
    KEY idx_allergen_alias_name (alias_name),
    CONSTRAINT fk_allergen_alias_allergen FOREIGN KEY (allergen_id) REFERENCES allergen (allergen_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='过敏原别名';

-- 6. 个人过敏档案明细表
DROP TABLE IF EXISTS profile_allergy;
CREATE TABLE profile_allergy (
    profile_allergy_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '个人过敏记录主键',
    profile_id         BIGINT UNSIGNED NOT NULL COMMENT '所属健康档案',
    allergen_id        BIGINT UNSIGNED NOT NULL COMMENT '过敏原',
    reaction_desc      VARCHAR(500) NULL COMMENT '曾出现的过敏反应描述',
    severity_code      VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN' COMMENT 'LOW/MEDIUM/HIGH/UNKNOWN',
    record_status      VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED' COMMENT 'CONFIRMED/SUSPECTED/RULED_OUT',
    source_type        VARCHAR(20) NOT NULL DEFAULT 'SELF_REPORTED' COMMENT 'SELF_REPORTED/CLINICAL_RECORD/OTHER',
    confirmed_date     DATE NULL COMMENT '确认日期',
    note               VARCHAR(500) NULL COMMENT '补充说明',
    created_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (profile_allergy_id),
    KEY idx_allergy_profile (profile_id),
    KEY idx_allergy_allergen (allergen_id),
    KEY idx_allergy_status (record_status),
    CONSTRAINT fk_allergy_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id),
    CONSTRAINT fk_allergy_allergen FOREIGN KEY (allergen_id) REFERENCES allergen (allergen_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='个人过敏档案明细';

-- 7. 知识来源表
DROP TABLE IF EXISTS knowledge_source;
CREATE TABLE knowledge_source (
    source_id      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '知识来源主键',
    source_name    VARCHAR(150) NOT NULL COMMENT '来源名称',
    source_type    VARCHAR(30)  NOT NULL COMMENT 'REGULATORY_LABEL/OFFICIAL_DATABASE/PUBLIC_DATABASE/MANUAL_REVIEW/OTHER',
    publisher      VARCHAR(150) NULL COMMENT '发布机构或提供方',
    source_url     VARCHAR(500) NULL COMMENT '来源网页或文件地址',
    document_title VARCHAR(200) NULL COMMENT '文件或说明书标题',
    document_no    VARCHAR(80)  NULL COMMENT '文件编号或批准文号',
    published_date DATE NULL COMMENT '资料发布日期',
    revision_date  DATE NULL COMMENT '资料修订日期',
    retrieved_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '获取或录入时间',
    license_note   VARCHAR(500) NULL COMMENT '授权或使用限制说明',
    created_by     BIGINT UNSIGNED NULL COMMENT '录入人账户',
    source_status  TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 可用 / 0 停用',
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (source_id),
    KEY idx_source_type (source_type),
    KEY idx_source_publisher (publisher),
    KEY idx_source_retrieved (retrieved_at),
    KEY idx_source_status (source_status),
    CONSTRAINT fk_source_created_by FOREIGN KEY (created_by) REFERENCES sys_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识来源';

-- 8. 药品信息表
DROP TABLE IF EXISTS drug;
CREATE TABLE drug (
    drug_id       BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '药品主键',
    generic_name  VARCHAR(150) NOT NULL COMMENT '药品通用名称',
    brand_name    VARCHAR(150) NULL COMMENT '商品名称',
    manufacturer  VARCHAR(150) NULL COMMENT '生产企业',
    approval_no   VARCHAR(80)  NULL COMMENT '批准文号或注册编号',
    dosage_form   VARCHAR(50)  NULL COMMENT '剂型',
    strength      VARCHAR(100) NULL COMMENT '规格或含量描述',
    region_code   VARCHAR(10)  NOT NULL DEFAULT 'CN' COMMENT '适用地区代码',
    label_version VARCHAR(50)  NULL COMMENT '当前关联说明书版本',
    drug_status   TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 有效 / 0 停用',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (drug_id),
    UNIQUE KEY uk_drug_approval (approval_no),
    KEY idx_drug_generic (generic_name),
    KEY idx_drug_brand (brand_name),
    KEY idx_drug_manufacturer (manufacturer),
    KEY idx_drug_region (region_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='药品信息';

-- 9. 药品别名表
DROP TABLE IF EXISTS drug_alias;
CREATE TABLE drug_alias (
    drug_alias_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '药品别名主键',
    drug_id       BIGINT UNSIGNED NOT NULL COMMENT '对应药品',
    alias_name    VARCHAR(150) NOT NULL COMMENT '药品别名',
    alias_type    VARCHAR(20)  NOT NULL DEFAULT 'OTHER' COMMENT 'GENERIC/BRAND/ABBREVIATION/OTHER',
    source_id     BIGINT UNSIGNED NULL COMMENT '别名来源',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (drug_alias_id),
    UNIQUE KEY uk_drug_alias (drug_id, alias_name),
    KEY idx_drug_alias_name (alias_name),
    CONSTRAINT fk_drug_alias_drug FOREIGN KEY (drug_id) REFERENCES drug (drug_id),
    CONSTRAINT fk_drug_alias_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='药品别名';

-- 10. 药品知识来源关联表
DROP TABLE IF EXISTS drug_source;
CREATE TABLE drug_source (
    drug_source_id  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '药品来源关联主键',
    drug_id         BIGINT UNSIGNED NOT NULL COMMENT '药品',
    source_id       BIGINT UNSIGNED NOT NULL COMMENT '知识来源',
    source_item_ref VARCHAR(200) NULL COMMENT '来源中的条目标识或页面定位',
    is_primary      TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '1 主要来源 / 0 否',
    verified_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/VERIFIED/REJECTED',
    verified_by     BIGINT UNSIGNED NULL COMMENT '核验人账户',
    verified_at     DATETIME NULL COMMENT '核验时间',
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (drug_source_id),
    KEY idx_drug_source_drug (drug_id),
    KEY idx_drug_source_source (source_id),
    KEY idx_drug_source_verified (verified_status),
    CONSTRAINT fk_drug_source_drug FOREIGN KEY (drug_id) REFERENCES drug (drug_id),
    CONSTRAINT fk_drug_source_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id),
    CONSTRAINT fk_drug_source_verified_by FOREIGN KEY (verified_by) REFERENCES sys_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='药品知识来源关联';

-- 11. 药品成分信息表
DROP TABLE IF EXISTS ingredient;
CREATE TABLE ingredient (
    ingredient_id   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '成分主键',
    standard_name   VARCHAR(150) NOT NULL COMMENT '成分标准名称',
    english_name    VARCHAR(150) NULL COMMENT '成分英文名称',
    ingredient_type VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE 有效成分 / EXCIPIENT 辅料',
    description     VARCHAR(500) NULL COMMENT '成分说明',
    record_status   TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (ingredient_id),
    UNIQUE KEY uk_ingredient_name (standard_name),
    KEY idx_ingredient_english (english_name),
    KEY idx_ingredient_type (ingredient_type),
    KEY idx_ingredient_status (record_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='药品成分信息';

-- 12. 成分别名表
DROP TABLE IF EXISTS ingredient_alias;
CREATE TABLE ingredient_alias (
    ingredient_alias_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '成分别名主键',
    ingredient_id       BIGINT UNSIGNED NOT NULL COMMENT '对应成分',
    alias_name          VARCHAR(150) NOT NULL COMMENT '成分别名',
    language_code       VARCHAR(10)  NOT NULL DEFAULT 'zh-CN' COMMENT '语言代码',
    created_at          DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (ingredient_alias_id),
    UNIQUE KEY uk_ingredient_alias (ingredient_id, alias_name),
    KEY idx_ingredient_alias_name (alias_name),
    CONSTRAINT fk_ingredient_alias_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='成分别名';

-- 13. 药品成分关联表
DROP TABLE IF EXISTS drug_ingredient;
CREATE TABLE drug_ingredient (
    drug_ingredient_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '关联记录主键',
    drug_id            BIGINT UNSIGNED NOT NULL COMMENT '药品',
    ingredient_id      BIGINT UNSIGNED NOT NULL COMMENT '成分',
    ingredient_role    VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/EXCIPIENT',
    content_desc       VARCHAR(100) NULL COMMENT '含量或配比描述',
    sort_no            SMALLINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '成分显示顺序',
    created_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (drug_ingredient_id),
    UNIQUE KEY uk_drug_ingredient (drug_id, ingredient_id),
    KEY idx_drug_ingredient_ing (ingredient_id),
    CONSTRAINT fk_drug_ingredient_drug FOREIGN KEY (drug_id) REFERENCES drug (drug_id),
    CONSTRAINT fk_drug_ingredient_ing FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='药品成分关联';

-- 14. 成分过敏原关联规则表
DROP TABLE IF EXISTS ingredient_allergen;
CREATE TABLE ingredient_allergen (
    relation_id  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '关联规则主键',
    ingredient_id BIGINT UNSIGNED NOT NULL COMMENT '成分',
    allergen_id   BIGINT UNSIGNED NOT NULL COMMENT '过敏原',
    match_type    VARCHAR(20) NOT NULL DEFAULT 'DIRECT' COMMENT 'DIRECT/CROSS_REACTIVITY/RELATED/UNCERTAIN',
    risk_level    VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN' COMMENT '规则提示级别 HIGH/MEDIUM/LOW/UNKNOWN',
    match_basis   VARCHAR(500) NOT NULL COMMENT '匹配依据或说明',
    source_id     BIGINT UNSIGNED NULL COMMENT '规则依据来源',
    review_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    reviewed_by   BIGINT UNSIGNED NULL COMMENT '审核人账户',
    reviewed_at   DATETIME NULL COMMENT '审核时间',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (relation_id),
    UNIQUE KEY uk_relation (ingredient_id, allergen_id, match_type),
    KEY idx_relation_review (review_status),
    KEY idx_relation_risk (risk_level),
    CONSTRAINT fk_relation_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id),
    CONSTRAINT fk_relation_allergen FOREIGN KEY (allergen_id) REFERENCES allergen (allergen_id),
    CONSTRAINT fk_relation_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id),
    CONSTRAINT fk_relation_reviewer FOREIGN KEY (reviewed_by) REFERENCES sys_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='成分过敏原关联规则';

-- 15. 药物过敏筛查记录表
DROP TABLE IF EXISTS screening_record;
CREATE TABLE screening_record (
    screening_id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '筛查记录主键',
    profile_id              BIGINT UNSIGNED NOT NULL COMMENT '使用的健康档案',
    operator_user_id        BIGINT UNSIGNED NOT NULL COMMENT '执行筛查的账户',
    drug_id                 BIGINT UNSIGNED NULL COMMENT '匹配到的药品；未匹配为空',
    input_drug_name         VARCHAR(150) NOT NULL COMMENT '用户原始输入的药品名称',
    drug_name_snapshot      VARCHAR(150) NULL COMMENT '确认药品标准名称快照',
    manufacturer_snapshot   VARCHAR(150) NULL COMMENT '生产企业快照',
    strength_snapshot       VARCHAR(100) NULL COMMENT '规格快照',
    label_version_snapshot  VARCHAR(50)  NULL COMMENT '说明书版本快照',
    match_status            VARCHAR(20) NOT NULL COMMENT 'MATCHED/NO_KNOWN_MATCH/AMBIGUOUS/NOT_FOUND/INCOMPLETE',
    risk_level              VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN' COMMENT 'HIGH/MEDIUM/LOW/UNKNOWN，LOW 不表示确认安全',
    matched_count           SMALLINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '命中条目数量',
    result_summary          VARCHAR(1000) NULL COMMENT '结果摘要',
    created_at              DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '筛查时间',
    PRIMARY KEY (screening_id),
    KEY idx_screening_profile_time (profile_id, created_at),
    KEY idx_screening_operator (operator_user_id),
    KEY idx_screening_match (match_status),
    CONSTRAINT fk_screening_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id),
    CONSTRAINT fk_screening_operator FOREIGN KEY (operator_user_id) REFERENCES sys_user (user_id),
    CONSTRAINT fk_screening_drug FOREIGN KEY (drug_id) REFERENCES drug (drug_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='药物过敏筛查记录';

-- 16. 筛查成分匹配明细表
DROP TABLE IF EXISTS screening_detail;
CREATE TABLE screening_detail (
    detail_id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '筛查明细主键',
    screening_id            BIGINT UNSIGNED NOT NULL COMMENT '所属筛查记录',
    ingredient_id           BIGINT UNSIGNED NULL COMMENT '参与比对的成分',
    drug_ingredient_id      BIGINT UNSIGNED NULL COMMENT '药品-成分关联',
    profile_allergy_id      BIGINT UNSIGNED NULL COMMENT '被比对的个人过敏记录',
    allergen_id             BIGINT UNSIGNED NULL COMMENT '对应过敏原',
    relation_id             BIGINT UNSIGNED NULL COMMENT '使用的规则编号',
    ingredient_name_snapshot VARCHAR(150) NULL COMMENT '成分名称快照',
    ingredient_role_snapshot VARCHAR(20) NULL COMMENT '成分角色快照 ACTIVE/EXCIPIENT',
    allergen_name_snapshot  VARCHAR(100) NULL COMMENT '过敏原名称快照',
    allergy_record_snapshot VARCHAR(500) NULL COMMENT '个人过敏记录摘要快照',
    match_basis_snapshot    VARCHAR(500) NULL COMMENT '规则依据快照',
    source_title_snapshot   VARCHAR(200) NULL COMMENT '来源标题快照',
    match_status            VARCHAR(20) NOT NULL COMMENT 'HIT/NO_HIT/UNCERTAIN/DATA_MISSING',
    match_type              VARCHAR(20) NULL COMMENT '命中关系类型',
    reason                  VARCHAR(500) NULL COMMENT '匹配原因或未匹配说明',
    source_id               BIGINT UNSIGNED NULL COMMENT '本条依据来源',
    created_at              DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (detail_id),
    KEY idx_detail_screening (screening_id),
    KEY idx_detail_status (match_status),
    CONSTRAINT fk_detail_screening FOREIGN KEY (screening_id) REFERENCES screening_record (screening_id),
    CONSTRAINT fk_detail_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id),
    CONSTRAINT fk_detail_drug_ingredient FOREIGN KEY (drug_ingredient_id) REFERENCES drug_ingredient (drug_ingredient_id),
    CONSTRAINT fk_detail_profile_allergy FOREIGN KEY (profile_allergy_id) REFERENCES profile_allergy (profile_allergy_id),
    CONSTRAINT fk_detail_allergen FOREIGN KEY (allergen_id) REFERENCES allergen (allergen_id),
    CONSTRAINT fk_detail_relation FOREIGN KEY (relation_id) REFERENCES ingredient_allergen (relation_id),
    CONSTRAINT fk_detail_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='筛查成分匹配明细';

-- 17. AI 辅助建议记录表
DROP TABLE IF EXISTS ai_advice_record;
CREATE TABLE ai_advice_record (
    advice_id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT 'AI 建议记录主键',
    screening_id      BIGINT UNSIGNED NOT NULL COMMENT '关联筛查记录',
    provider          VARCHAR(50)  NOT NULL COMMENT '模型服务提供方',
    model_name        VARCHAR(100) NOT NULL COMMENT '模型名称或版本',
    prompt_version    VARCHAR(50)  NOT NULL COMMENT '提示词模板版本',
    input_summary     VARCHAR(1000) NULL COMMENT '发送模型的最小必要信息摘要',
    response_text     TEXT NULL COMMENT '模型返回的辅助说明文本',
    request_status    VARCHAR(20) NOT NULL COMMENT 'SUCCESS/FAILED',
    error_message     VARCHAR(500) NULL COMMENT '失败原因',
    prompt_tokens     INT UNSIGNED NULL COMMENT '输入 token 数',
    completion_tokens INT UNSIGNED NULL COMMENT '输出 token 数',
    latency_ms        INT UNSIGNED NULL COMMENT '响应耗时（毫秒）',
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (advice_id),
    KEY idx_advice_screening (screening_id),
    KEY idx_advice_status (request_status),
    KEY idx_advice_time (created_at),
    CONSTRAINT fk_advice_screening FOREIGN KEY (screening_id) REFERENCES screening_record (screening_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI 辅助建议记录';

-- 18. 个人用药记录表
DROP TABLE IF EXISTS medication_record;
CREATE TABLE medication_record (
    medication_id    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用药记录主键',
    profile_id       BIGINT UNSIGNED NOT NULL COMMENT '所属健康档案',
    drug_id          BIGINT UNSIGNED NULL COMMENT '对应药品；无法匹配为空',
    drug_name_snapshot VARCHAR(150) NOT NULL COMMENT '药品名称快照',
    dose_desc        VARCHAR(100) NULL COMMENT '剂量描述',
    frequency_desc   VARCHAR(100) NULL COMMENT '用药频次描述',
    start_date       DATE NULL COMMENT '开始用药日期',
    end_date         DATE NULL COMMENT '结束用药日期',
    medication_status VARCHAR(20) NOT NULL DEFAULT 'CURRENT' COMMENT 'CURRENT/COMPLETED/STOPPED',
    note             VARCHAR(500) NULL COMMENT '备注',
    created_by       BIGINT UNSIGNED NOT NULL COMMENT '记录创建人',
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (medication_id),
    KEY idx_medication_profile (profile_id),
    KEY idx_medication_drug (drug_id),
    KEY idx_medication_status (medication_status),
    CONSTRAINT fk_medication_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id),
    CONSTRAINT fk_medication_drug FOREIGN KEY (drug_id) REFERENCES drug (drug_id),
    CONSTRAINT fk_medication_creator FOREIGN KEY (created_by) REFERENCES sys_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='个人用药记录';

-- 19. 过敏反应与身体反应日志表
DROP TABLE IF EXISTS adverse_reaction;
CREATE TABLE adverse_reaction (
    reaction_id      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '反应日志主键',
    profile_id       BIGINT UNSIGNED NOT NULL COMMENT '所属健康档案',
    medication_id    BIGINT UNSIGNED NULL COMMENT '关联用药记录',
    drug_name_snapshot VARCHAR(150) NULL COMMENT '药品名称快照',
    occurred_at      DATETIME NULL COMMENT '反应发生时间',
    symptom_desc     VARCHAR(1000) NOT NULL COMMENT '症状描述',
    severity_code    VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN' COMMENT 'LOW/MEDIUM/HIGH/UNKNOWN',
    outcome_desc     VARCHAR(500) NULL COMMENT '后续情况或处理结果',
    report_source    VARCHAR(20) NOT NULL DEFAULT 'USER' COMMENT 'USER/FAMILY/OTHER',
    note             VARCHAR(500) NULL COMMENT '补充备注',
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (reaction_id),
    KEY idx_reaction_profile_time (profile_id, occurred_at),
    KEY idx_reaction_medication (medication_id),
    CONSTRAINT fk_reaction_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id),
    CONSTRAINT fk_reaction_medication FOREIGN KEY (medication_id) REFERENCES medication_record (medication_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='过敏反应与身体反应日志';

-- 20. 知识库变更审计日志表
DROP TABLE IF EXISTS knowledge_audit_log;
CREATE TABLE knowledge_audit_log (
    audit_id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '审计日志主键',
    operator_user_id BIGINT UNSIGNED NOT NULL COMMENT '操作管理员账户',
    entity_type      VARCHAR(40) NOT NULL COMMENT 'DRUG/INGREDIENT/ALLERGEN/RULE 等',
    entity_id        BIGINT UNSIGNED NOT NULL COMMENT '业务对象主键（多表共用，不设单一外键）',
    operation_type   VARCHAR(20) NOT NULL COMMENT 'INSERT/UPDATE/DELETE/REVIEW',
    before_data      JSON NULL COMMENT '变更前快照',
    after_data       JSON NULL COMMENT '变更后快照',
    change_reason    VARCHAR(500) NULL COMMENT '变更原因或审核意见',
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (audit_id),
    KEY idx_audit_entity (entity_type, entity_id),
    KEY idx_audit_operator (operator_user_id),
    KEY idx_audit_time (created_at),
    CONSTRAINT fk_audit_operator FOREIGN KEY (operator_user_id) REFERENCES sys_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='知识库变更审计日志';

SET FOREIGN_KEY_CHECKS = 1;
