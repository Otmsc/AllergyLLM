# AllergyLLM · 药物过敏风险智能筛查与安全用药平台

基于大模型与过敏原知识库的药物过敏风险智能筛查与安全用药平台（线上名「药安鉴」）。面向具有明确药物过敏史的个人及其家属，提供个人过敏档案管理、家属共享、药品信息查询、成分级过敏风险筛查、AI 辅助解释与智能用药问答。

> **定位声明：本项目为演示环境，仅使用测试数据，不构成医疗服务。** 线上 HTTPS 为自签名 IP 证书（无域名，非可信 CA）；HTTP 入口对 `/yaoanjian/` 路径 301 强跳 HTTPS（DEC-076）。

**当前状态：后端 0.11.1；2026-12-18 完成外部评审 P0/P1 整改（DEC-076，本地验证通过，尚未部署生产）；生产仍为 2026-12-10 DEC-070 部署验收版本（21/21+10/10）。** 个人独立开发的全栈 + AI 应用项目（Vue 3 + Spring Boot 3 + MySQL + 混合 RAG/Agent），已云服务器部署，覆盖「设计 → 开发 → 测试 → 部署 → 运维」全流程（AI 编程助手辅助实现，已披露）。

## 核心原则

- 风险判定由**规则引擎**完成，大模型只负责辅助解释与信息整理，**不参与风险等级判定**。
- 筛查结果必须可追溯到具体药品成分、过敏原规则与知识来源。
- 未命中已知规则不等于安全；数据缺失需明确提示。零命中一律映射「未命中已知规则」（NO_KNOWN_MATCH），不输出「已发现明确匹配」（DEC-076）。
- 大模型请求只发送必要的结构化字段（过敏原标准名、严重程度码、记录状态等），不发送姓名、手机号等身份信息，也不发送过敏反应描述/备注原文（DEC-076 外发最小化）。
- 健康数据写操作（建档/过敏与用药记录增改）须数据主体（档案所有者）的有效服务端同意（v2.0，可撤回，错误码 40302，DEC-076）。

## 功能总览

**用户端（10 个业务页面 + 法务页 `/legal/*`）**

- 注册 / 登录（JWT，登录令牌带 `typ=access`）、知情同意（服务端 `user_consent`，可撤回）、健康档案与过敏记录管理
- 用药记录与不良反应记录、家属邀请（不透明一次性随机 token，可撤销/过期 7–28 天）与档案共享授权
- 本人数据导出（`GET /api/users/me/export`）与账号注销（`DELETE /api/users/me`，健康数据立即删除、账号匿名化停用）；用户协议 / 隐私政策 / 敏感信息处理规则三份法务正文（`frontend/src/legal/`，免登录可读）
- 药品搜索 / 详情 / 常用药、成分级过敏风险筛查（规则引擎，结果可溯源；发起筛查要求 EDIT 权限，VIEW 只读）
- AI 助手「小医仙」：SSE 流式问答、多轮会话、单 Agent 工具调度（查档案 / 查药品 / 筛查 / RAG 检索 / 知识图谱 / 联网搜索）、筛查报告 AI 解释；确认写入为整句白名单 + 紧邻草稿 + 30 分钟 TTL + CAS 防并发双写（DEC-076）
- 旧版 `/api/assistant/status|chat` 接口已下线删除（DEC-076），当前 UI 统一走 `/api/ai/*`

**管理端（7 个页面）**

- 总览统计、用户管理、药品管理、基础数据（成分 / 过敏原）维护
- 规则审核、用药审计、AI 对话审计与 token / 成本统计

**AI 技术要点**

- 混合 RAG：BM25 + 向量（bge-m3 1024 维）RRF 融合，进程内检索，无独立向量服务；150 条金标 × 3 通道消融实验（见 [AI_RAG_EVALUATION_V3.md](docs/ai-assistant/AI_RAG_EVALUATION_V3.md)）

