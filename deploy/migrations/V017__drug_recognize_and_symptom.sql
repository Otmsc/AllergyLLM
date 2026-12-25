-- DEC-104：拍照识药作业记录、过敏症状分析记录
CREATE TABLE IF NOT EXISTS drug_image_job (
  job_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  image_sha256 CHAR(64) NULL COMMENT '原图 SHA-256，不存原图',
  ocr_text TEXT NULL,
  candidates_json TEXT NULL,
  chosen_drug_id BIGINT UNSIGNED NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/DONE/FAILED/EXPIRED',
  provider VARCHAR(32) NULL COMMENT 'OCR/LLM_VISION/NONE',
  confidence DECIMAL(4,3) NULL,
  duration_ms INT NULL,
  error_message VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (job_id),
  KEY idx_drug_image_job_user (user_id, created_at),
  KEY idx_drug_image_job_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拍照识药作业（原图识别后即删，仅留文字与候选）';

CREATE TABLE IF NOT EXISTS symptom_analysis (
  analysis_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  profile_id BIGINT UNSIGNED NULL,
  symptom_text VARCHAR(1000) NOT NULL,
  triage_level VARCHAR(16) NOT NULL COMMENT 'EMERGENCY/URGENT/ROUTINE',
  result_json TEXT NOT NULL,
  llm_used TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (analysis_id),
  KEY idx_symptom_analysis_user (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='过敏症状分析记录（结构化结论 + 输入摘要）';
