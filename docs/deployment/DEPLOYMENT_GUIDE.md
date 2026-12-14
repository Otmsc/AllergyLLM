# 药安鉴部署指南（DEPLOYMENT_GUIDE）

阶段八交付。适用版本：后端 **0.11.1** / 前端同版本构建产物（2026-12-10 DEC-070 升级，验收见 DEPLOYMENT_ACCEPTANCE §12；0.10.5 升级记录见 §10、初版 0.8.0 部署记录见 §1–9）。
升级注意：`upload.ps1` 会先清理服务器旧 jar 与 dist；Dockerfile 按 `APP_VERSION` 精确 COPY jar，升级前先改服务器 `.env` 的 `APP_VERSION`（或由升级脚本 sed）。
本文档不包含任何真实密钥；生产密钥仅存在于服务器 `/opt/yaoanjian/.env`（权限 600）。

## 1. 部署架构

服务器：阿里云 ECS 101.37.241.65（Alibaba Cloud Linux 3，2 vCPU / 1.8GB RAM + 2GB swap，40GB 磁盘）。
该服务器同时承载 MiShop 商城与 TCM 平台，本项目采用**增量共存**方案，不改动既有服务：

```
公网 :80/:443 (宿主 nginx, 既有)
   └─ location /yaoanjian/  ──> 127.0.0.1:8090
                                   └─ 容器 nginx (前端静态 + /api 反代)
                                         └─ 容器 backend (Spring Boot :8080, 仅容器网络)
                                               └─ 容器 mysql (8.0.34, 仅 internal 网络)
```

- 访问地址：`http://101.37.241.65/yaoanjian/` 与 `https://101.37.241.65/yaoanjian/`。
- HTTPS 复用宿主 TCM 的**自签名 IP 证书**（无域名），浏览器会提示不受信任，属已知限制，非正式域名 HTTPS。
- 数据库、后端端口均不暴露公网；安全组仅 22/80/443/8080 可达（8090 仅绑定 127.0.0.1）。
- 无 Redis、无独立向量服务（RAG 向量为库内 JSON + 内存余弦检索）。

## 2. 交付物清单（仓库内）

| 文件 | 说明 |
| --- | --- |
| `deploy/backend/Dockerfile` | 后端运行镜像（temurin 17.0.13_11-jre-jammy，jar 本地构建后 COPY） |
| `deploy/frontend/Dockerfile` + `nginx.conf` | 前端镜像（nginx:1.27-alpine，dist 本地构建后 COPY；SSE 关缓冲） |
| `deploy/docker-compose.prod.yml` | 三服务编排：健康检查、资源限额、internal 数据网、日志轮转 |
| `deploy/nginx/host-yaoanjian.conf` | 宿主 nginx 增量片段（80 与 443 两个 server 块内 include） |
| `deploy/.env.example` | 生产环境变量模板（真实值仅服务器端） |
| `deploy/init/01-schema.sql` | 权威 DDL（20 表，与 docs/design/schema.sql 一致） |
| `deploy/init/02-migrations.sh` + `deploy/migrations/V002..V010.sql` | 首次初始化（空库）按版本序执行全部迁移；存量库升级需手动执行新迁移（§4） |
| `deploy/init/03-seed.sh` + `deploy/seed/knowledge_data.sql.gz` | 知识种子（13 张知识表，**不含任何用户数据**） |
| `deploy/scripts/server-setup.sh` | 服务器一次性初始化（swap / Docker / 目录） |
| `deploy/scripts/deploy.sh` | 服务器端构建启动 / 回滚 |
| `deploy/scripts/backup.sh` / `restore.sh` | 备份与恢复（恢复默认独立库演练） |
| `deploy/scripts/healthcheck.sh` | 健康检查汇总 |
| `deploy/local/upload.ps1` | 本地构建产物与配置上传 |

## 3. 首次部署流程

1. 本地构建（Windows，pwsh 7）：
   ```powershell
   mvn -f backend/pom.xml package          # 337 测试须全过
   cd frontend
   $env:VITE_BASE="/yaoanjian/"; $env:VITE_API_BASE="/yaoanjian/api"
   npm run build; cd ..
   ```
