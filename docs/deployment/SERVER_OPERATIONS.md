# 药安鉴服务器运维手册（SERVER_OPERATIONS）

服务器：`ssh xiaomi-server`（root@101.37.241.65）。应用目录：`/opt/yaoanjian`。
所有 compose 命令均在 `/opt/yaoanjian` 下执行，统一带 `-f docker-compose.prod.yml`。
**共存提醒**：本机还运行 MiShop（18080）、TCM（18081）、宿主 nginx 与宿主 MySQL，任何操作不得影响它们；宿主 nginx 只允许 reload，禁止 restart 之外的破坏性变更，改配置前必须备份并 `nginx -t`。

## 1. 常用命令速查

```bash
cd /opt/yaoanjian
docker compose -f docker-compose.prod.yml ps          # 容器状态
docker compose -f docker-compose.prod.yml logs -f --tail 100 backend   # 跟踪后端日志
docker compose -f docker-compose.prod.yml logs --tail 200 mysql        # 数据库日志
docker compose -f docker-compose.prod.yml restart backend              # 重启单个服务
docker compose -f docker-compose.prod.yml stop        # 停止本项目全部容器（不影响共存服务）
docker compose -f docker-compose.prod.yml up -d       # 启动
./scripts/healthcheck.sh                              # 一键健康检查
```

## 2. 日志位置

| 日志 | 位置 |
| --- | --- |
| 容器 stdout（轮转 10m×3） | `docker compose logs <svc>` |
| 后端文件日志 | volume `yaoanjian_app_logs`（容器内 `/app/logs`），`docker compose exec backend ls /app/logs` |
| 容器 nginx 访问/错误 | volume `yaoanjian_nginx_logs` |
| 宿主入口访问 | `/var/log/nginx/`（与共存服务共用，按 `/yaoanjian/` 路径过滤） |
| 备份日志 | `/opt/yaoanjian/backups/backup.log` |

后端日志不含 API Key/JWT/密码；排查时禁止把 `.env` 内容粘贴到公共渠道。

## 3. 数据库备份与恢复

- 自动备份：root crontab `30 3 * * * /opt/yaoanjian/scripts/backup.sh`。
- 手动备份：`./scripts/backup.sh`；产物 `/opt/yaoanjian/backups/allergy_llm_<时间戳>.sql.gz`。
- 保留策略：最近 7 份每日 + 最近 4 份周日（weekly_ 前缀）。
- **恢复演练**（安全，随时可做）：`./scripts/restore.sh backups/<file>.sql.gz`
  恢复到独立库 `allergy_llm_restore_test`，打印关键表行数对比后自动删库；不触碰生产库。
- **生产恢复**（危险）：`./scripts/restore.sh backups/<file>.sql.gz --production --yes-i-know`
  自动先备份当前库再覆盖恢复；完成后跑 `./scripts/healthcheck.sh` 并抽查登录/查询。
- 演练频率建议：每月一次，并在每次版本升级后做一次；演练结果记入 DEVELOPMENT_LOG。

## 4. 版本更新与回滚

```bash
# 更新（本地先构建并 upload.ps1 -Version <new>，服务器 .env 改 APP_VERSION=<new>）
./scripts/deploy.sh up          # 自动先备份数据库，再 build + up -d

# 回滚（镜像 tag 必须仍在本机：docker images | grep yaoanjian）
./scripts/deploy.sh rollback 0.8.0
```

数据库结构不随镜像回滚；如遇不兼容迁移，走生产恢复流程。

## 5. 资源检查

```bash
df -h /                 # 磁盘（警戒：可用 < 5GB 时清理旧镜像/备份）
free -m                 # 内存与 swap
docker stats --no-stream # 各容器实时占用
docker image prune -f    # 清理悬空镜像（不删带 tag 的历史版本）
```

内存预算：backend ≤768m、mysql ≤512m、nginx ≤64m；宿主另有 MiShop/TCM 两个 JVM，勿再增设常驻服务。

## 6. 故障处置

| 症状 | 处置 |
| --- | --- |
| 502（/yaoanjian/ 打不开） | `docker compose ps` 看容器健康；`logs backend` 查启动错误；确认 8090 在监听 |
| 后端反复重启 | 多为内存/数据库连接：看 `logs`，检查 `.env` 与 mysql 健康 |
| DeepSeek 报错/超时 | 后端自动降级本地知识模板，风险筛查不受影响；核对 `.env` 的 LLM_API_KEY |
| SSE 无流式效果 | 确认宿主 snippet 与容器 nginx 的 `proxy_buffering off` 均生效 |
| 宿主 nginx 异常 | 用 `/etc/nginx/*.bak.*` 备份回退，`nginx -t && systemctl reload nginx` |
| 磁盘满 | 清悬空镜像、过期备份；`docker system df` 查看占用 |

## 7. 禁止事项

- 禁止对生产库执行破坏性测试；测试一律走独立库或测试账号。
- 禁止把 3306/8090/8080 绑定 0.0.0.0 或加入安全组。
- 禁止把 `.env`、密钥、用户数据提交 Git 或写入文档。
- 禁止 `docker system prune -a`（会删掉回滚所需的历史版本镜像与共存服务镜像）。
