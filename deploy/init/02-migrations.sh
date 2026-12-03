#!/bin/bash
# 首次初始化：按版本号顺序执行迁移（仅空库首次启动时由 entrypoint 调用）
set -e
for f in /migrations/V*.sql; do
  echo "[init] applying migration: $f"
  mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" allergy_llm < "$f"
done
