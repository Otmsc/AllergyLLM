# AllergyLLM · 药物过敏风险智能筛查与安全用药平台

基于大模型与过敏原知识库的药物过敏风险智能筛查与安全用药平台（线上名「药安鉴」）。面向具有明确药物过敏史的个人及其家属，提供个人过敏档案管理、家属共享、药品信息查询、成分级过敏风险筛查、AI 辅助解释与智能用药问答。

**当前状态：后端 0.11.1，已完成云服务器生产部署与验收（2026-12-10，DEC-070），核心功能阶段全部完成。** 起源于大学软件工程课程设计，现已演进为覆盖「设计 → 开发 → 测试 → 部署 → 运维」全流程的完整全栈 + AI 应用项目。

## 核心原则

- 风险判定由**规则引擎**完成，大模型只负责辅助解释与信息整理，**不参与风险等级判定**。
- 筛查结果必须可追溯到具体药品成分、过敏原规则与知识来源。
- 未命中已知规则不等于安全；数据缺失需明确提示。
- 大模型请求只发送必要的筛查结果字段，不发送姓名、手机号等身份信息。

## 功能总览

**用户端（10 个页面）**

- 注册 / 登录（JWT）、知情同意、健康档案与过敏记录管理
- 用药记录与不良反应记录、家属邀请与档案共享授权
- 药品搜索 / 详情 / 常用药、成分级过敏风险筛查（规则引擎，结果可溯源）
- AI 助手「小医仙」：SSE 流式问答、多轮会话、单 Agent 工具调度（查档案 / 查药品 / 筛查 / RAG 检索 / 知识图谱 / 联网搜索）、筛查报告 AI 解释

**管理端（7 个页面）**

- 总览统计、用户管理、药品管理、基础数据（成分 / 过敏原）维护
- 规则审核、用药审计、AI 对话审计与 token / 成本统计

**AI 技术要点**

- 混合 RAG：BM25 + 向量（bge-m3 1024 维）RRF 融合，进程内检索，无独立向量服务；150 条金标 × 3 通道消融实验（见 [AI_RAG_EVALUATION_V3.md](docs/ai-assistant/AI_RAG_EVALUATION_V3.md)）

![RAG 消融实验通过率](docs/ai-assistant/rag-ablation-chart.svg)
- 单 Agent 工具调度：工具调用审计、高风险写操作二次确认、轮次 / 超时限制
- CRAG 联网检索（博查）+ 配额限流；忠实度双轨评测 36/36 通过
- LLM 用量与成本落库（`ai_llm_usage`），审计日志定时清理

## 技术栈

| 分类 | 技术 |
| --- | --- |
| 前端 | Vue 3 + Vite + Element Plus + ECharts（vitest 单测 + Playwright E2E） |
| 后端 | Java 17 + Spring Boot 3.2.5 + Spring Security / JWT |
| 持久层 | MyBatis-Plus 3.5.7 + MySQL 8.0（utf8mb4，38 张表，V002–V010 版本化迁移） |
| AI | DeepSeek Chat（OpenAI 兼容接口）+ SiliconFlow bge-m3 Embedding + 博查联网搜索 |
| 接口 | RESTful API + SpringDoc OpenAPI（Swagger UI） |
| 部署 | Docker Compose（MySQL / 后端 / Nginx 三容器）+ 云服务器宿主 Nginx 反代 |

## 系统架构

![系统架构总览](docs/design/architecture-page1-overview.png)

- 三容器部署：MySQL（仅内部网络，不暴露公网）→ Spring Boot 后端 → Nginx（前端静态资源 + `/api` 反代，仅绑定 127.0.0.1:8090，由宿主 Nginx 以 `/yaoanjian/` 子路径对外提供 HTTPS）。
- RAG 检索为 Java 进程内 BM25 倒排索引 + 库内向量余弦相似度，RRF 融合排序；无 Redis、无独立向量数据库。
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
├── frontend/                 # Vue 3 前端（用户端 10 视图 + 管理端 7 页面）
├── deploy/                   # 生产部署：compose、迁移、种子数据、运维脚本
├── docs/
│   ├── design/               # 数据库 DDL、ER 图、架构图、UML、接口契约
│   ├── deployment/           # 部署指南 / 清单 / 验收 / 服务器运维
│   ├── testing/              # 测试报告（单测 / E2E / k6 压测 / 浸泡 / 回归）
│   ├── ai-assistant/         # AI 子系统设计与评测（RAG / Agent / CRAG）
│   ├── career/               # 简历描述、面试问答、答辩 100 问
│   └── project-management/   # 概览 / 进度 / 日志 / 上下文 / 计划 / BUG 跟踪
├── scripts/                  # 数据富化、评测、压测、验收脚本
├── 选题.txt
├── 个人竞品分析与功能需求报告.pdf
├── 可行性分析报告.pdf
└── 数据库设计说明书.pdf
```

## 快速开始（本地开发）

环境要求：JDK 17、Maven 3.9+、Node.js 18+、MySQL 8.0。

### 1. 初始化数据库（38 张表 + 正式知识数据）

```bash
mysql -u root -p < docs/design/schema.sql                 # 基线 20 张表
for f in deploy/migrations/V*.sql; do                     # V002–V010 迁移，追加 18 张表
  mysql -u root -p allergy_llm < "$f"