2. 服务器初始化（一次）：上传并执行 `deploy/scripts/server-setup.sh`。
3. 上传：`pwsh -File deploy/local/upload.ps1`。
4. 服务器生成 `/opt/yaoanjian/.env`（参照 `.env.example`）：
   - `DB_ROOT_PASSWORD` / `DB_PASSWORD`：`openssl rand -hex 16` 新生成，不复用开发口令；
   - `JWT_SECRET`：`openssl rand -hex 32`（≥32 字符，过短后端拒绝启动）；
   - `LLM_API_KEY`：DeepSeek 生产 Key；
   - `chmod 600 /opt/yaoanjian/.env`。
5. 宿主 nginx 接入（增量，先备份）：
   ```bash
   cp /etc/nginx/nginx.conf /etc/nginx/nginx.conf.bak.$(date +%F)
   cp <站点配置> <站点配置>.bak.$(date +%F)
   cp /opt/yaoanjian/nginx/host-yaoanjian.conf /etc/nginx/snippets/yaoanjian.conf
   # 在 80(default_server) 与 443(TCM ssl) 两个 server 块内各加：
   #   include /etc/nginx/snippets/yaoanjian.conf;
   nginx -t && systemctl reload nginx
   ```
6. 启动：`cd /opt/yaoanjian && ./scripts/deploy.sh up`。
   MySQL 首次启动自动执行 schema → V002..V010 迁移 → 知识种子（看 `docker compose logs mysql`）。
7. 初始化账号与向量：
   - 通过 `POST /yaoanjian/api/auth/register` 注册管理员与演示账号（强口令）；
   - SQL 将管理员 `sys_user.role_code` 置为 `ADMIN`；
   - 演示账号经 API 建档并录入青霉素过敏；
   - 管理员登录后 `POST /api/admin/rag/reindex` 重建向量（SiliconFlow bge-m3 语义嵌入，1024 维；reindex 路径远程失败 strict 报错重试，不静默降级）。
8. 上线检查：按 `DEPLOYMENT_CHECKLIST.md` 逐项执行并记录真实结果。
9. 备份 cron（root crontab）：`30 3 * * * /opt/yaoanjian/scripts/backup.sh`。

## 4. 升级与回滚

- 升级：本地构建新版本 jar/dist → `upload.ps1 -Version <new>` → **存量库手动执行新迁移**（`02-migrations.sh` 仅空库首次初始化自动执行；V009/V010 均此模式）→ 服务器 `.env` 改 `APP_VERSION=<new>` → `./scripts/deploy.sh up`（自动先备份数据库）。镜像按版本 tag 保留，旧 tag 不删除。
  V010 实际执行命令（DEC-070）：
  ```bash
  ssh xiaomi-server 'cd /opt/yaoanjian && docker compose -f docker-compose.prod.yml exec -T mysql sh -c "mysql -uroot -p\$MYSQL_ROOT_PASSWORD allergy_llm < /migrations/V010__ai_llm_usage.sql"'
  ```
  执行后核对 `knowledge_schema_version` 登记与新表结构，再启动新版本 jar。
- 回滚：`./scripts/deploy.sh rollback 0.8.0`（校验镜像存在后切 tag 重启）。**数据库结构不自动回滚**；若新版本含不兼容迁移，需用备份走生产恢复流程。
- 迁移只增不改（V00x 追加式），旧版本 jar 兼容新 schema 的加列变更。

## 5. 生产配置要点

- `application-prod.yml`：springdoc 关闭、文件日志 `/app/logs`、CORS 由 `APP_CORS_ORIGINS` 注入。
- `application.yml` 无任何密钥默认值；JWT 密钥缺失/过短启动即失败。
- 内存策略：backend `-Xmx448m` SerialGC（容器限 768m）、MySQL buffer_pool 128M / perf-schema OFF（限 512m）、nginx 限 64m；宿主 2GB swap 兜底。
- LLM Key 失效时后端自动降级本地知识模板，风险筛查（规则引擎）不受影响。

## 6. 已知限制

- 无域名，HTTPS 为自签名 IP 证书，不能声称正式 HTTPS 域名访问。
- 1.8GB 内存与既有两服务共存，并发容量有限（面向课程演示规模）。
- RAG 向量为 SiliconFlow bge-m3 语义嵌入（DEC-061 起），查询路径远程失败降级哈希（BM25 仍工作）；召回质量以 `AI_RAG_EVALUATION_V3.md` 为准（v3 混合 61/70，九条失败为冻结已知限制）。
- 备份保存在同一云盘 `/opt/yaoanjian/backups`，未做异地容灾。
