# 药安鉴阶段八部署验收报告（DEPLOYMENT_ACCEPTANCE）

> 验收日期：2026-12-03
> 验收方式：全部结果来自真实服务器操作与公网接口实测，无虚构数据。
> 明细证据：`stage8_smoke_results.json`（16 项冒烟原始结果与耗时）、服务器 `/opt/yaoanjian/backups/backup.log`。
> 本报告不含任何真实密钥与账号口令；生产密钥仅存于服务器 `/opt/yaoanjian/.env`（权限 600）。

## 1. 部署前检查结论

| 检查项 | 结果 |
| --- | --- |
| 阶段七验收 | 通过：真实接口断言 169/169，P0=0、P1=0（`docs/testing/AI_TEST_REPORT.md`） |
| 前后端集成 | 已完成：阶段六前端助手 + 阶段七全链路回归通过 |
| 后端构建 | `mvn package` 174/174 测试通过，产出 `allergy-platform-0.8.0.jar` |
| 前端构建 | `VITE_BASE=/yaoanjian/`、`VITE_API_BASE=/yaoanjian/api` 构建通过，vitest 25/25 |
| 迁移脚本 | V002-V007 完整；V007 为本次部署补齐的药品说明书字段漂移修复（见 §7） |
| 配置分离 | 开发 `application.yml`（无密钥默认值）/ 生产 `application-prod.yml` + 服务器 `.env` |
| Git 密钥扫描 | 已跟踪文件无 API Key/密码/密钥明文（rg 扫描 sk-/password/secret 通过） |

## 2. 服务器信息（实测）

| 项 | 值 |
| --- | --- |
| 云服务商 | 阿里云 ECS |
| 公网 IP | 101.37.241.65 |
| 操作系统 | Alibaba Cloud Linux 3 |
| 规格 | 2 vCPU / 1.8GB RAM（另配置 2GB swapfile，fstab 持久化，swappiness=10） |
| 磁盘 | 40GB，部署后剩余 28GB（使用 26%） |
| 域名 | 无（HTTPS 为自签名 IP 证书，见 §5 已知限制） |
| SSH | `ssh xiaomi-server`（root，密钥 `~/.ssh/id_ed25519_xiaomi_mall`，别名配置于本机 ssh config；口令不入仓库） |
| 安全组 | 22/80/443/8080 对外；8090 仅绑定 127.0.0.1；MySQL 3306 不暴露公网 |
| Docker | Docker CE 26.1.3 + Docker Compose v2.27.0（本次部署安装） |
| 共存服务 | MiShop 商城（80）、TCM 平台（8080/443），采用增量共存方案，未改动既有服务 |

## 3. 运行容器列表（验收时实测 `docker compose ps` / `docker stats`）

| 容器 | 镜像 | 状态 | 端口 | 内存 |
| --- | --- | --- | --- | --- |
| yaoanjian-mysql-1 | mysql:8.0.34 | Up (healthy) | 仅 internal 网络，无公网端口 | 129.8MiB / 512MiB |
| yaoanjian-backend-1 | yaoanjian-backend:0.8.0 | Up (healthy) | 8080/tcp 仅容器网络 | 293.6MiB / 768MiB |
| yaoanjian-nginx-1 | yaoanjian-frontend:0.8.0 | Up (healthy) | 127.0.0.1:8090->80 | 3.9MiB / 64MiB |

- 宿主可用内存约 1058MB；compose 项目名 `yaoanjian`，应用目录 `/opt/yaoanjian`。
- 重启策略 `unless-stopped`；日志 json-file 轮转（10m x 3）；后端文件日志持久化于卷 `backend-logs`。
- 无 Redis、无独立向量服务（RAG 向量为库内 JSON + 内存余弦检索，符合阶段一设计）。

## 4. 访问地址与上线检查（16/16 通过）