done
gunzip < deploy/seed/knowledge_data.sql.gz | mysql -u root -p allergy_llm   # 知识种子数据（不含用户数据）
```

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
cd backend  && mvn test          # 后端单测 337 个
cd frontend && npm run test      # vitest 82 个
cd frontend && npm run test:e2e  # Playwright E2E 20 个（需先起隔离测试栈，见 scripts/teststack/）
```

## 生产部署

生产形态为云服务器 Docker Compose（MySQL + 后端 + Nginx 三容器），完整流程见 **[部署指南](docs/deployment/DEPLOYMENT_GUIDE.md)**：

1. 本地构建：`mvn clean package` + `VITE_BASE=/yaoanjian/ npm run build`，经 `deploy/local/upload.ps1` 上传产物。
2. 服务器配置 `deploy/.env`（参考 [.env.example](deploy/.env.example)，密钥 `openssl rand` 生成，权限 600）。
3. `./deploy/scripts/deploy.sh up`：自动预备份 → 构建镜像 → 滚动启动；`deploy.sh rollback <version>` 一键回滚。
4. 首次部署后执行 RAG reindex 与 [部署清单](docs/deployment/DEPLOYMENT_CHECKLIST.md) 验收；每日 3:30 自动备份（`backup.sh` / `restore.sh`）。

## 质量与测试证据

| 项目 | 结果 | 报告 |
| --- | --- | --- |
| 后端单测 | 337/337 通过 | [DEC-069 质量回归](docs/testing/regression-2026-12-10-dec069-quality.md) |
| 前端单测 / E2E | vitest 82/82；Playwright 20/20 | [E2E 回归](docs/testing/E2E_REGRESSION_20261208.md) |
| k6 高并发压测 | 100 VU 阶梯，23539 请求 0 失败，断言 100% | [压测报告](docs/testing/LOADTEST_STRESS_20261208.md) |
| 60 分钟浸泡 | 1551 请求 0 失败，RSS 无泄漏趋势 | [浸泡报告](docs/testing/LOADTEST_SOAK_20261208.md) |
| RAG 消融评测 | 150 条金标 × BM25 / 向量 / 混合 9 组矩阵 | [RAG 评测 V3](docs/ai-assistant/AI_RAG_EVALUATION_V3.md) |
| 忠实度评测 | 36/36 通过，hardFail 0 | 同上 §7 |
| 生产验收 | 公网冒烟 21/21 + 管理端 10/10 | [部署验收](docs/deployment/DEPLOYMENT_ACCEPTANCE.md) |

## 文档入口

- 文档总索引：[DOCUMENT_INDEX.md](docs/DOCUMENT_INDEX.md)
- 学习指南（源码对照）：[LEARNING_GUIDE.md](docs/LEARNING_GUIDE.md)
- 项目总体认知：[PROJECT_OVERVIEW.md](docs/project-management/PROJECT_OVERVIEW.md)
- 进度与验收：[PROJECT_PROGRESS.md](docs/project-management/PROJECT_PROGRESS.md)
- 问题与决策记录：[DEVELOPMENT_LOG.md](docs/project-management/DEVELOPMENT_LOG.md)
- 当前断点与交接：[CURRENT_CONTEXT.md](docs/project-management/CURRENT_CONTEXT.md)
- 部署指南：[DEPLOYMENT_GUIDE.md](docs/deployment/DEPLOYMENT_GUIDE.md)
- 面试问答 / 答辩：[docs/career/](docs/career/)（含 [技术难点与解决路径](docs/career/TECHNICAL_CHALLENGES.md)）

## 安全约定

- 仓库不保存任何密码、Token、API Key；`.env`、证书、日志、构建产物均不提交。
- 生产环境关闭 Swagger / api-docs；MySQL 不暴露公网；Nginx 容器仅绑定回环地址。
- JWT 密钥缺失或过短时后端拒绝启动；LLM 请求不携带身份信息；AI 对话与工具调用全量审计。