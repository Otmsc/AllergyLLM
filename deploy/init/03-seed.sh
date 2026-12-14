#!/bin/bash
# 首次初始化：导入正式知识数据（药品/成分/过敏原/规则/来源/RAG 文档与分段，不含用户数据）
set -e
if [ -f /seed/knowledge_data.sql.gz ]; then
  echo "[init] importing knowledge seed data"
  gunzip < /seed/knowledge_data.sql.gz | mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" allergy_llm
else
  echo "[init] WARNING: /seed/knowledge_data.sql.gz not found, skipping seed"
fi