![RAG 消融实验通过率](docs/ai-assistant/rag-ablation-chart.svg)
- 单 Agent 工具调度：工具调用审计、高风险写操作二次确认（整句精确匹配 + 紧邻性 + TTL + CAS 认领）、轮次 / 超时限制
- CRAG 联网检索（博查）+ 配额限流；忠实度双轨评测 36/36 通过（DEC-069 run2；F-03 归因已更正为引擎映射缺陷，DEC-076 已修，改阴性用例待复跑）
- LLM 用量与成本落库（`ai_llm_usage`），审计日志定时清理；接口限流（登录 20 次/分/IP、注册 5 次/时/IP、AI 60 次/分/IP + 100 次/日/用户 + 2000 次/日全局费用熔断，进程内单实例口径，DEC-076）

## 技术栈

| 分类 | 技术 |
| --- | --- |
| 前端 | Vue 3 + Vite + Element Plus + ECharts（vitest 单测 + Playwright E2E） |
| 后端 | Java 17 + Spring Boot 3.2.5 + Spring Security / JWT |
| 持久层 | MyBatis-Plus 3.5.7 + MySQL 8.0（utf8mb4，40 张表，V002–V011 版本化迁移） |
| AI | DeepSeek Chat（OpenAI 兼容接口）+ SiliconFlow bge-m3 Embedding + 博查联网搜索 |
| 接口 | RESTful API + SpringDoc OpenAPI（Swagger UI） |
| 部署 | Docker Compose（MySQL / 后端 / Nginx 三容器）+ 云服务器宿主 Nginx 反代 |

## 系统架构

![系统架构总览](docs/design/architecture-page1-overview.png)

- 三容器部署：MySQL（仅内部网络，不暴露公网）→ Spring Boot 后端 → Nginx（前端静态资源 + `/api` 反代，仅绑定 127.0.0.1:8090，由宿主 Nginx 以 `/yaoanjian/` 子路径对外提供 HTTPS；HTTP 入口对该路径 301 强跳 HTTPS，HTTPS 为自签名 IP 证书、非可信 CA，暂不启用 HSTS）。
- RAG 检索为 Java 进程内 BM25 倒排索引 + 库内向量余弦相似度，RRF 融合排序；无 Redis、无独立向量数据库。
- 全库 ER 图：[ER_DIAGRAM.drawio](docs/design/ER_DIAGRAM.drawio) **9 个物理页 / 40 实体 / 410 属性**（逻辑第 1–8 页，总览为第 4 页，第 8 页=同意与邀请；DEC-076 重生成，避障路由 11 条零穿框）。
- 模块划分详见 [architecture-page2-modules.png](docs/design/architecture-page2-modules.png)，AI 子系统详见 [AI 助手架构文档](docs/ai-assistant/AI_ASSISTANT_ARCHITECTURE.md)。

## 界面截图

| 筛查结果（可溯源） | AI 助手回答 |
| --- | --- |
| ![筛查结果](docs/interface-design/screenshots/v3/user-result.png) | ![AI 助手](docs/interface-design/screenshots/v3/assistant-answer.png) |

| 药品搜索 | 管理端总览 |
| --- | --- |
| ![药品搜索](docs/interface-design/screenshots/v3/user-search.png) | ![管理端总览](docs/interface-design/screenshots/v3/admin-overview.png) |

更多截图见 [docs/interface-design/screenshots/v3/](docs/interface-design/screenshots/v3/)。

## 目录结构

```text
.
├── backend/                  # Spring Boot 后端（27 个 Controller，0.11.1）
├── frontend/                 # Vue 3 前端（用户端 10 业务视图 + 法务页 /legal/* + 管理端 7 页面）
├── deploy/                   # 生产部署：compose、迁移、种子数据、运维脚本
├── docs/
│   ├── design/               # 数据库 DDL、ER 图、架构图、UML、接口契约
│   ├── deployment/           # 部署指南 / 清单 / 验收 / 服务器运维
│   ├── testing/              # 测试报告（单测 / E2E / k6 压测 / 浸泡 / 回归）
│   ├── ai-assistant/         # AI 子系统设计与评测（RAG / Agent / CRAG）
│   ├── career/               # 简历描述、面试问答、技术面试 100 问
│   └── project-management/   # 概览 / 进度 / 日志 / 上下文 / 计划 / BUG 跟踪
├── scripts/                  # 数据富化、评测、压测、验收脚本
├── 选题.txt                        # 项目前期调研资料（需求与范围说明）
├── 个人竞品分析与功能需求报告.pdf    # 项目前期调研资料（竞品分析）
├── 可行性分析报告.pdf               # 项目前期调研资料（可行性分析）
└── 数据库设计说明书.pdf             # 项目前期调研资料（数据库设计）
```

