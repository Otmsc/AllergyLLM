#!/bin/bash
# 用药安全平台服务健康检查：容器状态 / 后端健康 / 前端 / 宿主入口 / 磁盘 / 内存
set -uo pipefail
cd /opt/yaoanjian

echo "== containers =="
docker compose -f docker-compose.prod.yml ps

echo "== backend actuator =="
docker compose -f docker-compose.prod.yml exec -T nginx \
    wget -qO- http://backend:8080/actuator/health || echo "backend health FAILED"
echo

echo "== frontend (internal 8090) =="
curl -s -o /dev/null -w "http://127.0.0.1:8090/ -> %{http_code}\n" http://127.0.0.1:8090/

echo "== host entry =="
# DEC-076：HTTP 入口应 301 强跳 HTTPS；HTTPS（自签名演示证书）应 200
curl -s -o /dev/null -w "http://127.0.0.1/yaoanjian/ -> %{http_code} (expect 301)\n" http://127.0.0.1/yaoanjian/
curl -sk -o /dev/null -w "https://127.0.0.1/yaoanjian/ -> %{http_code} (expect 200)\n" https://127.0.0.1/yaoanjian/

echo "== disk =="
df -h / /opt | tail -n +1

echo "== memory =="
free -m

echo "== recent backend errors (last 200 lines, ERROR only) =="
docker compose -f docker-compose.prod.yml logs --tail 200 backend 2>/dev/null | grep -i "ERROR" | tail -n 10 || true