- 前端：`http://101.37.241.65/yaoanjian/` 与 `https://101.37.241.65/yaoanjian/`（自签名证书，浏览器需手动信任）。
- API 前缀：`/yaoanjian/api`；健康检查：`/yaoanjian/actuator/health`。
- 测试从本地 Windows 经公网执行，脚本 `deploy/local/smoke-test.ps1` 可重复运行；原始结果 `stage8_smoke_results.json`。

| # | 测试 | 结果 | 实测耗时 |
| --- | --- | --- | --- |
| 1 | 前端访问（200，资源基路径 /yaoanjian/） | 通过 | 132ms |
| 2 | demo 登录（200，token 168 字符） | 通过 | 294ms |
| 3 | 错误口令（业务码 40101） | 通过 | 227ms |
| 4 | admin 登录（role=ADMIN） | 通过 | 212ms |
| 5 | 后端健康（status=UP） | 通过 | 95ms |
| 6 | 药品查询（关键词命中 total=4） | 通过 | 125ms |
| 7 | DeepSeek 问答（provider=DEEPSEEK，fallback=False，回答 286 字） | 通过 | 1454ms |
| 8 | RAG 检索（hits=5，evidence=7，首条为阿莫西林说明书） | 通过 | 258ms |
| 9 | Agent 工具调用（DRUG_LOOKUP + INGREDIENT_LOOKUP） | 通过 | 1403ms |
| 10 | Agent 审计落库（auditTotal=2） | 通过 | 117ms |
| 11 | 未登录访问档案（401） | 通过 | 96ms |
| 12 | 跨用户读会话（404/40401） | 通过 | 99ms |
| 13 | 跨用户读档案（403/40301） | 通过 | 101ms |
| 14 | 风险筛查（阿莫西林 vs 青霉素过敏：MATCHED/HIGH，matchedCount=1，规则引擎权威） | 通过 | 151ms |
| 15 | SSE 流式（6492 字节，event:done 正常结束） | 通过 | 2070ms |
| 16 | HTTPS 访问（200，自签名 IP 证书 -k） | 通过 | 118ms |

补充检查：

- 日志密钥扫描：backend stdout、backend 文件日志、nginx 日志中 API Key/JWT/密码明文命中 **0**。
- 共存服务回归（公网实测）：MiShop 80=200、TCM 8080=200、TCM 443=200，均未受影响。
- 宿主 nginx 变更仅为两处 `include /etc/nginx/snippets/yaoanjian.conf;` 增量插入，原配置已备份（`/etc/nginx/conf.d/*.bak.yaj.*`），`nginx -t` 通过后 reload。

## 5. 数据库状态与备份恢复

### 5.1 数据库（生产库 allergy_llm，容器内 MySQL 8.0.34）

- 表 **36** 张：schema.sql 20 表 + V002-V007 迁移全部执行成功（初始化日志可见）。
- 知识种子与本地开发库逐表计数一致：drug **139**、ingredient **203**、allergen **122**、ingredient_allergen **70**（APPROVED 3 / PENDING 67）、RAG 文档 **101** / 分段 **1185**。
- 种子仅含 13 张知识表，**不含任何本地用户数据**；生产用户为部署时经注册 API 新建的 admin（ADMIN）与 demo（USER）两个账号。
- demo 档案 1 条 + 青霉素过敏记录（HIGH/CONFIRMED/SELF_REPORTED），支撑筛查验收样本。
- 向量索引经 `POST /api/admin/rag/reindex` 重建：local-hash-ngram-v1，1185 分段向量非空。

### 5.2 备份与恢复演练（真实执行）

- 手动备份：`/opt/yaoanjian/backups/allergy_llm_20261203_193806.sql.gz`（802556 字节），`backup.log` 记录 start/ok。
- 定时备份：root crontab `30 3 * * * /opt/yaoanjian/scripts/backup.sh`；保留策略 7 份日备 + 4 份周备。
- **恢复演练通过**：`restore.sh` 将备份恢复至独立库 `allergy_llm_restore_test`，8 张抽查表行数与生产逐一相等、表数 36 一致，演练后独立库已删除。恢复能力以行数比对验证，非仅"命令执行成功"。
- 备份位置：同一云盘 `/opt/yaoanjian/backups`（未做异地容灾，见 §7）。