## 快速开始（本地开发）

环境要求：JDK 17、Maven 3.9+、Node.js 18+、MySQL 8.0。

### 1. 初始化数据库（40 张表 + 正式知识数据）

```bash
mysql -u root -p < docs/design/schema.sql                 # 基线 20 张表
for f in deploy/migrations/V*.sql; do                     # V002–V011 迁移，追加 20 张表
  mysql -u root -p allergy_llm < "$f"
done
gunzip < deploy/seed/knowledge_data.sql.gz | mysql -u root -p allergy_llm   # 知识种子数据（不含用户数据）
```

> 存量库升级须**手动执行 V011**（`V011__consent_and_opaque_invitation.sql`，新增 `user_consent`、`family_invitation` 两表）；`02-migrations.sh` 仅空库首次初始化自动执行。

### 2. 启动后端

```bash
cd backend
# 必填环境变量：DB_PASSWORD、JWT_SECRET（至少 32 字符）
# 可选（AI 功能）：LLM_API_KEY（DeepSeek）、AI_EMBEDDING_API_KEY（SiliconFlow）、WEB_SEARCH_API_KEY（博查）
mvn clean package
java -jar target/allergy-platform-0.11.1.jar
```

- 接口文档：`http://localhost:8080/swagger-ui.html`
- 健康检查：`GET http://localhost:8080/actuator/health`
- 未配置 LLM Key 时规则筛查等核心功能可用，AI 问答按降级策略提示。

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173，/api 自动代理到 127.0.0.1:8080
```

生产构建（子路径部署时）：`VITE_BASE=/yaoanjian/ npm run build`。

### 4. 运行测试

```bash
cd backend  && mvn test          # 后端单测全量通过（DEC-076 总数见回归报告）
cd frontend && npm run test      # vitest 98 个（16 文件）
cd frontend && npm run test:e2e  # Playwright E2E 20 个（含同意断言；2026-12-18 本地隔离栈复跑 20/20 通过，见回归报告；需先起隔离测试栈，见 scripts/teststack/）
```

## 生产部署

生产形态为云服务器 Docker Compose（MySQL + 后端 + Nginx 三容器），完整流程见 **[部署指南](docs/deployment/DEPLOYMENT_GUIDE.md)**：

1. 本地构建：`mvn clean package` + `VITE_BASE=/yaoanjian/ npm run build`，经 `deploy/local/upload.ps1` 上传产物。
2. 服务器配置 `deploy/.env`（参考 [.env.example](deploy/.env.example)，密钥 `openssl rand` 生成，权限 600；**须配置 `BACKUP_PASSPHRASE`，未配置时 backup.sh 拒绝备份**）。
3. 存量库手动执行新迁移（当前为 V011）；宿主 nginx 按部署指南接入 301 跳转与 `security-headers.conf` snippet。
4. `./deploy/scripts/deploy.sh up`：自动预备份 → 构建镜像 → 滚动启动；`deploy.sh rollback <version>` 一键回滚。
5. 首次部署后执行 RAG reindex 与 [部署清单](docs/deployment/DEPLOYMENT_CHECKLIST.md) 验收；每日 3:30 自动备份（`backup.sh` gzip 后 AES-256-CBC 加密，仅存 `.sql.gz.enc`；`restore.sh` 支持解密与旧 `.gz` 兼容）。

## 质量与测试证据

| 项目 | 结果 | 报告 |
| --- | --- | --- |
| 后端单测 | DEC-069 基线 337/337；DEC-076 **356/356** | [DEC-069 质量回归](docs/testing/regression-2026-12-10-dec069-quality.md)、[DEC-076 回归](docs/testing/regression-2026-12-18-dec076.md) |
| 前端单测 / E2E | vitest 98/98（16 文件）；Playwright 20 个（含同意断言，2026-12-18 本地隔离栈复跑 20/20 通过，见回归报告） | [E2E 回归](docs/testing/E2E_REGRESSION_20261208.md) |
| k6 高并发压测 | 100 VU 阶梯，23539 请求 0 失败，断言 100% | [压测报告](docs/testing/LOADTEST_STRESS_20261208.md) |
| 60 分钟浸泡 | 1551 请求 0 失败，RSS 无泄漏趋势 | [浸泡报告](docs/testing/LOADTEST_SOAK_20261208.md) |
| RAG 消融评测 | 150 条金标 × BM25 / 向量 / 混合 9 组矩阵 | [RAG 评测 V3](docs/ai-assistant/AI_RAG_EVALUATION_V3.md) |
| 忠实度评测 | 36/36 通过，hardFail 0（DEC-069 run2；F-03 改阴性用例待复跑） | 同上 §7/§8.4 |
| 生产验收 | 公网冒烟 21/21 + 管理端 10/10（DEC-070 版本；DEC-076 待部署后验收） | [部署验收](docs/deployment/DEPLOYMENT_ACCEPTANCE.md) |

## 文档入口

- 文档总索引：[DOCUMENT_INDEX.md](docs/DOCUMENT_INDEX.md)
- 学习指南（源码对照）：[LEARNING_GUIDE.md](docs/LEARNING_GUIDE.md)
- 项目总体认知：[PROJECT_OVERVIEW.md](docs/project-management/PROJECT_OVERVIEW.md)
- 进度与验收：[PROJECT_PROGRESS.md](docs/project-management/PROJECT_PROGRESS.md)
- 问题与决策记录：[DEVELOPMENT_LOG.md](docs/project-management/DEVELOPMENT_LOG.md)
- 当前断点与交接：[CURRENT_CONTEXT.md](docs/project-management/CURRENT_CONTEXT.md)
- 部署指南：[DEPLOYMENT_GUIDE.md](docs/deployment/DEPLOYMENT_GUIDE.md)
- 法务正文（用户协议 / 隐私政策 / 敏感信息处理规则）：[frontend/src/legal/](frontend/src/legal/)（线上 `/legal/*` 免登录可读）
- DEC-076 外部评审整改回归报告：[regression-2026-12-18-dec076.md](docs/testing/regression-2026-12-18-dec076.md)
- 面试问答 / 项目深挖：[docs/career/](docs/career/)（含 [技术难点与解决路径](docs/career/TECHNICAL_CHALLENGES.md)）

## 安全约定

- 仓库不保存任何密码、Token、API Key；`.env`、证书、日志、构建产物均不提交。
- 生产环境关闭 Swagger / api-docs；MySQL 不暴露公网；Nginx 容器仅绑定回环地址；安全响应头经 `security-headers.conf` snippet 在 server 与自带 `add_header` 的 location 显式 include（DEC-076）。
- JWT 密钥缺失或过短时后端拒绝启动；登录 JWT 带 `typ=access`，其他 typ 一律拒绝；家属邀请为不透明随机 token（库内仅存 SHA-256 哈希，一次性、可撤销、7–28 天过期）。
- LLM 请求不携带身份信息，也不外发过敏反应描述/备注原文；AI 对话与工具调用全量审计（保留 90 天）。
- 健康写操作强校验数据主体有效同意（40302）；支持本人数据导出与注销即删；接口限流与登录失败锁定（15 分钟内失败 5 次，错误码 42901）。
- 备份 gzip 后 AES-256-CBC（pbkdf2，200000 轮）加密，口令仅服务器 `.env`；已知限制：备份同盘无异地、限流为进程内单实例口径、自签名证书下不启用 HSTS（待域名 + 可信 CA）。