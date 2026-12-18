-- =====================================================================
-- 药安鉴 · 服务端同意记录与不透明家属邀请码迁移 V011（DEC-076 批次 1/2）
-- 背景：外部评审 P0-1（邀请 JWT 与登录同钥可当 Bearer 登录）、P0-4（同意仅存
--       localStorage、无服务端记录/撤回）。本迁移新增两张表支撑修复。
-- 原则：只新增表，不修改现有数据；脚本可重复执行（幂等）；
--       邀请码改为不透明随机 token，库内仅存 SHA-256 哈希，一次性、可撤销。
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql -uroot -p allergy_llm < V011__consent_and_opaque_invitation.sql
-- =====================================================================

-- 1. 服务端敏感个人信息处理同意记录（版本化、可撤回）
CREATE TABLE IF NOT EXISTS user_consent (
    consent_id       BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '同意记录主键',
    user_id          BIGINT UNSIGNED NOT NULL COMMENT '同意用户',
    consent_version  VARCHAR(20)  NOT NULL COMMENT '同意书版本（如 v2.0）',
    purpose_code     VARCHAR(40)  NOT NULL DEFAULT 'SENSITIVE_HEALTH' COMMENT '处理目的：SENSITIVE_HEALTH=过敏史等敏感健康信息',
    agreed_at        DATETIME     NOT NULL COMMENT '同意时间',
    withdrawn_at     DATETIME     NULL COMMENT '撤回时间（NULL=当前有效）',
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (consent_id),
    KEY idx_consent_user (user_id, purpose_code, withdrawn_at),
    CONSTRAINT fk_consent_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '敏感个人信息处理同意记录（DEC-076）';

-- 2. 家属邀请：不透明随机 token 哈希存储，一次性接受、可撤销、可过期
CREATE TABLE IF NOT EXISTS family_invitation (
    invitation_id        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '邀请主键',
    owner_user_id        BIGINT UNSIGNED NOT NULL COMMENT '发出邀请的档案所有者',
    profile_id           BIGINT UNSIGNED NOT NULL COMMENT '被共享档案',
    permission_code      VARCHAR(10)  NOT NULL COMMENT 'VIEW / EDIT',
    token_hash           CHAR(64)     NOT NULL COMMENT '邀请码 SHA-256  hex（不存明文）',
    expires_at           DATETIME     NOT NULL COMMENT '过期时间',
    accepted_at          DATETIME     NULL COMMENT '接受时间（非 NULL=已使用，一次性）',
    accepted_by_user_id  BIGINT UNSIGNED NULL COMMENT '接受者',
    revoked_at           DATETIME     NULL COMMENT '撤销时间（非 NULL=失效）',
    created_at           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (invitation_id),
    UNIQUE KEY uk_invitation_token (token_hash),
    KEY idx_invitation_profile (profile_id, accepted_at, revoked_at),
    CONSTRAINT fk_invitation_owner FOREIGN KEY (owner_user_id) REFERENCES sys_user (user_id),
    CONSTRAINT fk_invitation_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '家属邀请（不透明一次性可撤销 token，DEC-076）';

-- 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V011', '服务端同意记录 user_consent + 不透明家属邀请 family_invitation（DEC-076）')
ON DUPLICATE KEY UPDATE description = VALUES(description);