### 5.3 回滚

- 镜像按版本 tag 保留（yaoanjian-backend/frontend:0.8.0）；`./scripts/deploy.sh rollback 0.8.0` 实际执行成功。
- 升级流程自动先备份数据库；数据库结构不自动回滚，不兼容迁移需走生产恢复流程（见 DEPLOYMENT_GUIDE §4）。

## 6. 运维能力交付

| 能力 | 入口 |
| --- | --- |
| 容器查看 / 启停 / 重启 / 日志 | `SERVER_OPERATIONS.md` §1-§3（docker compose 命令集） |
| 健康检查 | `./scripts/healthcheck.sh`（容器状态 + 接口探活 + 磁盘/内存） |
| 数据库备份 / 恢复 | `./scripts/backup.sh` / `./scripts/restore.sh`（默认独立库演练） |
| 版本更新 / 回滚 | `./scripts/deploy.sh up` / `rollback <tag>` |
| 磁盘 / 资源检查 | `SERVER_OPERATIONS.md` §5 |

## 7. 部署期间发现并修复的问题

| 编号 | 等级 | 问题 | 修复与回归 |
| --- | --- | --- | --- |
| BUG-023 | P1 | 本地库 drug 表 8 个说明书字段（full_name/english_name/image_url/usage_dosage/indications/contraindications/adverse_reactions/storage）从未纳入 schema.sql/迁移，生产初始化后药品详情字段缺失（schema 漂移） | 新增 `deploy/migrations/V007__drug_label_fields.sql`（information_schema 幂等加列 + 版本登记）；全列比对确认本地/生产一致，药品查询与详情接口复测通过 |
| BUG-024 | P2 | backend 容器健康检查用 `/dev/tcp` 探活，基础镜像 shell 为 dash 不支持，容器永远 unhealthy | 健康检查改为 `["CMD","bash","-c","exec 3<>/dev/tcp/..."]` 显式 bash；三容器均 healthy |
| BUG-025 | P2 | restore.sh 的 mysql_exec 包装在管道下引号/参数传递错误，演练库建库失败 | 改为 `mysql -uroot -p"$DB_ROOT_PASSWORD" "$@"` 直传 + 演练行数硬校验；恢复演练通过 |

另有部署脚本迭代修正（非产品缺陷）：init-accounts.sh 管理员提权 SQL 改 heredoc stdin 传入；详见 DEVELOPMENT_LOG DEC-034。

## 8. 已知限制与尚存风险（如实声明）

1. **无域名 HTTPS**：复用宿主 TCM 自签名 IP 证书，浏览器提示不受信任；未实现正式域名 HTTPS，也未配置 HTTP→HTTPS 强制跳转（80 端口与 MiShop 共存、证书不受信任，强跳会破坏可用性）。（**勘误 2026-12-18 DEC-076**：已实现 /yaoanjian/ 路径级 HTTP→HTTPS 301 强跳（仅本路径不影响共存服务），待部署生效；HSTS 仍不启用——自签名证书下会禁证书例外致站点不可用，待域名+可信 CA。原文保留供追溯。）
2. **备份无异地容灾**：备份与数据同盘，云盘故障场景无法恢复；后续可加对象存储异地同步。
3. **资源受限**：1.8GB 内存与两个既有服务共存（swap 已用约 1GB），并发容量面向演示环境规模，未做 >20 并发与浸泡测试（承接 BUG-021）。
4. ~~RAG 向量为本地哈希嵌入~~（**2026-12-07 DEC-061 已解决**：生产接入 SiliconFlow BAAI/bge-m3 语义嵌入，阈值 0.46+库外药名守卫，v1 20/20、v2 59/60，见 §11）；~~APPROVED 规则仅 3 条~~（DEC-044 起 78 条，10 条 PENDING 待人工审核），"未命中≠安全"话术兜底保留。
5. ~~生产 DeepSeek Key 复用开发 Key~~（**2026-12-07 DEC-061 C3 已完成**：生产更换独立 DeepSeek Key，仅服务器 .env(600)，不入 Git）；用量告警仍未配置。

