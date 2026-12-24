#!/bin/bash
# 用药安全平台服务器端部署 / 升级 / 回滚入口（在 /opt/yaoanjian 执行）
# 用法：
#   ./scripts/deploy.sh up          # 构建并启动（首次或升级后）
#   ./scripts/deploy.sh rollback <version>  # 切回指定镜像 tag（需该 tag 镜像仍在本机）
set -euo pipefail
cd /opt/yaoanjian

CMD="${1:-up}"
case "$CMD" in
  up)
    # 升级前自动备份（首库未就绪时跳过）
    if docker compose -f docker-compose.prod.yml ps mysql 2>/dev/null | grep -q "running\|healthy"; then
        ./scripts/backup.sh || echo "[deploy] WARNING: pre-deploy backup failed"
    fi
    docker compose -f docker-compose.prod.yml build
    docker compose -f docker-compose.prod.yml up -d
    docker compose -f docker-compose.prod.yml ps
    ;;
  rollback)
    VERSION="${2:?usage: deploy.sh rollback <version>}"
    docker image inspect "yaoanjian-backend:$VERSION" >/dev/null
    docker image inspect "yaoanjian-frontend:$VERSION" >/dev/null
    sed -i "s/^APP_VERSION=.*/APP_VERSION=$VERSION/" .env
    docker compose -f docker-compose.prod.yml up -d --no-build
    docker compose -f docker-compose.prod.yml ps
    echo "[deploy] rolled back to $VERSION (DB schema NOT rolled back automatically)"
    ;;
  *)
    echo "usage: $0 {up|rollback <version>}" >&2
    exit 1
    ;;
esac
