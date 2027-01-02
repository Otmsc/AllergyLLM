# 部署运维

## 1. 环境要求

- 云服务器：Linux x86_64，2 核 4 GB 起步，建议 4 核 8 GB（OCR 与向量检索较吃内存）。
- 软件：Docker 24+、Docker Compose v2、Nginx（宿主机）、OpenSSL、jq（初始化脚本使用）。
- 目录：`/opt/yaoanjian`（应用、脚本、备份统一放这里）。

## 2. 目录与产物

```text
/opt/yaoanjian/
├── .env                      # 生产环境变量（权限 600，不入库）
├── docker-compose.prod.yml
├── backend/
│   ├── Dockerfile
│   └── target/allergy-platform-<version>.jar
├── frontend/
│   ├── Dockerfile
│   ├── nginx.conf / security-headers.conf
│   └── dist/                 # 前端构建产物（VITE_BASE=/yaoanjian/）
├── init/ migrations/ seed/   # 数据库初始化、迁移与种子数据
├── scripts/                  # deploy.sh、backup.sh、restore.sh、healthcheck.sh 等
├── backups/                  # 加密备份（.sql.gz.enc）
└── logs/
```

## 3. 环境变量

复制 `deploy/.env.example` 为 `.env`，执行 `chmod 600 .env`，所有密钥用 `openssl rand` 生成：

| 变量 | 必填 | 说明 |
| --- | --- | --- |
| `APP_VERSION` | 是 | 镜像版本标签，回滚时改回上一版本 |
| `DB_ROOT_PASSWORD` / `DB_PASSWORD` | 是 | MySQL root 与业务账号密码 |
| `JWT_SECRET` | 是 | 至少 32 字符，缺失或过短后端拒绝启动 |
| `BACKUP_PASSPHRASE` | 是 | 备份加密口令；未配置时 `backup.sh` 拒绝备份 |
| `LLM_API_KEY` / `LLM_BASE_URL` / `LLM_MODEL` | 否 | 大模型配置，留空时 AI 功能降级 |
| `LLM_THINKING_ENABLED` | 否 | 是否请求模型输出思考过程，默认开启 |
| `AI_EMBEDDING_BASE_URL` / `AI_EMBEDDING_API_KEY` / `AI_EMBEDDING_MODEL` | 否 | 向量化配置，留空使用本地哈希向量 |
| `RAG_VECTOR_MIN_SCORE` | 否 | 向量命中阈值，`-1` 按提供方自动选择 |
| `WEB_SEARCH_API_KEY` | 否 | 联网检索增强 |
| `EXTERNAL_DRUG_IMPORT_ENABLED` | 否 | 外部候选药品导入，默认 `false` |
| `DRUG_OCR_ENABLED` / `DRUG_OCR_COMMAND` / `DRUG_OCR_TIMEOUT_MS` | 否 | 拍照识药 OCR 开关、命令与超时 |
| `DRUG_RECOGNIZE_TEMP_DIR` / `DRUG_RECOGNIZE_MAX_BYTES` | 否 | 识药临时目录与图片大小上限（默认 5 MB） |
| `AGENT_TOOL_TIMEOUT_MS` | 否 | Agent 单工具超时（默认 8000 ms） |
| `APP_CORS_ORIGINS` | 否 | 允许的跨域来源 |
| `OCR_IMAGE_TAG` | 否 | OCR 镜像标签（默认 `1`） |

## 4. 首次部署

1. **初始化服务器**：按 `deploy/scripts/server-setup.sh` 安装 Docker、创建目录、配置防火墙（仅开放 80/443）。
2. **配置宿主机 Nginx**：将 `deploy/nginx/host-yaoanjian.conf` 作为片段引入现有 `server` 块，提供 `/yaoanjian/` 子路径转发、HTTPS 与安全响应头；HTTP 入口对 `/yaoanjian/` 301 跳转 HTTPS。
3. **上传产物**：本地完成后端打包与前端构建后，执行 `pwsh -File deploy/local/upload.ps1 -Server <主机别名> -Version <版本>`，脚本会同步 jar、Dockerfile、Nginx 配置、迁移与种子数据（不上传 `.env`）。
4. **初始化数据库**：首次启动 MySQL 后执行 `deploy/init/02-migrations.sh` 与 `deploy/init/03-seed.sh`（或手动导入 `01-schema.sql`、`migrations/*.sql`、`seed/knowledge_data.sql.gz`）。
5. **启动服务**：`cd /opt/yaoanjian && ./scripts/deploy.sh up`。
6. **初始化账号**：`ADMIN_PW=<管理员口令> DEMO_PW=<演示口令> ./scripts/init-accounts.sh`（口令只经环境变量传入）。
7. **重建检索索引**：调用管理端 `POST /api/admin/rag/reindex` 或重启后端等待启动预热完成。
8. **验收**：`./scripts/healthcheck.sh` 与 `pwsh deploy/local/smoke-test.ps1` 快速冒烟。