## 9. 验收结论

- 上线检查 16/16 通过；P0=0；部署期间 P1/P2 问题 3 项全部修复并回归。
- 备份恢复演练、回滚演练、共存服务回归、日志密钥扫描均真实执行并通过。
- **阶段八部署验收：通过（Agent 实测自评）**；按项目门禁，最终验收以用户确认为准。
- Git 提交在本地 `feature/stage-4-frontend` 分支完成；**推送远程与 tag v1.0.0 待用户确认后执行**。
- 按用户指令，本阶段结束后停止，不继续阶段九（文档与答辩）。

## 10. 0.10.5 升级验收（2026-12-07，DEC-052）

用户指令「将项目部署到云服务器 同时提交一下代码到远程仓库」，执行 0.8.0→0.10.5 生产升级。

### 10.1 升级内容

- 代码：DEC-035~051 累积改进（SSE 误报修复、通用知识兜底、CRAG 外部增强、输出纪律与话题门禁、话术信任修复、身份净化、管理端对话审计与定期清理、界面模式开关移除等），提交 **38e11b7** 已推送 `origin feature/stage-4-frontend`。
- 数据库：V008 迁移（`ai_web_search_usage` 表 + `ai_conversation.answer_source` 列）；18 张知识表快照 REPLACE 同步：ingredient **203→290**、RAG 文档 **101→120**、分段 **1185→1245**、APPROVED 规则 **3→78**、allergen 122、knowledge_source 160；**用户表未触碰（users=2、profiles=1 保持）**。
- 配置：博查 `WEB_SEARCH_API_KEY` 注入服务器 `.env`（600，不入 Git）；compose 透传；`APP_VERSION=0.10.5`。

### 10.2 升级期缺陷（BUG-048，P1，已修复）

首轮上线检查发现镜像 tag 0.10.5 实跑 0.8.0 旧 jar：`backend/target/` 残留双版本 jar，Dockerfile 通配符 `COPY target/allergy-platform-*.jar /app/app.jar` 按字母序后者（0.8.0）覆盖前者。修复：Dockerfile `ARG APP_VERSION` 精确 COPY + compose build args + `upload.ps1` 上传前清理旧 jar/dist。重建后容器内 app.jar=62,976,327B（0.10.5）。复现与回归见 `docs/testing/regression-2026-12-07-prod-upgrade-0105.md`。

### 10.3 上线检查（真实公网实测，19/19 通过）

| # | 检查项 | 结果 | 实测 |
| --- | --- | --- | --- |
| 1 | 前端 index 200 且 base=/yaoanjian/ | 通过 | 227ms，资源哈希与本地构建一致 |
| 2 | actuator health UP | 通过 | 188ms |
| 3 | demo 登录 | 通过 | 591ms，token 168 字符 |
| 4 | admin 登录 | 通过 | 202ms，role=ADMIN |
| 5 | 药品查询 阿莫西林 | 通过 | 277ms，total=4 |
| 6 | 药品图片 cn-101.jpg | 通过 | 89ms |
| 7 | RAG 常见过敏原 | 通过 | 1352ms，docs=5，top1=常见过敏原总览 |
| 8 | RAG 证据来源完整 | 通过 | sourceId/sourceName 全有 |
| 9 | 科普 answerSource=KNOWLEDGE_BASE | 通过 | 3025ms（不再拒答/档案劫持） |
| 10 | 科普回答含具体过敏原 | 通过 | 同上 |
| 11 | RISK_SCREENING 工具成功 | 通过 | 1417ms |
| 12 | 风险回答含高风险警示 | 通过 | 同上 |
| 13 | 无绝对安全矛盾表述 | 通过 | 同上 |
| 14 | 规则引擎直查 HIGH/MATCHED | 通过 | 281ms（demo 青霉素档案 x 阿莫西林） |
| 15 | 外部增强有回答 | 通过 | 4052ms，EXTERNAL_AUGMENTED + WEB_SEARCH SUCCESS（博查生产首次走通） |
| 16 | SSE 流式完整 | 通过 | 2718ms，156 事件含 done |
| 17 | admin 对话审计可查 | 通过 | 239ms，total=14 |
| 18 | 普通用户访问审计被拒 | 通过 | code=40301 |
| 19 | 未登录访问档案 401 | 通过 | 72ms |

