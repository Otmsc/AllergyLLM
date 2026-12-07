# 回归记录：生产升级 0.8.0→0.10.5（DEC-052，2026-12-07）

> 执行人：Agent（真实公网实测，禁止手工改写数据）
> 环境：阿里云 ECS 101.37.241.65，`/opt/yaoanjian`，入口 `http(s)://101.37.241.65/yaoanjian/`
> 脚本：`scripts/verify_prod_0105.mjs`（凭证从 git 忽略的 `backend/.run/prod_creds_0105.json` 读取，生产账号 demo/admin，口令不入本文档）

## 1. 升级前回归（本地，真实执行）

| 项 | 结果 | 证据 |
| --- | --- | --- |
| `mvn package` | **247/247** | `backend/.run/dec052-mvn.log` |
| vitest | **53/53** | `backend/.run/dec052-vitest.log` |
| 前端生产构建（VITE_BASE=/yaoanjian/） | 通过，32.88s | `backend/.run/dec052-build.log` |
| 全仓密钥扫描（sk- 硬编码 / 博查 Key 片段） | 0 命中 | rg 全仓 |

## 2. 数据同步与迁移（服务器实测计数）

- V008 幂等应用：`ai_web_search_usage` 表、`ai_conversation.answer_source` 列、schema_version 含 V008。
- 知识快照 `knowledge_sync_0105.sql`（18 张知识表 REPLACE，6,136,009B；导入前本地/生产主键 ID 对齐预检通过）。
- 导入后计数：**ingredient=290 / docs=120 / chunks=1245 / rules_approved=78 / users=2 / profiles=1**（用户数据不变）。
- 升级前自动备份：`allergy_llm_20261207_150143.sql.gz`，906,892B，保留策略执行（`backups/backup.log`）。

## 3. BUG-048（P1）复现 → 修复 → 回归

### 3.1 现象（首轮上线检查，19 项中 11 项异常）

- 科普「常见过敏原有哪些」被 PROFILE_ALLERGY 劫持，回答「未收录通用过敏原清单」（0.8.0 行为复发）。
- Agent 响应无 `answerSource` 字段；warning 为旧格式。
- `GET /api/admin/ai/conversations` 返回 50001（后端日志实为 `NoResourceFoundException: No static resource api/admin/ai/conversations`——旧 jar 无该 Controller）。

### 3.2 取证与根因

- 容器内 `/app/app.jar`：62,915,751B，mtime Dec 3 19:17 = 0.8.0 jar。
- 服务器 `backend/target/` 同时存在 `allergy-platform-0.10.5.jar`（62,976,327B，Dec 7）与 `allergy-platform-0.8.0.jar`。
- Dockerfile `COPY target/allergy-platform-*.jar /app/app.jar`：通配符多匹配时 BuildKit 按字母序逐个复制到目标文件，`0.8.0` 字符串序在 `0.10.5` 之后，**旧 jar 最终覆盖 app.jar**；构建日志该步 DONE（非 CACHED），镜像 tag 仍命名 0.10.5。

### 3.3 复现步骤

1. 服务器 `backend/target/` 放置两个版本 jar（0.8.0 与 0.10.5）。
2. `./scripts/deploy.sh up`。
3. `docker exec yaoanjian-backend-1 ls -la /app/app.jar` → 尺寸等于旧 jar；科普/审计接口表现为 0.8.0。

### 3.4 修复

- `deploy/backend/Dockerfile`：`ARG APP_VERSION` + `COPY target/allergy-platform-${APP_VERSION}.jar /app/app.jar`（目标 jar 缺失时构建直接失败，杜绝静默错版）。
- `deploy/docker-compose.prod.yml`：backend `build.args.APP_VERSION: ${APP_VERSION:-0.8.0}`。
- `deploy/local/upload.ps1`：上传前 `rm -f` 远端旧 jar、重建 dist 目录（防旧哈希资源残留）。

### 3.5 回归

- 重建后容器内 app.jar=**62,976,327B**（Dec 7，0.10.5）。
- 重跑上线检查 **19/19 通过**（§4）；前端资源哈希 `index-SXKJJ0h5.js` 与本地构建一致。

## 4. 上线检查明细（修复后，真实公网实测）

