#!/bin/bash
# 用药安全平台生产初始化：注册管理员/演示账号、管理员提权、演示过敏档案、RAG 向量重建
# 用法：ADMIN_PW=... DEMO_PW=... ./scripts/init-accounts.sh
# 口令只经环境变量传入，不写入任何文件；重复执行前请确认账号不存在
set -euo pipefail
cd /opt/yaoanjian
: "${ADMIN_PW:?set ADMIN_PW}"; : "${DEMO_PW:?set DEMO_PW}"
BASE=http://127.0.0.1:8090
command -v jq >/dev/null || dnf -y install jq >/dev/null

api() { curl -s -X POST "$BASE$1" -H 'Content-Type: application/json' -d "$2"; }
auth_api() { curl -s -X POST "$BASE$1" -H 'Content-Type: application/json' -H "Authorization: Bearer $3" -d "$2"; }

echo "== register admin =="
api /api/auth/register "$(jq -nc --arg p "$ADMIN_PW" '{username:"admin",password:$p,email:"admin@yaoanjian.local"}')" | jq -c '{code,message}'
echo "== register demo =="
api /api/auth/register "$(jq -nc --arg p "$DEMO_PW" '{username:"demo",password:$p,email:"demo@yaoanjian.local"}')" | jq -c '{code,message}'

echo "== promote admin =="
docker compose -f docker-compose.prod.yml exec -T mysql \
  sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" allergy_llm' <<'SQL'
UPDATE sys_user SET role_code='ADMIN' WHERE username='admin';
SELECT user_id,username,role_code FROM sys_user;
SQL

echo "== demo login =="
DEMO_TOKEN=$(api /api/auth/login "$(jq -nc --arg p "$DEMO_PW" '{username:"demo",password:$p}')" | jq -r '.data.token')
[ -n "$DEMO_TOKEN" ] && [ "$DEMO_TOKEN" != null ] || { echo "demo login failed"; exit 1; }

echo "== demo profile =="
PROFILE_ID=$(auth_api /api/profiles '{"profileName":"演示本人","relationToOwner":"SELF","isDefault":1}' "$DEMO_TOKEN" | jq -r '.data.profileId')
echo "profileId=$PROFILE_ID"

echo "== demo penicillin allergy (allergen 1) =="
auth_api "/api/profiles/$PROFILE_ID/allergies" \
  '{"allergenId":1,"reactionDesc":"既往注射青霉素后出现皮疹与瘙痒","severityCode":"HIGH","recordStatus":"CONFIRMED","sourceType":"SELF_REPORTED","confirmedDate":"2024-05-10"}' \
  "$DEMO_TOKEN" | jq -c '{code,message}'

echo "== admin login + rag reindex =="
ADMIN_TOKEN=$(api /api/auth/login "$(jq -nc --arg p "$ADMIN_PW" '{username:"admin",password:$p}')" | jq -r '.data.token')
auth_api /api/admin/rag/reindex '{}' "$ADMIN_TOKEN" | jq -c '{code,message,data}'
echo "== init done =="