另：HTTPS（自签名 IP 证书，-k）200；三容器 healthy；测试会话已清理。

### 10.4 备份与回滚

- 升级前自动备份 `allergy_llm_20261207_150143.sql.gz`（906,892B），保留策略执行；重建前再次自动备份。
- 回滚：`./scripts/deploy.sh rollback 0.8.0`（0.8.0 镜像仍在本机；V008 为增量加列/加表，对 0.8.0 兼容，schema 不自动回滚）。

### 10.5 结论

- **0.10.5 升级验收：通过（19/19，P0=0，BUG-048 已修复并回归）**；生产=本地=0.10.5，代码与文档均已推送远程。
- 已知限制承接 §8：无域名自签名 HTTPS、备份同盘、DeepSeek Key 复用开发 Key、本地哈希嵌入（语义脚本待 Key）、OCR 待 Python 环境。

## 11. 0.10.10 升级验收（2026-12-07，DEC-061）

用户指令「所有搜索改防抖实时搜索，确认部署，SiliconFlow Key 接入语义 Embedding，DeepSeek Key2 作独立生产 Key」，执行 0.10.7→0.10.10 生产升级（0.10.8 家属备注/复制降级 + 0.10.10 语义检索/守卫/快照/防抖；0.10.9 为阈值扫描中间构建未部署）。

### 11.1 升级内容

- 代码：DEC-058（家属备注 V009、邀请码 execCommand 降级复制、成员列表样式）+ DEC-061（SiliconFlow BAAI/bge-m3 语义 Embedding、阈值 0.46、DrugEntityGuard 库外药名守卫、向量快照常驻查询零 DB、reindex strict+重试修复 BUG-060、前端全部搜索 300ms 防抖）。
- 数据库：**V009 幂等迁移生产执行并核对**（版本表 1/V009/V008/V007，`profile_access.member_remark` 存在）；知识数据未动（120 文档/1245 分段/78 APPROVED 规则），用户数据未触碰。
- 配置：服务器 `.env` 扩至 **14 变量**（新增 AI_EMBEDDING_BASE_URL/API_KEY/MODEL/DIM、RAG_VECTOR_MIN_SCORE=0.46；APP_VERSION=0.10.10；**LLM_API_KEY 更换为独立生产 Key＝C3**）；Key 仅 .env(600) 不入 Git；旧配置备份 .env.bak-0.10.7。
- 向量：生产 `POST /api/admin/rag/reindex` 全量重嵌入 **120 文档/1245 分段 bge-m3，61,973ms，code=0**。

### 11.2 上线检查（真实公网实测）

- `verify_prod_0105.mjs` **21/21**：静态资源实拉（index-BKlF6efB.js 1,223,037B / index-xqLVvUcB.css 388,494B）、demo/admin 双登录、药品查询 total=4、RAG docs=5 来源完整、科普 KNOWLEDGE_BASE、RISK_SCREENING SUCCESS+高风险警示+无绝对安全表述、规则引擎 HIGH/MATCHED、SSE 167 事件含 done、admin 审计 total=48、40301/401 权限边界；测试会话 47–49 已清理。
- 语义/守卫专项探针 **6/6**：demo 登录 258ms；芒果 insuff=false docs=3 top1=芒果专题（1749ms）；替格瑞洛（287ms）/司美格鲁肽（1695ms）insuff=true（B2 生效，库外药名不再误召回）；家属备注路由未登录 **401 code=40101 非 404**（V009 路由生效）；口语虾变体 insuff=false docs=5（top1=美洛昔康说明书，排序不稳定为已知限制）。
- 三容器 healthy（backend/nginx 0.10.10，mysql 8.0.34 未动）；共存服务 MiShop(:18080=200)/TCM(:18081=401 正常)/宿主 nginx HTTPS 200 未动。