| # | 检查项 | 结果 | 耗时 | 备注 |
| --- | --- | --- | --- | --- |
| 1 | 前端 index 200 且 base 正确 | PASS | 227ms | |
| 2 | actuator health UP | PASS | 188ms | |
| 3 | demo 登录成功 | PASS | 591ms | token 168 字符 |
| 4 | admin 登录成功 | PASS | 202ms | role=ADMIN |
| 5 | 药品查询 阿莫西林 有命中 | PASS | 277ms | total=4 |
| 6 | 药品图片 cn-101.jpg 200 | PASS | 86ms | |
| 7 | RAG 常见过敏原 命中 | PASS | 1352ms | docs=5，top1=常见过敏原总览 |
| 8 | RAG 证据来源完整 | PASS | - | sourceId/sourceName 全有 |
| 9 | 科普 answerSource=KNOWLEDGE_BASE | PASS | 3025ms | |
| 10 | 科普回答含具体过敏原 | PASS | - | |
| 11 | RISK_SCREENING 工具成功 | PASS | 1417ms | |
| 12 | 风险回答含高风险警示 | PASS | - | |
| 13 | 无绝对安全矛盾表述 | PASS | - | |
| 14 | 规则引擎筛查 HIGH/MATCHED | PASS | 281ms | profileId=1 x drugId=1 |
| 15 | 外部增强问题有回答 | PASS | 4052ms | EXTERNAL_AUGMENTED，WEB_SEARCH SUCCESS |
| 16 | SSE 流式事件完整 | PASS | 2718ms | 156 事件，8348B，含 event:done |
| 17 | admin 对话审计可查 | PASS | 239ms | total=14 |
| 18 | 普通用户访问审计被拒绝 | PASS | 114ms | code=40301 |
| 19 | 未登录访问档案 401 | PASS | 72ms | |

另：HTTPS（自签名 IP 证书，curl -k）200，0.22s；三容器 healthy（mysql 8.0.34 / backend 0.10.5 / nginx 0.10.5）；磁盘 27%、内存 available 965MB。测试会话（conversationId 11/12/13）已删除。

## 5. 结论与残余

- **19/19 通过，P0=0**；BUG-048 已修复并回归；生产=本地=0.10.5。
- 未覆盖：生产并发压测（k6 数据为开发机）、真实停机窗口 SSE 断连、浏览器人工实测。
- 已知限制承接：自签名 IP 证书无域名、备份同盘无异地、DeepSeek Key 复用开发 Key、本地哈希嵌入（语义脚本待 Key）、OCR 待 Python 3.10–3.12。

## 6. 追加回归：公网白屏修复（BUG-049 / DEC-053，2026-12-07 下午）

### 6.1 缺陷与取证

- 用户报公网 `http://101.37.241.65/yaoanjian/` 看不到界面。本机 curl：index **200**（1453B），`assets/index-SXKJJ0h5.js` / `index-xqLVvUcB.css` **403**（153B nginx 错误页）→ 白屏。
- 服务器取证：宿主与容器内 `assets` 目录均 **drwx------(700)**；容器 nginx worker 为 nginx(uid 101)；error.log `open() "/usr/share/nginx/html/assets/..." failed (13: Permission denied)`。
- 根因：Windows `scp -r` 保留本地目录权限（700），Dockerfile `COPY dist` 原样烤进镜像。index.html 在 755 根目录故可读。
- 验证盲区：§4 首轮 19/19 仅比对 index 内资源哈希字符串，未实拉 asset 内容。

### 6.2 复现步骤

1. 本地构建 dist（Windows 下 assets 目录可能为 700）。
2. `scp -r frontend/dist/*` 上传（保留权限）→ `docker compose build nginx`。
3. `curl http://127.0.0.1:8090/assets/index-*.js` → **403**，error.log Permission denied。

### 6.3 修复

- `deploy/frontend/Dockerfile`：COPY 后 `RUN chmod -R a+rX /usr/share/nginx/html`（根治）。
- `deploy/local/upload.ps1`：scp 后 `ssh $Server "chmod -R a+rX /opt/yaoanjian/frontend/dist"`（双保险）。
- 服务器：宿主 dist chmod → 上传新 Dockerfile → `docker compose -f docker-compose.prod.yml build nginx && up -d nginx`。仅 nginx 重建，backend/mysql/用户数据未动。

### 6.4 回归结果（真实公网实测）

| # | 检查项 | 结果 | 证据 |
| --- | --- | --- | --- |
| 1 | 容器 index / JS / CSS | PASS | 127.0.0.1:8090 全 200，content-type 正确 |
| 2 | 宿主反代 JS / CSS | PASS | 127.0.0.1/yaoanjian/assets/* 全 200 |
| 3 | 公网 index | PASS | 200 |
| 4 | 公网 JS 实拉 | PASS | 200 application/javascript，1,222,940B |
| 5 | 公网 CSS 实拉 | PASS | 200 text/css，388,494B |
| 6 | verify_prod_0105.mjs 复检 | PASS | **21/21**（原 19 项 + 静态资源实拉 2 项；科普 KNOWLEDGE_BASE、风险 HIGH/MATCHED、WEB_SEARCH SUCCESS、SSE 170 事件、审计/40301/401 全过），测试会话 15/16/17 已清理 |

- 脚本增强：`scripts/verify_prod_0105.mjs` 解析 index 引用的 `assets/*.js|css` 逐个实拉，断言 200 且 >1000B，堵住「只查哈希」盲区。
- 三容器状态：nginx 重建后 healthy，backend Up（healthy）、mysql Up 3 days（healthy）。
- 残余：浏览器端建议 Ctrl+F5 强刷排除旧 403 缓存；未做真实浏览器人工实测（curl + 断言覆盖资源可达性）。
