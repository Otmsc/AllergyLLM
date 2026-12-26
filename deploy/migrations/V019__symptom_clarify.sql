-- DEC-106：AI 助手用药后症状追问（模型按需出选项题，至多 2 轮、每轮至多 3 题）
ALTER TABLE ai_conversation_message
  ADD COLUMN clarify_json TEXT NULL COMMENT '症状追问卡片（问题组 + 轮次，DEC-106）';

CREATE TABLE IF NOT EXISTS agent_pending_clarify (
  clarify_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  conversation_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  kind VARCHAR(30) NOT NULL DEFAULT 'SYMPTOM',
  round_no TINYINT NOT NULL DEFAULT 1 COMMENT '已发出的追问轮次（1..2）',
  payload_json TEXT NOT NULL COMMENT '原症状/药品/既往问答/问题组',
  expires_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (clarify_id),
  KEY idx_pending_clarify_conv (conversation_id, user_id),
  KEY idx_pending_clarify_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='症状追问待回答状态（DEC-106）';