### 11.3 备份与回滚

- 升级前自动备份 `backups/allergy_llm_20261207_201740.sql.gz`（**932,172B**），保留策略执行。
- 回滚：`./scripts/deploy.sh rollback 0.10.7`（0.10.7 镜像仍在本机；V009 为增量加列，对 0.10.7 兼容，schema 不自动回滚）。

### 11.4 结论

- **0.10.10 升级验收：通过（21/21 + 探针 6/6，P0=0，BUG-060 已修复并回归）**；生产=本地=0.10.10。
- 本地代码与文档已提交并推送远程（**188956d**，feature/stage-4-frontend）。
- 已知限制承接 §8：无域名自签名 HTTPS、备份同盘（C1/C2 仍欠）；语义侧新限制见 `AI_RAG_DESIGN.md` §15 项 7 与 `docs/testing/regression-2026-12-07-semantic-b2-deploy.md` §9（口语排序、远程嵌入 P95、查询降级、0.46 扩库重扫、B2 过拒取舍）。

## 12. 0.11.1 升级验收（2026-12-10，DEC-070）

> 升级路径：生产 0.10.10 → **0.11.1**（DEC-069 四阶段优化成果上生产；本轮无代码改动，纯部署+文档）。
> 完整实测记录：`docs/testing/regression-2026-12-10-dec070-prod-deploy.md`。

### 12.1 升级内容

- 代码：DEC-069 全部改动（编排器 4 修复、ToolParamSpec 统一参数校验、V010 usage 采集、`GET /api/admin/ai/stats`、hikari 超时 5s、管理端统计卡片；mvn 337/337、vitest 82/82、一键回归 run2 6/6）。本轮未再改代码、未重跑 mvn。
- 数据库：**V010 `ai_llm_usage` 幂等迁移生产手动执行并核对**（版本表 V002/004/005/006/007/008/009/010，V003 无登记行属历史正常口径）；表数 **37→38**；知识数据未动（120 文档/1245 分段/78 APPROVED 规则），用户数据未触碰。
- 配置：服务器 `.env` `APP_VERSION=0.11.1`，14 键齐全；旧配置备份 `.env.bak-0.10.10`；Key 仅 .env(600) 不入 Git。
- 前端：生产构建 27.38s；新主 bundle **index-DeN5TfAU.js**（公网实拉 **1,223,037B**）；CSS index-xqLVvUcB.css 388,494B 不变；旧 bundle index-BKlF6efB.js 升级后 **404**（已断言）。
- 向量：无需重嵌入（bge-m3 快照与 DEC-061 配置未变，mysql 容器 up 7 天未动）。

### 12.2 上线检查（真实公网实测）

- `verify_prod_0105.mjs` **21/21**：健康 UP、demo/admin 双登录、药品查询 total=4、RAG docs=5 top1=常见过敏原总览、科普 KNOWLEDGE_BASE 1474ms、规则引擎 HIGH/MATCHED 161ms、SSE **171 事件** 2797ms 含 done、admin 审计 total=52、40301/401 权限边界；奶茶问题 KNOWLEDGE_BASE（webSearch 未触发，内部证据已足属预期）；测试会话 51–53 已清理。
- `verify_prod_0111.mjs` **10/10**（新脚本）：stats 结构完整（days=7 tools=61 llmCalls=4 cost=0.0112 元**配置单价估算非账单** p95=2014ms）、llmCalls>=1 证 **V010 采集链路生产生效**、days 999→90 / 0→1 clamp、demo 40301、未登录 401、新旧 bundle 200/404。
- 三容器 healthy（backend/nginx **0.11.1**，mysql 8.0.34 未动）；宿主 nginx HTTPS(-k) 200；共存 MiShop(:18080)=200、**TCM(:18081) 根路径 404**（DEC-061 记 401 为探针口径差异，进程 7 天未重启，非本轮影响，如实记录不称回归）；backend 近 10 分钟 ERROR=0。

