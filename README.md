# AllergyLLM · 药物过敏风险智能筛查与安全用药平台

面向有明确药物过敏史的个人与家属，提供过敏档案管理、成分级用药风险筛查、药品信息查询、知识图谱、AI 用药问答与拍照识药的一站式平台。

**核心原则：风险等级只由规则引擎判定，大模型仅负责解释与信息整理，不参与风险结论生成。** 所有筛查结果均可追溯到具体药品成分、过敏原规则与知识来源。

<p align="center">
  <img src="docs/assets/demo.gif" alt="平台演示" width="720" />
</p>

> 本项目为演示环境，仅使用公开药品数据与测试数据，不构成医疗建议或诊断。

## 目录

- [功能特性](#功能特性)
- [系统架构](#系统架构)
- [技术栈](#技术栈)
- [界面预览](#界面预览)
- [快速开始](#快速开始)
- [配置说明](#配置说明)
- [测试](#测试)
- [生产部署](#生产部署)
- [目录结构](#目录结构)
- [文档](#文档)
- [安全与合规约定](#安全与合规约定)

## 功能特性

**用户端**

- **过敏档案**：过敏原记录（已确认 / 疑似 / 已排除）、严重程度与反应表现；支持家属共享授权、授权有效期、照护动态日志与代录。
- **成分级风险筛查**：按当前档案比对药品成分与过敏原规则，输出风险等级、命中规则与证据来源；零命中统一返回「未命中已知规则」（`NO_KNOWN_MATCH`），不误报为安全。
- **药品信息**：本地药库检索（通用名 / 商品名 / 别名）、药品详情、说明书要点、成分与辅料、药品图片。
- **知识图谱**：药品 → 成分（有效 / 辅料）→ 过敏原的交互式关系图，支持按档案模拟命中路径。
- **拍照识药与症状分析**：上传药盒照片，本地 OCR 识别候选药品，用户确认后进入药品详情或过敏原比对；服用后出现不适可描述症状，由 AI 助手按需追问并给出可能过敏原与就诊建议。
- **AI 助手**：流式问答、多轮会话、思考过程可折叠展示；单 Agent 工具调度（查档 / 查药 / 筛查 / 知识库检索 / 知识图谱 / 联网检索），数据写操作二次确认后落库。
- **用药计划与提醒**：今日待办与打卡、依从性统计、复诊摘要导出；到点提醒支持浏览器系统通知与安卓端本地通知，并可一键写入手机系统闹钟。
- **数据权利**：同意记录可撤回、个人数据导出、账号注销即删；内置用户协议与隐私政策。

**管理端**

- 总览统计、用户管理（查看用户用药记录与 AI 对话）、规则审核（引用来源须先核验）、基础数据（药品 / 成分 / 过敏原 / 知识来源）、知识治理（规则覆盖率、未覆盖成分、导入批次、来源核验看板、审计日志）。
- 外部候选药品（openFDA）默认关闭，仅管理端显式预览与导入，用户查询链路不触发外部抓取。

## 系统架构

<p align="center">
  <img src="docs/assets/architecture.svg" alt="系统架构" width="820" />
</p>

- **前端**：Vue 3 + Vite + Element Plus + ECharts，单页应用；构建为静态资源由 Nginx 托管。
- **后端**：Spring Boot 3 + Spring Security（JWT），RESTful API + SSE 流式输出；MyBatis-Plus 访问 MySQL 8。
- **检索**：进程内 BM25 倒排索引 + 向量余弦相似度，RRF 融合排序；不依赖独立向量库或缓存服务。
- **AI**：DeepSeek Chat（OpenAI 兼容接口）+ 文本向量模型 + 可选联网搜索；未配置 Key 时核心筛查功能不受影响，AI 功能按降级策略提示。
- **识药 OCR**：独立常驻容器（RapidOCR / onnxruntime），后端通过命令调用，识别原图解码后即删除。
- **部署**：Docker Compose 编排 MySQL、后端、Nginx、OCR 四个容器，MySQL 不暴露公网，Nginx 仅绑定回环地址，由宿主机 Nginx 对外提供 HTTPS。

状态机与数据流详见 [docs/architecture.md](docs/architecture.md)。

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 前端 | Vue 3、Vite、Element Plus、ECharts、Capacitor 6（安卓） |
| 后端 | Java 17、Spring Boot 3.2、Spring Security、JWT、MyBatis-Plus |
| 数据 | MySQL 8.0（utf8mb4，46 张表，版本化 SQL 迁移） |
| AI | 大语言模型对话与解释、文本向量化、混合检索（BM25 + 向量）、Agent 工具调度 |
| 测试 | JUnit 5 + Mockito、Vitest、Playwright、CI 集成冒烟 |
| 部署 | Docker Compose、Nginx、Shell 运维脚本 |

## 界面预览

| 药品查询 | 知识图谱 |
| --- | --- |
| ![药品查询](docs/assets/screenshots/02-search.png) | ![知识图谱](docs/assets/screenshots/03-knowledge-graph.png) |
| **拍照识药** | **AI 助手** |
| ![拍照识药](docs/assets/screenshots/04-scan.png) | ![AI 助手](docs/assets/screenshots/05-assistant.png) |

## 快速开始

环境要求：JDK 17、Maven 3.9+、Node.js 18+、MySQL 8.0。

### 1. 初始化数据库

```bash
mysql -uroot -p -e "CREATE DATABASE allergy_llm DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
mysql -uroot -p allergy_llm < deploy/init/01-schema.sql
for f in deploy/migrations/V*.sql; do
  mysql -uroot -p allergy_llm < "$f"
done
gunzip < deploy/seed/knowledge_data.sql.gz | mysql -uroot -p allergy_llm
```

`01-schema.sql` 为基线表结构，`deploy/migrations/V*.sql` 为增量迁移（执行记录见 `schema_migration` 表），`knowledge_data.sql.gz` 为演示用药品知识数据（不含用户数据）。

### 2. 启动后端

```bash
cd backend
# 必填：DB_PASSWORD、JWT_SECRET（至少 32 字符，缺失或过短拒绝启动）
# 可选：LLM_API_KEY（大模型）、AI_EMBEDDING_API_KEY（向量化）、WEB_SEARCH_API_KEY（联网检索）
mvn clean package -DskipTests
java -jar target/allergy-platform-0.12.5.jar
```

- 接口文档（仅开发环境）：`http://localhost:8080/swagger-ui.html`
- 健康检查：`GET http://localhost:8080/api/health`
- 未配置大模型 Key 时，规则筛查、档案管理、药品查询等核心功能可正常使用。

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev     # http://localhost:5173，/api 自动代理到 127.0.0.1:8080
```

生产构建：`VITE_BASE=/yaoanjian/ npm run build`（子路径部署时需与 Nginx 配置一致）。

### 4. 运行测试

```bash
cd backend  && mvn test           # 454 项单元测试（无需数据库与外部服务）
cd frontend && npm run test       # 138 项前端单元测试（22 个文件）
cd frontend && npm run test:e2e   # Playwright 端到端（需先启动后端与数据库）
```

详见 [docs/testing.md](docs/testing.md)。

## 配置说明

常用环境变量见 [deploy/.env.example](deploy/.env.example)，主要项：

| 变量 | 必填 | 说明 |
| --- | --- | --- |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | 是 | MySQL 连接信息 |
| `JWT_SECRET` | 是 | JWT 签名密钥，至少 32 字符 |
| `LLM_API_KEY` / `LLM_BASE_URL` / `LLM_MODEL` | 否 | 对话与解释模型（OpenAI 兼容接口） |
| `AI_EMBEDDING_API_KEY` / `AI_EMBEDDING_MODEL` | 否 | 文本向量化；留空时降级为本地哈希向量 |
| `WEB_SEARCH_API_KEY` | 否 | 联网检索增强（留空时使用基础检索源） |
| `DRUG_OCR_ENABLED` / `DRUG_OCR_COMMAND` | 否 | 拍照识药 OCR 命令与开关 |
| `EXTERNAL_DRUG_IMPORT_ENABLED` | 否 | 外部候选药品导入，默认 `false` |
| `APP_CORS_ORIGINS` | 否 | 允许的跨域来源 |

所有密钥仅通过环境变量或服务器 `.env` 注入，仓库不保存任何真实凭证。

## 测试

| 层次 | 规模 | 命令 |
| --- | --- | --- |
| 后端单元测试 | 454 项（64 个测试类） | `cd backend && mvn test` |
| 前端单元测试 | 138 项（22 个文件） | `cd frontend && npm run test` |
| 端到端测试 | Playwright 用例 | `cd frontend && npm run test:e2e` |
| CI 集成冒烟 | 注册 / 同意 / 邀请 / 限流 / 注销等流程 | `node scripts/ci_integration.mjs --base http://127.0.0.1:8080` |

CI（GitHub Actions）在每次推送到 `main` 与 Pull Request 时执行后端单测、前端单测与构建，并拉起真实 MySQL + 后端运行端到端与集成冒烟。

## 生产部署

生产形态为 Docker Compose（MySQL、后端、Nginx、OCR 四容器）：

1. 本地构建后端 jar 与前端 `dist`，上传至服务器；
2. 服务器配置 `deploy/.env`（权限 600，必填 `BACKUP_PASSPHRASE` 用于备份加密）；
3. 存量库按版本手动执行新增迁移；
4. `./deploy/scripts/deploy.sh up` 完成备份 → 构建镜像 → 滚动启动，`./deploy/scripts/deploy.sh rollback <version>` 一键回滚；
5. 每日自动备份（gzip + AES-256 加密），`restore.sh` 支持解密恢复。

完整步骤、环境变量与运维手册见 [docs/deployment.md](docs/deployment.md)。

安卓演示包使用 Capacitor 打包，构建脚本为 `scripts/build-android.ps1`，产物不入库；具体步骤见部署文档。

## 目录结构

```text
.
├── backend/                 # Spring Boot 后端（控制层 / 服务层 / 数据访问 / 领域模块）
├── frontend/                # Vue 3 前端（用户端、管理端、法务页、安卓工程）
├── deploy/                  # 部署：Compose、Dockerfile、Nginx、SQL 迁移与种子数据、运维脚本
├── docs/                    # 项目文档与素材（架构、部署、接口、测试）
├── scripts/                 # 安卓构建、CI 集成冒烟、OCR 与数据辅助脚本
├── .github/workflows/       # 持续集成
└── LICENSE / NOTICE         # 许可证与第三方数据来源声明
```

## 文档

- [架构设计](docs/architecture.md)：模块划分、数据模型、AI 链路与关键设计决策
- [接口说明](docs/api.md)：REST API 分组、鉴权方式、错误码与流式接口
- [部署运维](docs/deployment.md)：环境准备、上线、回滚、备份恢复与安卓打包
- [测试说明](docs/testing.md)：测试分层、运行方式与 CI 流程
- [第三方数据来源](NOTICE)：药品数据、模型服务与素材许可声明
- 法务正文：用户协议、隐私政策、敏感信息处理规则（`frontend/src/legal/`，线上 `/legal/*` 免登录可读）

## 安全与合规约定

- 仓库不保存任何密码、Token、API Key；`.env`、证书、日志与构建产物均不入库。
- 生产环境关闭接口文档；MySQL 不暴露公网；Nginx 仅监听回环地址；统一安全响应头。
- JWT 缺失或过短时拒绝启动；登录令牌带类型校验；家属邀请采用不透明随机令牌，库内仅存哈希，一次性、可撤销、带有效期。
- 健康数据写操作需数据主体有效同意；支持数据导出与注销；接口限流与登录失败锁定。
- 调用大模型时仅发送必要的结构化字段，不发送姓名、手机号等身份信息，不外发过敏反应描述原文；AI 对话与工具调用全量审计并定期清理。
- 备份文件加密存储，口令仅保存在服务器环境变量中。

## 许可证

代码以 [MIT License](LICENSE) 发布。药品数据与图片的原始权利归各来源所有，详见 [NOTICE](NOTICE)。
