-- =====================================================================
-- 药安鉴 · 药物知识混合 RAG 文档库迁移 V003
-- 目标：新增可审核、可追溯、可分段的 RAG 文档与向量存储表
-- 原则：只新增表，不修改/删除现有业务数据；脚本可重复执行
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V003__rag_documents.sql
-- =====================================================================

CREATE TABLE IF NOT EXISTS rag_schema_version (
    version     VARCHAR(50) NOT NULL COMMENT '迁移版本',
    description VARCHAR(255) NULL COMMENT '说明',
    applied_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'RAG 迁移版本';

-- 1. RAG 文档主表：保存来源、版本、审核状态与原始文档标识
CREATE TABLE IF NOT EXISTS ai_rag_document (
    document_id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '文档主键',
    document_title         VARCHAR(200) NOT NULL COMMENT '文档名称',
    source_id              BIGINT UNSIGNED NOT NULL COMMENT '知识来源，关联 knowledge_source',
    doc_type               VARCHAR(30)  NOT NULL DEFAULT 'OTHER' COMMENT 'DRUG_LABEL/PHARMACOPOEIA/GUIDELINE/DATABASE_ENTRY/OTHER',
    applicable_drug_id     BIGINT UNSIGNED NULL COMMENT '主要适用药品，可空',
    applicable_drug_names  VARCHAR(500) NULL COMMENT '适用药品名称（多个以、分隔）',
    publish_date           DATE NULL COMMENT '发布或更新日期（可核实时填写）',
    revision_date          DATE NULL COMMENT '修订日期（可核实时填写）',
    version                VARCHAR(50) NOT NULL DEFAULT 'v1' COMMENT '文档版本',
    review_status          VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    review_comment         VARCHAR(500) NULL COMMENT '审核意见',
    reviewed_by            BIGINT UNSIGNED NULL COMMENT '审核人',
    reviewed_at            DATETIME NULL COMMENT '审核时间',
    original_file_name     VARCHAR(255) NULL COMMENT '原始文件名',
    file_hash              CHAR(64) NULL COMMENT '原始文件 SHA-256',
    stored_path            VARCHAR(500) NULL COMMENT '原始文件存储路径',
    file_size              BIGINT UNSIGNED NULL COMMENT '原始文件字节数',
    raw_text               LONGTEXT NULL COMMENT '原始解析文本',
    clean_text             LONGTEXT NULL COMMENT '清洗后文本',
    metadata_json          JSON NULL COMMENT '元数据快照',
    previous_document_id   BIGINT UNSIGNED NULL COMMENT '上一版本文档，可空',
    record_status          TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 有效 / 0 停用',
    created_by             BIGINT UNSIGNED NULL COMMENT '创建人，系统种子为 0',
    created_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (document_id),
    KEY idx_rag_doc_review (review_status, record_status),
    KEY idx_rag_doc_source (source_id),
    KEY idx_rag_doc_drug (applicable_drug_id),
    KEY idx_rag_doc_hash (file_hash),
    KEY idx_rag_doc_type (doc_type),
    CONSTRAINT fk_rag_doc_source FOREIGN KEY (source_id) REFERENCES knowledge_source (source_id),
    CONSTRAINT fk_rag_doc_drug FOREIGN KEY (applicable_drug_id) REFERENCES drug (drug_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'RAG 药物知识文档';

-- 2. RAG 文档分段：保存分段文本、向量与向量模型版本
CREATE TABLE IF NOT EXISTS ai_rag_chunk (
    chunk_id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分段主键',
    document_id       BIGINT UNSIGNED NOT NULL COMMENT '所属文档',
    chunk_no          INT UNSIGNED NOT NULL COMMENT '文档内分段序号，从 1 开始',
    content           TEXT NOT NULL COMMENT '分段正文',
    content_hash      CHAR(64) NOT NULL COMMENT '分段正文 SHA-256，用于去重',
    char_count        INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '字符数',
    token_count       INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '检索词数量',
    embedding_json    LONGTEXT NULL COMMENT '向量 JSON 数组',
    embedding_model   VARCHAR(100) NULL COMMENT '向量模型名称',
    embedding_version VARCHAR(50) NULL COMMENT '向量模型版本',
    embedding_dim     INT UNSIGNED NULL COMMENT '向量维度',
    metadata_json     JSON NULL COMMENT '分段元数据',
    record_status     TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 有效 / 0 停用',
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (chunk_id),
    UNIQUE KEY uk_rag_chunk_doc_no (document_id, chunk_no),
    KEY idx_rag_chunk_doc (document_id),
    KEY idx_rag_chunk_model (embedding_model, embedding_version),
    KEY idx_rag_chunk_hash (content_hash),
    CONSTRAINT fk_rag_chunk_doc FOREIGN KEY (document_id) REFERENCES ai_rag_document (document_id)
        ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'RAG 文档分段与向量';

INSERT INTO rag_schema_version (version, description)
VALUES ('V003', '药物知识混合 RAG 文档、分段与向量存储')
ON DUPLICATE KEY UPDATE description = VALUES(description);
