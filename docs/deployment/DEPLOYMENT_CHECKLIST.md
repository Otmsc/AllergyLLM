# 药安鉴上线检查清单（DEPLOYMENT_CHECKLIST）

逐项执行并把**真实结果**记入 `DEPLOYMENT_ACCEPTANCE.md`；禁止未验证先打勾。
测试账号使用生产新建账号；严禁对真实用户数据做破坏性操作。

> 2026-12-03：全部项目已真实执行并勾选，证据与耗时见 `DEPLOYMENT_ACCEPTANCE.md` 与 `stage8_smoke_results.json`。

## A. 部署前

- [x] 阶段七验收通过（AI_TEST_REPORT：169/169，P0=0）
- [x] 后端 `mvn package` 全测试通过，产出目标版本 jar（174/174，allergy-platform-0.8.0.jar）
- [x] 前端以 `VITE_BASE=/yaoanjian/`、`VITE_API_BASE=/yaoanjian/api` 构建，vitest 通过（25/25）
- [x] Git 无密钥（rg 扫描 sk-/password/secret 于已跟踪文件，0 命中）
- [x] 服务器资源复核：内存/磁盘/Docker/swap（1.8GB RAM + 2GB swap，磁盘余 28GB，Docker 26.1.3）
- [x] 共存服务基线记录（MiShop 80、TCM 8080/443 部署前均 200）

## B. 部署中

- [x] `/opt/yaoanjian/.env` 为服务器新生成密钥（openssl rand），权限 600
- [x] 宿主 nginx 配置已备份（*.bak.yaj.*），`nginx -t` 通过后 reload
- [x] MySQL 初始化日志可见 schema → V002..V007 → seed 全部成功（V007 为部署期补齐的说明书字段迁移）
- [x] 三容器均 healthy；8090 仅绑定 127.0.0.1
- [x] 管理员/演示账号经注册 API 创建；管理员 SQL 提权；演示过敏档案经 API 录入（青霉素 HIGH/CONFIRMED）
- [x] `POST /api/admin/rag/reindex` 成功，1185 分段向量非空（local-hash-ngram-v1）

## C. 上线检查（13 项）

- [x] 1 前端访问：`http://101.37.241.65/yaoanjian/` 200 且资源路径正确（132ms）
- [x] 2 登录认证：正确口令返回 token；错误口令业务码 40101（294/227ms）
- [x] 3 后端健康：`/yaoanjian/actuator/health` = UP（95ms）
- [x] 4 数据库连接：药品查询返回真实数据（drug 表 139 与本地一致，关键词查询 total=4，125ms）
- [x] 5 DeepSeek 调用：provider=DEEPSEEK、fallback=False、回答 286 字（1454ms）
- [x] 6 RAG 检索：hits=5、evidence=7，首条阿莫西林说明书（258ms）
- [x] 7 Agent 工具调用：DRUG_LOOKUP+INGREDIENT_LOOKUP，审计 auditTotal=2（1403/117ms）
- [x] 8 档案权限：未登录 401；跨用户会话 404/40401、档案 403/40301
- [x] 9 风险筛查：阿莫西林 vs 青霉素过敏 MATCHED/HIGH、matchedCount=1（151ms）
- [x] 10 SSE：6492 字节逐段输出，`event:done` 结束（2070ms）
- [x] 11 HTTPS：`https://101.37.241.65/yaoanjian/` 200（自签名 IP 证书 -k，如实标注，118ms）
- [x] 12 日志：backend stdout/文件日志/nginx 日志密钥扫描 0 命中
- [x] 13 备份：手动备份 802556B 成功 + 独立库恢复演练 8 表行数逐一相等、36 表一致

## D. 部署后

- [x] 备份 cron 已安装并试跑（30 3 * * *，backup.log 记录 ok）
- [x] 回滚路径验证（镜像 tag 保留，`deploy.sh rollback 0.8.0` 实际执行成功）
- [x] 共存服务回归：MiShop 80=200 / TCM 8080=200 / TCM 443=200
- [x] 管理文档更新（PROGRESS/LOG/CONTEXT/BUG_TRACKER/DEVELOPMENT_PLAN/OVERVIEW）
- [x] 验收报告完成（DEPLOYMENT_ACCEPTANCE.md）并向用户提交

## E. DEC-076 整改部署检查（2026-12-18 登记，**待生产部署后执行，禁止未验证先打勾**）

> 本轮整改仅本地验证（vitest 98/98、后端单测全量通过见回归报告），生产仍为 DEC-070 版本；以下各项部署时逐项执行并把真实结果记入 `DEPLOYMENT_ACCEPTANCE.md` §13。

- [ ] 服务器 `.env` 配置 `BACKUP_PASSPHRASE`（openssl rand 生成，600；未配置 backup.sh 应拒绝备份——实际验证一次拒绝路径）
- [ ] 存量库手动执行 `V011__consent_and_opaque_invitation.sql` 并核对 `user_consent`/`family_invitation` 存在、版本表登记、全库 **40 表**
- [ ] 宿主 nginx 更新 `host-yaoanjian.conf`（先备份、nginx -t、reload）：`curl -I http://.../yaoanjian/` 返回 **301** → https；MiShop/TCM 回归不受影响
- [ ] 前端镜像含 `security-headers.conf`：index、/assets/ 资源、SSE 响应均带 X-Frame-Options/nosniff/Referrer-Policy/CSP（实拉响应头验证）
- [ ] 确认**未启用 HSTS**（自签名证书下禁证书例外会致站点不可用）
- [ ] 同意链路：新账号建档前须同意（服务端落库 v2.0）；撤回后健康写操作 40302；导出/注销可用且注销即删
- [ ] 家属邀请：新邀请为不透明 token；旧 JWT 邀请形态被拒；重放/撤销/过期被拒；登录 JWT typ=access 之外的 typ 被拒
- [ ] 限流：登录/注册/AI 超限返回 42901；登录 15 分钟内失败 5 次锁定（用测试账号验证，勿锁真实账号）
- [ ] VIEW 家属发起筛查被拒（EDIT 可发起）
- [ ] 备份产物为 `.sql.gz.enc`（600、目录 700）；`restore.sh` 独立库解密恢复演练通过（期望 **40 表**、行数比对）
- [ ] 探针复跑：`verify_prod_0105.mjs` / `verify_prod_0111.mjs`（https + NODE_TLS_REJECT_UNAUTHORIZED=0 仅探针）、`smoke-test.ps1`（默认 https+curl -k）、`healthcheck.sh`（http 期望 301）
- [ ] 旧 `/api/assistant/status|chat` 返回 404（已下线）
