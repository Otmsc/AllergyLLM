-- =====================================================================
-- 用药计划 / 随访提醒 + 家庭照护协同 迁移 V014（DEC-082）
-- 背景：方案 1（用药计划与随访提醒）新增用药计划、打卡日志与照护操作日志；
--       方案 4（家庭照护协同增强）为共享授权增加有效期 expires_at。
-- 原则：只新增表与可空列，不修改历史数据；脚本可重复执行（幂等）。
-- 适用：MySQL 8.0 / utf8mb4
-- 执行：mysql --default-character-set=utf8mb4 -uroot -p allergy_llm < V014__medication_plans_and_family_care.sql
-- =====================================================================

CREATE TABLE IF NOT EXISTS medication_plan (
    plan_id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用药计划主键',
    profile_id         BIGINT UNSIGNED NOT NULL COMMENT '所属健康档案',
    drug_id            BIGINT UNSIGNED NULL COMMENT '关联药品；未匹配为空',
    drug_name_snapshot VARCHAR(150) NOT NULL COMMENT '药品名称快照',
    dose_desc          VARCHAR(100) NULL COMMENT '单次剂量描述（用户录入）',
    frequency_desc     VARCHAR(100) NULL COMMENT '频次描述（用户录入）',
    times_per_day      TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '每日次数（1-6）',
    schedule_times     VARCHAR(100) NOT NULL DEFAULT '08:00' COMMENT '每日时间点，逗号分隔 HH:mm',
    start_date         DATE NOT NULL COMMENT '计划开始日期',
    end_date           DATE NULL COMMENT '计划结束日期；空=长期',
    plan_status        VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/STOPPED/COMPLETED',
    note               VARCHAR(500) NULL COMMENT '备注',
    created_by         BIGINT UNSIGNED NOT NULL COMMENT '创建人',
    created_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (plan_id),
    KEY idx_plan_profile_status (profile_id, plan_status),
    KEY idx_plan_dates (start_date, end_date),
    CONSTRAINT fk_plan_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id),
    CONSTRAINT fk_plan_drug FOREIGN KEY (drug_id) REFERENCES drug (drug_id),
    CONSTRAINT fk_plan_creator FOREIGN KEY (created_by) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用药计划（用户自行录入，仅提醒不生成用药建议）';

CREATE TABLE IF NOT EXISTS medication_plan_log (
    log_id        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '打卡日志主键',
    plan_id       BIGINT UNSIGNED NOT NULL COMMENT '所属用药计划',
    profile_id    BIGINT UNSIGNED NOT NULL COMMENT '所属健康档案（冗余便于按日查询）',
    plan_date     DATE NOT NULL COMMENT '计划日期',
    slot_time     CHAR(5) NOT NULL COMMENT '计划时间点 HH:mm',
    log_status    VARCHAR(20) NOT NULL DEFAULT 'TAKEN' COMMENT 'TAKEN 已服用 / SKIPPED 已跳过',
    note          VARCHAR(300) NULL COMMENT '打卡备注',
    recorded_by   BIGINT UNSIGNED NOT NULL COMMENT '记录人（本人或授权照护者）',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (log_id),
    UNIQUE KEY uk_plan_log_slot (plan_id, plan_date, slot_time),
    KEY idx_plan_log_profile_date (profile_id, plan_date),
    CONSTRAINT fk_plan_log_plan FOREIGN KEY (plan_id) REFERENCES medication_plan (plan_id) ON DELETE CASCADE,
    CONSTRAINT fk_plan_log_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id),
    CONSTRAINT fk_plan_log_recorder FOREIGN KEY (recorded_by) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用药计划打卡日志';

CREATE TABLE IF NOT EXISTS family_action_log (
    log_id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '家庭照护操作日志主键',
    profile_id       BIGINT UNSIGNED NOT NULL COMMENT '所属健康档案',
    operator_user_id BIGINT UNSIGNED NOT NULL COMMENT '操作人账户',
    actor_role       VARCHAR(20) NOT NULL COMMENT '操作时角色 OWNER/EDIT/VIEW',
    action_type      VARCHAR(50) NOT NULL COMMENT 'ALLERGY_CREATE/ALLERGY_UPDATE/MEDICATION_CREATE/PLAN_LOG/SCREENING_CREATE/FAMILY_INVITE 等',
    target_type      VARCHAR(30) NOT NULL COMMENT 'ALLERGY/MEDICATION/REACTION/PLAN/PLAN_LOG/SCREENING/PROFILE/MEMBER/FAMILY',
    target_id        BIGINT UNSIGNED NULL COMMENT '目标记录主键',
    summary          VARCHAR(255) NOT NULL COMMENT '可读摘要（不含敏感健康详情以外的诊断判断）',
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (log_id),
    KEY idx_family_log_profile_time (profile_id, created_at),
    KEY idx_family_log_operator (operator_user_id),
    KEY idx_family_log_action (action_type),
    CONSTRAINT fk_family_log_profile FOREIGN KEY (profile_id) REFERENCES user_profile (profile_id),
    CONSTRAINT fk_family_log_operator FOREIGN KEY (operator_user_id) REFERENCES sys_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '家庭照护操作日志（谁在何时改了什么）';

-- 共享授权有效期：NULL = 长期有效；到期后 requireAccess 拒绝访问
SET @col_exists := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'profile_access' AND COLUMN_NAME = 'expires_at');
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE profile_access ADD COLUMN expires_at DATETIME NULL COMMENT ''共享授权有效期；NULL=长期有效'' AFTER access_status',
    'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 版本登记（幂等）
INSERT INTO knowledge_schema_version (version, description)
VALUES ('V014', '用药计划/打卡日志/家庭照护操作日志 + profile_access.expires_at（DEC-082）')
ON DUPLICATE KEY UPDATE description = VALUES(description);
