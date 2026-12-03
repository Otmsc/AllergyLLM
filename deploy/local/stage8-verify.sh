#!/bin/bash
# 阶段八服务器侧验证：日志密钥扫描 / 备份 / 恢复演练 / cron / 共存服务回归
set -uo pipefail
cd /opt/yaoanjian

echo "== 12 log secret scan =="
N1=$(docker compose -f docker-compose.prod.yml logs backend 2>/dev/null | grep -cE 'sk-[a-f0-9]{20}|JWT_SECRET=|DB_ROOT_PASSWORD=|eyJhbGciOi')
echo "backend stdout secret hits: $N1"
N2=$(docker compose -f docker-compose.prod.yml exec -T backend sh -c 'cat /app/logs/*.log 2>/dev/null | grep -cE "sk-[a-f0-9]{20}|eyJhbGciOi"' </dev/null)
echo "backend file log secret hits: $N2"
N3=$(docker compose -f docker-compose.prod.yml logs nginx 2>/dev/null | grep -cE 'sk-[a-f0-9]{20}|eyJhbGciOi')
echo "nginx log secret hits: $N3"

echo "== 13 backup =="
./scripts/backup.sh </dev/null
ls -lh backups/ | tail -3

echo "== 13 restore drill =="
LATEST=$(ls -1t backups/allergy_llm_*.sql.gz | head -1)
./scripts/restore.sh "$LATEST"

echo "== cron install =="
( crontab -l 2>/dev/null | grep -v 'yaoanjian/scripts/backup.sh' ; echo "30 3 * * * /opt/yaoanjian/scripts/backup.sh" ) | crontab -
crontab -l | grep yaoanjian

echo "== co-hosted regression =="
curl -s -o /dev/null -w 'MiShop80=%{http_code} ' http://127.0.0.1/
curl -s -o /dev/null -w 'TCM8080=%{http_code} ' http://127.0.0.1:8080/
curl -sk -o /dev/null -w 'TCM443=%{http_code}\n' https://127.0.0.1/

echo "== rollback mechanism check =="
docker images --format '{{.Repository}}:{{.Tag}}' | grep yaoanjian
./scripts/deploy.sh rollback 0.8.0 </dev/null
# end
