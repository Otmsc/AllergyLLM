-- DEC-108：AI 助手消息保存模型思考过程（前端默认收起，用户可点击展开）
ALTER TABLE ai_conversation_message
  ADD COLUMN reasoning_content TEXT NULL COMMENT '模型思考过程（reasoning_content），供前端折叠展示' AFTER content;