### 12.3 备份与回滚

- 升级前自动备份 `backups/allergy_llm_20261210_200933.sql.gz`（**6,043,803B**），retention 执行。
- 回滚：`./scripts/deploy.sh rollback 0.10.10`（0.10.10/0.10.7/0.10.6/0.10.5/0.8.0 镜像全留；V010 为增量建表，对 0.10.10 兼容，schema 不自动回滚）；磁盘余 27G。
- 数据基线：**生产 users=3（原基线 2）**，第三账号 user(3) 为 2026-12-07 16:06:27 正常注册的 USER 账号，admin/demo 完好未触碰；验收基线更新为 users=3。

### 12.4 结论

- **0.11.1 升级验收：通过（21/21 + 10/10，P0=0）**；生产=本地=**0.11.1**，生产版本漂移消除。
- 本地代码与文档已提交并推送远程（feature/stage-4-frontend）。
- 已知限制承接 §8 与回归记录 §9：无域名自签名 HTTPS、备份同盘（C1/C2 仍欠）；~~ER 图 37 实体未含 `ai_llm_usage`~~（**2026-12-17 已补：ER 图 38 实体/393 属性**）；忠实度 10 条人工抽检待执行；stats 成本为配置单价估算非账单、生产样本量小 P95 仅供趋势参考；BUG-061 剂型陷阱待处理。

## 13. DEC-076 整改验收（2026-12-18 部署并验收通过，DEC-078）

> **2026-12-18 18:33 部署完成并验收**：生产 = 本地 = 0.11.1（含 DEC-076 全量整改 + DEC-078 404 修复）。V011 手动执行（40 表）、JWT_SECRET 轮换、admin/demo 改密、BACKUP_PASSPHRASE 配置、宿主 snippet 301、加密备份恢复演练 PASSED。
> 本地证据：vitest **98/98**（16 文件）、后端单测 **356/356**、E2E **20/20**（隔离栈）、ci_integration **25/25**；ER 9 物理页 40 实体/410 属性。
> 诚实标注：§13.2 中 4–10 项为**本地隔离栈/单测/ci_integration 验证**（生产不做破坏性/写入性演练，避免触碰真实账号）；生产侧以同版本 bundle 实拉 + 登录/审计/权限抽查 + 21/21+12/12 探针佐证。

### 13.1 待部署内容

- 代码：DEC-076 批次 1+2（JWT typ=access、不透明一次性邀请、确认写入整句+紧邻+TTL+CAS、零命中映射与医疗安全护栏、服务端同意/撤回/导出/注销、限流与登录锁定、发起筛查 EDIT、草稿字段抽取、外发最小化、旧 assistant 栈删除）。
- 数据库：**V011 手动执行**（`user_consent`/`family_invitation`，表数 38→**40**；`02-migrations.sh` 仅空库首次自动）。
- 配置：服务器 `.env` 增 `BACKUP_PASSPHRASE`（未配置 backup.sh 拒绝备份）；宿主 nginx 更新 snippet（301）；前端镜像含 security-headers.conf。

### 13.2 验收清单（部署后逐项实测填写）