### 升级发布

1. 本地更新代码，执行后端测试与前端测试；
2. 若涉及数据库变更，先备份，再在服务器手动执行新增迁移：
   ```bash
   docker compose -f docker-compose.prod.yml exec -T mysql \
     sh -c 'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD" allergy_llm' < deploy/migrations/V0xx__xxx.sql
   ```
3. 上传新版本产物并修改 `.env` 中的 `APP_VERSION`；
4. `./scripts/deploy.sh up`：自动预备份 → 构建镜像 → 滚动重启；`healthcheck.sh` 验证。

### 回滚

```bash
./scripts/deploy.sh rollback <上一版本号>
```

需要本机仍保留对应版本的镜像标签。若涉及数据库结构变更，需评估回滚兼容性并按备份恢复。

## 5. 数据库备份与恢复

- **备份**：`backup.sh` 使用 `mysqldump --single-transaction` 导出后 gzip，再以 AES-256-CBC（PBKDF2 200000 轮）加密，仅保留密文；默认保留最近 7 份每日备份与最近 4 份每周备份。建议加入 cron 每日凌晨执行。
- **恢复演练（默认）**：`./scripts/restore.sh backups/<file>.sql.gz.enc` 恢复到独立临时库，核对表行数后自动删除，不影响生产。
- **生产恢复**：`./scripts/restore.sh backups/<file>.sql.gz.enc --production --yes-i-know`，会先自动备份当前库再整库覆盖。
- `BACKUP_PASSPHRASE` 丢失将无法解密备份，请与服务器分开保管。

## 6. 拍照识药 OCR 服务

- `docker-compose.prod.yml` 中的 `ocr` 服务基于 `deploy/ocr/Dockerfile`（python:3.11-slim + RapidOCR / onnxruntime），常驻运行。
- 后端与 `ocr` 共享临时卷 `ocr_scan`（容器内 `/data/drug-scan`），后端挂载 Docker 套接字，通过命令在 `ocr` 容器内执行识别脚本；识别完成并解码后立即删除原图。
- 首次部署或镜像更新：`docker compose -f docker-compose.prod.yml build ocr`。
- 若暂不需要识药功能，可在 `.env` 设置 `DRUG_OCR_ENABLED=false` 并移除 `ocr` 服务。

## 7. 安卓演示包

安卓端通过 Capacitor 封装同一套前端构建产物，提供本地通知与系统闹钟插件：

1. 安装 JDK 17 与 Android SDK（`platforms;android-34`、`build-tools;34.0.0`、`platform-tools`）；
2. 在仓库根目录执行：
   ```powershell
   pwsh scripts/build-android.ps1 -ApiBase https://<服务器地址>/yaoanjian/api
   ```
   脚本会构建安卓版 Web 产物、`npx cap sync android`、构建 debug APK，并复制为 `frontend/public/download/yaoanjian-demo.apk`；
3. APK 不纳入 Git（`.gitignore` 已排除 `frontend/public/download/*.apk`），部署时单独上传到服务器前端静态目录的 `download/` 下；
4. 演示包需信任服务器证书：`network_security_config.xml` 仅对演示服务器地址放行，其他域名仍按系统校验；
5. 版本号在 `frontend/android/app/build.gradle` 维护（`versionCode` / `versionName`）。

> 说明：演示包为 debug 构建，仅用于功能演示与验收，不适合作为正式发行的应用市场版本。

## 8. 运维检查清单

- [ ] `docker compose -f docker-compose.prod.yml ps` 四个容器均为 healthy/running
- [ ] `GET /api/health` 返回正常，宿主机 HTTPS 访问 `/yaoanjian/` 返回 200
- [ ] 最近一次备份存在且为 `.enc` 密文，备份日志无错误
- [ ] 管理端治理页无异常：导入批次、来源核验、审计日志正常
- [ ] 磁盘剩余空间充足（日志、备份、镜像）
- [ ] 证书到期时间（自签名证书需提前更换）

## 9. 常见问题

| 现象 | 排查方向 |
| --- | --- |
| 后端启动失败 | 检查 `JWT_SECRET` 是否 ≥32 字符、数据库连接与迁移是否执行 |
| 前端子路径资源 404 | 构建时缺少 `VITE_BASE=/yaoanjian/`，或 Nginx 未按片段配置 |
| AI 回答走降级提示 | 未配置或配置错误的 `LLM_API_KEY`；查看 `docker compose logs backend` |
| 识药提示需要手动输入 | `DRUG_OCR_ENABLED=false` 或 OCR 容器未启动、命令路径不对 |
| 新增用药提醒偶发失败 | 查看后端是否处于重启窗口；前端已使用 `/api/health` 等待启动完成 |
| 备份失败 | 未设置 `BACKUP_PASSPHRASE`、MySQL 容器异常或磁盘已满 |
