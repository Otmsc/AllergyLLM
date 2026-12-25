-- DEC-103/104/105：规则证据字段、筛查证据快照、规则 AI 预审记录
ALTER TABLE ingredient_allergen
  ADD COLUMN evidence_level VARCHAR(10) NULL COMMENT '证据等级 A/B/C/D',
  ADD COLUMN evidence_quote VARCHAR(1000) NULL COMMENT '来源原文摘录',
  ADD COLUMN evidence_locator VARCHAR(300) NULL COMMENT '原文定位（章节/页码/URL）';

ALTER TABLE screening_detail
  ADD COLUMN evidence_level_snapshot VARCHAR(10) NULL,
  ADD COLUMN evidence_quote_snapshot VARCHAR(1000) NULL,
  ADD COLUMN evidence_locator_snapshot VARCHAR(300) NULL;

CREATE TABLE IF NOT EXISTS rule_ai_pre_review (
  pre_review_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  relation_id BIGINT UNSIGNED NOT NULL,
  rule_hash VARCHAR(64) NOT NULL,
  ai_status VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
  decision VARCHAR(20) NULL,
  confidence DECIMAL(4,2) NULL,
  findings_json TEXT NULL,
  suggested_match_type VARCHAR(20) NULL,
  suggested_risk_level VARCHAR(20) NULL,
  summary VARCHAR(500) NULL,
  model VARCHAR(100) NULL,
  prompt_version VARCHAR(40) NULL,
  error_message VARCHAR(500) NULL,
  forced_by BIGINT UNSIGNED NULL,
  forced_reason VARCHAR(500) NULL,
  reviewed_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (pre_review_id),
  UNIQUE KEY uk_rule_ai_relation (relation_id),
  KEY idx_rule_ai_status (ai_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
