-- =====================================================================
-- 药安鉴 · 知识图谱扩展迁移 V002
-- 目标：在现有 20 表基础上新增类别、反应、说明书、成分证据与导入审计表
-- 原则：只新增表，不修改/删除现有业务数据；脚本可重复执行
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V002__knowledge_graph.sql
-- =====================================================================

CREATE TABLE IF NOT EXISTS knowledge_schema_version (
    version     VARCHAR(50) NOT NULL COMMENT '迁移版本',
    description VARCHAR(255) NULL COMMENT '说明',
    applied_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '知识库迁移版本';

-- 1. 药物/成分类别
CREATE TABLE IF NOT EXISTS drug_category (
    category_id   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '类别主键',
    category_code VARCHAR(50)  NOT NULL COMMENT '类别编码，如 PENICILLIN',
    category_name VARCHAR(100) NOT NULL COMMENT '类别名称',
    category_type VARCHAR(30)  NOT NULL DEFAULT 'PHARMACOLOGIC' COMMENT 'PHARMACOLOGIC/CHEMICAL/THERAPEUTIC/OTHER',
    description   VARCHAR(500) NULL COMMENT '类别说明',
    record_status TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (category_id),
    UNIQUE KEY uk_category_code (category_code),
    KEY idx_category_type (category_type),
    KEY idx_category_status (record_status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '药物/成分类别';

-- 2. 成分-类别关联（Ingredient → Category）
CREATE TABLE IF NOT EXISTS ingredient_category (
    ingredient_category_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '关联主键',
    ingredient_id          BIGINT UNSIGNED NOT NULL COMMENT '成分',
    category_id            BIGINT UNSIGNED NOT NULL COMMENT '类别',
    is_primary             TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '1 主要类别 / 0 辅助类别',
    source_id              BIGINT UNSIGNED NULL COMMENT '分类依据来源',
    review_status          VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    created_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (ingredient_category_id),
    UNIQUE KEY uk_ingredient_category (ingredient_id, category_id),
    KEY idx_ic_category (category_id),
    KEY idx_ic_review (review_status),
    CONSTRAINT fk_ic_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id),
    CONSTRAINT fk_ic_category FOREIGN KEY (category_id) REFERENCES drug_category (category_id),
    CONSTRAINT fk_ic_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '成分类别关联';

-- 3. 过敏反应知识（与用户 adverse_reaction 日志区分）
CREATE TABLE IF NOT EXISTS knowledge_reaction (
    reaction_id   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '反应主键',
    reaction_code VARCHAR(50)  NOT NULL COMMENT '反应编码，如 RASH/ANAPHYLAXIS',
    reaction_name VARCHAR(100) NOT NULL COMMENT '反应名称',
    reaction_type VARCHAR(30)  NOT NULL DEFAULT 'OTHER' COMMENT 'CUTANEOUS/RESPIRATORY/SYSTEMIC/GASTROINTESTINAL/OTHER',
    severity_code VARCHAR(20)  NOT NULL DEFAULT 'UNKNOWN' COMMENT 'LOW/MEDIUM/HIGH/UNKNOWN',
    description   VARCHAR(500) NULL COMMENT '反应说明',
    record_status TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (reaction_id),
    UNIQUE KEY uk_reaction_code (reaction_code),
    KEY idx_reaction_type (reaction_type),
    KEY idx_reaction_status (record_status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '过敏反应知识';

-- 4. 过敏原-反应关联（Allergen → Reaction）
CREATE TABLE IF NOT EXISTS allergen_reaction (
    allergen_reaction_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '关联主键',
    allergen_id          BIGINT UNSIGNED NOT NULL COMMENT '过敏原',
    reaction_id          BIGINT UNSIGNED NOT NULL COMMENT '反应',
    relation_type        VARCHAR(30) NOT NULL DEFAULT 'ASSOCIATED' COMMENT 'ASSOCIATED/TYPICAL/SEVERE',
    source_id            BIGINT UNSIGNED NULL COMMENT '依据来源',
    review_status        VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    created_at           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (allergen_reaction_id),
    UNIQUE KEY uk_allergen_reaction (allergen_id, reaction_id, relation_type),
    KEY idx_ar_allergen (allergen_id),
    KEY idx_ar_reaction (reaction_id),
    KEY idx_ar_review (review_status),
    CONSTRAINT fk_ar_allergen FOREIGN KEY (allergen_id) REFERENCES allergen (allergen_id),
    CONSTRAINT fk_ar_reaction FOREIGN KEY (reaction_id) REFERENCES knowledge_reaction (reaction_id),
    CONSTRAINT fk_ar_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '过敏原反应关联';

-- 5. 药品说明书结构化段落（Drug → DrugInstruction）
CREATE TABLE IF NOT EXISTS drug_instruction (
    instruction_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '说明书段落主键',
    drug_id        BIGINT UNSIGNED NOT NULL COMMENT '药品',
    section_code   VARCHAR(40)  NOT NULL COMMENT 'INDICATIONS/USAGE/CONTRAINDICATIONS/ADVERSE_REACTIONS/PRECAUTIONS/STORAGE',
    section_title  VARCHAR(100) NULL COMMENT '段落标题',
    content        TEXT NOT NULL COMMENT '段落正文',
    source_id      BIGINT UNSIGNED NULL COMMENT '说明书来源',
    label_version  VARCHAR(50) NOT NULL DEFAULT 'unspecified' COMMENT '说明书版本',
    review_status  VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    record_status  TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (instruction_id),
    UNIQUE KEY uk_drug_instruction (drug_id, section_code, label_version),
    KEY idx_di_drug (drug_id),
    KEY idx_di_review (review_status),
    KEY idx_di_status (record_status),
    CONSTRAINT fk_di_drug FOREIGN KEY (drug_id) REFERENCES drug (drug_id),
    CONSTRAINT fk_di_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '药品说明书结构化段落';

-- 6. 成分-证据来源（Ingredient → Evidence）
CREATE TABLE IF NOT EXISTS ingredient_source (
    ingredient_source_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '关联主键',
    ingredient_id        BIGINT UNSIGNED NOT NULL COMMENT '成分',
    source_id            BIGINT UNSIGNED NOT NULL COMMENT '知识来源/证据',
    source_item_ref      VARCHAR(200) NULL COMMENT '来源中的条目标识',
    is_primary           TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '1 主要来源 / 0 否',
    verified_status      VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/VERIFIED/REJECTED',
    verified_by          BIGINT UNSIGNED NULL COMMENT '核验人',
    verified_at          DATETIME NULL COMMENT '核验时间',
    created_at           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (ingredient_source_id),
    UNIQUE KEY uk_ingredient_source (ingredient_id, source_id),
    KEY idx_is_ingredient (ingredient_id),
    KEY idx_is_source (source_id),
    KEY idx_is_verified (verified_status),
    CONSTRAINT fk_is_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id),
    CONSTRAINT fk_is_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id),
    CONSTRAINT fk_is_verifier FOREIGN KEY (verified_by) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '成分证据来源关联';

-- 7. 知识导入批次
CREATE TABLE IF NOT EXISTS knowledge_import_batch (
    batch_id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '批次主键',
    import_type      VARCHAR(30)  NOT NULL COMMENT 'GRAPH/INSTRUCTION',
    file_name        VARCHAR(255) NOT NULL COMMENT '原始文件名',
    file_hash        CHAR(64)     NOT NULL COMMENT '文件 SHA-256',
    total_rows       INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '总行数',
    success_rows     INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '成功行数',
    skipped_rows     INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '跳过行数',
    failed_rows      INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '失败行数',
    status           VARCHAR(20)  NOT NULL COMMENT 'RUNNING/SUCCESS/PARTIAL/FAILED',
    operator_user_id BIGINT UNSIGNED NULL COMMENT '操作人',
    error_file_name  VARCHAR(255) NULL COMMENT '错误文件下载名',
    started_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at      DATETIME NULL,
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (batch_id),
    KEY idx_kib_type (import_type),
    KEY idx_kib_hash (file_hash),
    KEY idx_kib_status (status),
    KEY idx_kib_operator (operator_user_id),
    CONSTRAINT fk_kib_operator FOREIGN KEY (operator_user_id) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '知识导入批次';

-- 8. 知识导入错误
CREATE TABLE IF NOT EXISTS knowledge_import_error (
    error_id    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '错误主键',
    batch_id    BIGINT UNSIGNED NOT NULL COMMENT '批次',
    row_no      INT UNSIGNED NOT NULL COMMENT '文件行号（含表头）',
    column_name VARCHAR(100) NULL COMMENT '字段名',
    error_code  VARCHAR(50)  NOT NULL COMMENT '错误编码',
    error_message VARCHAR(500) NOT NULL COMMENT '错误说明',
    severity    VARCHAR(20)  NOT NULL DEFAULT 'ERROR' COMMENT 'ERROR/WARNING',
    raw_data    TEXT NULL COMMENT '原始行摘要（截断）',
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (error_id),
    KEY idx_kie_batch (batch_id),
    KEY idx_kie_severity (severity),
    CONSTRAINT fk_kie_batch FOREIGN KEY (batch_id) REFERENCES knowledge_import_batch (batch_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '知识导入错误';

INSERT INTO knowledge_schema_version (version, description)
VALUES ('V002', '知识图谱扩展：类别、反应、说明书、成分证据、导入审计')
ON DUPLICATE KEY UPDATE description = VALUES(description);