| # | 检查项 | 结果（2026-12-18 实测） |
| --- | --- | --- |
| 1 | V011 执行核对：两新表存在、版本表登记、全库 40 表 | **通过**：information_schema 计数 40；V011 登记 |
| 2 | HTTP 入口 `curl -I http://.../yaoanjian/` = 301 → https；MiShop/TCM 不受影响 | **通过**：301→https；MiShop 200 / TCM 200 |
| 3 | index / assets / SSE 响应头含 X-Frame-Options/nosniff/Referrer-Policy/CSP（实拉验证）；确认无 HSTS 头 | **通过**：四头实拉在位；strict-transport 计数 0 |
| 4 | 同意闭环：建档前强制同意（服务端 v2.0）；撤回后健康写 40302；删除不受同意限制 | 本地验证通过（ci_integration 25/25 + ConsentServiceTest 4 例 + E2E consent.spec）；生产同版本佐证 |
| 5 | 导出/注销：export 返回本人数据；注销后健康数据/会话/审计/用量/草稿/邀请/授权/同意删除、账号 deleted_<id> 停用 | 本地验证通过（ci_integration 导出/注销/令牌失效断言）；生产不做注销演练（避免触碰真实账号） |
| 6 | 邀请：不透明 token 生成/接受/重放拒/撤销拒/过期拒；撤销成员同步作废邀请；旧 JWT 邀请与登录 typ 混淆被拒 | 本地验证通过（ci_integration + FamilyServiceTest 8 例 + JwtUtilTest typ 2 例 + E2E 家属全链路） |
| 7 | 确认写入：疑问/否定/跨话题肯定词不触发；TTL 过期拒；取消词生效；并发确认单次写入 | 本地验证通过（AgentOrchestratorTest 4 例 + PendingWriteServiceTest CAS/取消 2 例） |
| 8 | 零命中筛查回答为「未命中已知规则」口径，无「已发现明确匹配」误报、无内部码 | 本地验证通过（RiskScreeningToolTest 契约 2 例 + ci_integration 零命中断言 + 忠实度 F-03 阴性 PASS） |
| 9 | 限流：登录/注册/AI 超限 42901；登录失败 5 次/15 分钟锁定（测试账号） | 本地验证通过（ci_integration 注册限流 42901 + AuthServiceTest 锁定例）；生产不做压测性触发 |
| 10 | VIEW 家属发起筛查被拒；EDIT 可发起 | 本地验证通过（ScreeningServiceTest + E2E 家属链路）；SRS 矩阵同步 |
| 11 | 备份产物 .sql.gz.enc（600/目录 700）；restore.sh 解密恢复演练 40 表行数比对通过 | **通过**：stat 700/600；drill PASSED（40 表、120 文档/1245 分段行数一致） |
| 12 | 探针：verify_prod_0105/0111（https）、smoke-test.ps1、healthcheck.sh（http 期望 301）全过 | **通过**：21/21 + 12/12；healthcheck 301/200 符合预期 |
| 13 | `/api/assistant/status|chat` 404（已下线）；`/legal/*` 免登录可读 | **通过**：未登录 401（安全链）/ 认证后 **404**（DEC-078 修复 NoResourceFoundException 映射后复测）；/legal/privacy 200 |

### 13.4 部署过程取证与踩坑（DEC-078）

1. **ssh bash -s stdin 陷阱**：`docker compose exec -T` 会吞掉脚本剩余 stdin，首版一体化脚本在第 2 步后静默终止（env/V011 已执行、后续未执行）；拆分为两段并对所有 exec/deploy 调用加 `</dev/null` 根治。
2. **BCrypt 哈希 shell 展开陷阱**：哈希 `$2a$10$…` 经远程 sh 双引号被位置参数展开致改密失效（登录 401 取证）；改 SQL 文件单引号字符串执行修复（LENGTH=60 核对）。
3. **backup.sh pipefail 陷阱**：weekly glob 无匹配时 `ls` 返回 2，pipefail 使备份"成功但退出码 2"→deploy 报 WARNING；两条 retention 管道加 `|| true` 修复，复跑 BACKUP_EXIT=0。
4. **500→404 缺陷**：已下线接口认证后请求抛 NoResourceFoundException 被 catch-all 映射 500；GlobalExceptionHandler 增 404 映射 + 单测（356/356），重部署后复测 404。
5. **重部署瞬断窗口**：deploy.sh up 重建 backend/nginx 容器期间（约 40s）公网 502，用户反馈"无法打开"即此窗口；容器 healthy 后 root/profile 200 恢复。后续升级建议低峰执行并提前公告。

### 13.3 已知限制（承接与新增）

- 无 HSTS（自签名 IP 证书约束，待域名+可信 CA）；限流进程内单实例口径（多实例需外置）；备份已加密但同盘无异地；忠实度 F-03 阴性用例待复跑；演示视频与项目介绍材料仍欠（BUG-010）。
