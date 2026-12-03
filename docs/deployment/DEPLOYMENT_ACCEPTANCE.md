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

1. **无域名 HTTPS**：复用宿主 TCM 自签名 IP 证书，浏览器提示不受信任；未实现正式域名 HTTPS，也未配置 HTTP→HTTPS 强制跳转（80 端口与 MiShop 共存、证书不受信任，强跳会破坏可用性）。
2. **备份无异地容灾**：备份与数据同盘，云盘故障场景无法恢复；后续可加对象存储异地同步。
3. **资源受限**：1.8GB 内存与两个既有服务共存（swap 已用约 1GB），并发容量面向课程演示规模，未做 >20 并发与浸泡测试（承接 BUG-021）。
4. **RAG 向量为本地哈希嵌入**（非语义模型），召回质量以阶段七评测为准（承接 BUG-022）；APPROVED 规则仅 3 条，"未命中≠安全"话术兜底。
5. 生产 DeepSeek Key 为用户提供的开发 Key 复用，建议正式运营前更换独立生产 Key 并配置用量告警。

## 9. 验收结论

- 上线检查 16/16 通过；P0=0；部署期间 P1/P2 问题 3 项全部修复并回归。
- 备份恢复演练、回滚演练、共存服务回归、日志密钥扫描均真实执行并通过。
- **阶段八部署验收：通过（Agent 实测自评）**；按项目门禁，最终验收以用户确认为准。
- Git 提交在本地 `feature/stage-4-frontend` 分支完成；**推送远程与 tag v1.0.0 待用户确认后执行**。
- 按用户指令，本阶段结束后停止，不继续阶段九（文档与答辩）。
