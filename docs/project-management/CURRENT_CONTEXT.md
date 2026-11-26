# 当前开发上下文（Agent 接力交接）

> 最后更新：2026-11-26
> 性质：项目实时快照，不是开发日志的复制品。保持简短、准确、最新
> 使用方式：接手项目时按第 G 节顺序阅读；若本文与代码冲突，以代码与可验证结果为准，并同步修正本文

## A. 项目基本信息

| 项 | 内容 |
| --- | --- |
| 项目名称 | 基于大模型与过敏原知识库的药物过敏风险智能筛查与安全用药平台 |
| 项目根目录 | `c:\Users\tom\Desktop\软件工程课程设计` |
| 代码仓库 | 已初始化，分支 `feature/stage-2-backend` → `feature/stage-3-engine` → `feature/stage-4-frontend` 依次叠加，均未推送 |
| 技术栈 | Vue 3 + Vite + Element Plus / Java 17 + Spring Boot 3 / MyBatis-Plus / MySQL 8.0 / RESTful + Swagger |
| 开发工具 | TRAE CN（后续可能切换其他 Agent 工具） |
| 管理文档 | `docs/project-management/` 下四份管理文档 + `DEVELOPMENT_PLAN.md`（阶段 0-9 安排） |
| 原始资料 | 工作区根目录 5 份：`选题.txt`、竞品与功能需求报告 PDF、可行性报告 PDF、数据库设计说明书 PDF、AI 助手形象 PNG |

关键约束：不得擅自更换技术栈；规则引擎负责风险判定，大模型仅解释；不得把"未匹配"表述为"安全"；不改动既定数据库设计；不覆盖用户未提交的修改。

## B. 当前开发阶段

- **阶段**：阶段 0、1 已验收并推送（`v0.1.0`）；**阶段 2 已完成待验收；阶段 3（规则引擎）与阶段 4（前端主流程）已完成，等待验收**；阶段 5 起未开始。
- **当前阶段名称**：阶段 3 知识库查询与规则引擎、阶段 4 前端用户端主流程（已交付，未验收）。
- **阶段目标**：打通"选档案 → 查药品 → 读成分 → 匹配 APPROVED 规则 → 生成可追溯筛查记录"的后端链路，并提供可浏览的 Vue 前端完成同一闭环。
- **完成比例**：阶段 3、4 交付物已完成并通过本地验证（17 个单测、18 项接口冒烟、4 类页面浏览器实测）；整体实现进度约 55%-60%（无量化基线，属估算）。
- **已完成**：Spring Boot 3.2.5 后端（认证、档案、过敏记录、药品知识库、规则引擎、筛查落库、Swagger、CORS）；Vue 3 + Vite + Element Plus 前端 10 个页面（登录注册、首页、档案列表/详情、药品查询/详情、发起筛查、筛查结果、筛查记录、AI 助手）；单元测试 17/17；接口冒烟 41 项（阶段 2 的 23 项 + 阶段 3 的 18 项）；浏览器实测通过。
- **未完成**：AI 辅助解释、管理端（知识库审核/用户与统计）、用药与反应记录、家属绑定交互、系统测试、部署、答辩材料。

## C. 最近一次开发记录

- **日期**：2026-11-26
- **本次任务**：完成阶段 3（知识库查询 + 规则引擎 + 筛查落库）与阶段 4（Vue 前端用户端主流程）
- **新增文件**：后端知识库/筛查实体与 Mapper、`DrugService`/`DrugController`、`ScreeningService`/`ScreeningController`、`PageView`、`MybatisPlusConfig`、`CorsConfig`、`ScreeningServiceTest`；前端 `frontend/` 整套工程（`package.json`、`vite.config.js`、10 个页面与公共模块）
- **删除文件**：无
- **修改文件**：`backend/pom.xml`（版本 0.3.0）、`PROJECT_PROGRESS.md`、`CURRENT_CONTEXT.md`
- **数据库结构变化**：无（复用已有 20 表）；冒烟与演示新增 `s3a_*`、`s3b_*`、`ui_demo_1126` 账号及其档案、过敏记录、筛查记录，**尚未清理**（清理需用户授权）
- **接口变化**：新增 5 个接口——`GET /api/drugs`、`GET /api/drugs/{id}`、`POST /api/screenings`、`GET /api/screenings`、`GET /api/screenings/{id}`
- **关键技术决策**：规则引擎只读取 `review_status='APPROVED'` 的规则，风险取命中最高级，无命中输出 `UNKNOWN`（不输出"安全"）；药品先精确匹配再模糊匹配，多候选返回 `AMBIGUOUS` + 候选列表；明细写入成分/过敏原/依据/来源快照；前端开发期经 Vite 代理 `/api` 访问后端，后端同时放行 `localhost:5173` 与 `127.0.0.1:5173` 的 CORS
- **验证结果**：`mvn test` 17/17 通过；阶段 3 接口冒烟 18/18 通过；浏览器实测登录、HIGH 风险筛查结果、药品详情、档案过敏记录四类页面通过
- **版本库状态**：成果分别提交在 `feature/stage-3-engine`、`feature/stage-4-frontend` 分支，**未推送、未合并**（等待验收）

## D. 当前系统状态

| 项 | 状态 |
| --- | --- |
| 前端工程可启动 | 是：`cd frontend && npm run dev`，默认 http://localhost:5173（依赖已安装） |
| 后端工程可启动 | 是：`java -jar backend/target/allergy-platform-0.3.0.jar`，需环境变量 `DB_PASSWORD`、`JWT_SECRET`（≥32 字符） |
| 数据库可连接 | 是：本机 MySQL 8.0.34（utf8mb4 / utf8mb4_0900_ai_ci），库 `allergy_llm` 已建；开发期使用 root，密码不写入任何文件 |
| 已实现功能 | 注册、登录、JWT 鉴权、当前用户；档案列表/创建/详情/更新/停用；过敏记录 CRUD；过敏原列表；药品关键词搜索与详情（成分+来源）；规则引擎筛查（HIGH/MEDIUM/LOW/UNKNOWN、NOT_FOUND/AMBIGUOUS/INCOMPLETE）；筛查历史与明细快照；统一错误结构；Swagger UI；CORS |
| 已验证功能 | 单元测试 17/17 通过；阶段 2 冒烟 23/23、阶段 3 冒烟 18/18 通过；浏览器实测登录/筛查 HIGH/药品详情/档案过敏记录通过；未登录 401、越权筛查 403 |
| 已知 Bug | 样例账号 `alice/bob/admin` 的密码哈希是占位值，无法登录（预期行为，非缺陷）；同名药品歧义分支仅单测覆盖（样例库无同名药） |
| 遗留数据 | 冒烟与演示生成 `smoke_a_*`、`smoke_b_*`、`s3a_*`、`s3b_*`、`ui_demo_1126` 账号及关联档案、过敏记录、筛查记录，尚未清理 |
| 依赖服务 | JDK 17（`C:\Users\tom\.jdks\ms-17.0.19`）、Maven 3.9.9、MySQL 8.0.34、Node.js 24.16.0 / npm 11.13.0；大模型 API 尚未配置 |

核心闭环已可运行（登录 → 建档 → 过敏记录 → 药品查询 → 筛查 → 结果），但管理端、AI 解释与部署未完成，不能视为可交付系统。

## E. 当前任务断点

- 上一个 Agent 完成到：阶段 3（规则引擎）与阶段 4（前端主流程）全部交付物已完成并通过本地验证，分别提交在 `feature/stage-3-engine`、`feature/stage-4-frontend`（均未推送）。
- 尚未完成：阶段 2/3/4 的用户验收；阶段 5 起的 AI、家属绑定与后续阶段。
- 当前卡点：**等待验收**。验收通过后才推送特性分支、合并 `develop`、按阶段打标签（阶段 2 对应 `v0.2.0`、阶段 3/4 对应 `v0.3.0`）。
- **已确认，无需再问**：D3/D9 家属绑定（F09）纳入平台范围、D8 AI 建议范围以选题为准（见 `PROJECT_OVERVIEW.md` 12.1）；仓库为 `AllergyLLM.git`；凭证由 Windows 凭据管理器加密保存；本地数据库 `allergy_llm` 已建；每阶段完成后必须等待用户验收。
- 仍需人工确认（详见 `PROJECT_OVERVIEW.md` 第 12.1 节）：
  1. 仓库地址已确认（`AllergyLLM.git`，空仓库）；推送凭证已由 Git Credential Manager 加密存储并通过 API 验证（200），**无需明文保存**。
  2. D2 文档时序差异下以哪份为范围基准（建议以选题 + 功能清单综合）。
  3. D4 Docker 是否列入交付物。
  4. D5 管理端"用户管理""数据统计"的具体功能与统计指标。
  5. D6 AI 助手正式名称、形象授权与视觉规范。
  6. D7 已解决：接口文档采用 OpenAPI YAML + 运行期 Swagger UI 双份。
  7. 是否授权清理库中冒烟与演示数据（`smoke_a_*`、`smoke_b_*`、`s3a_*`、`s3b_*`、`ui_demo_1126` 及其档案、过敏记录、筛查记录）。
  8. Git 提交署名（姓名与邮箱）待补充；当前为 `202401020204@localhost` 占位。
- 暂不可修改：根目录原始资料（5 份）与 `docs/project-management/` 之外的既有文件。

## F. 下一步开发任务

**下一批次 = 阶段 5（AI 辅助解释 + 家属绑定交互）**，验收标准见 `DEVELOPMENT_PLAN.md`。

**任务 T5：AI 辅助建议与档案授权**

1. **目标**：在不影响规则结果的前提下，为筛查结果提供通俗解释、就医提醒与应急处理建议；补齐家属档案的授权/撤销闭环。
2. **后端**：新增 `ai_advice_record` 实体与 Mapper，提供 `POST /api/screenings/{id}/advice`、`GET /api/screenings/{id}/advice`；AI 超时或失败写入降级记录并返回提示；新增 `profile_access` 授予/撤销/查询接口。
3. **前端**：结果页 AI 卡片接入真实接口（加载态、失败降级、固定免责声明）；新增家属档案授权页面，只读共享标识与编辑入口联动。
4. **验收标准**：AI 不可用时筛查结果完整可用；建议覆盖解释、就医提醒、应急处理三类且均标注非诊断；越权授权被拒绝；新增测试 ≥5 个且全部通过；接口冒烟覆盖上述场景。
5. **开发前必读**：`AI_PROMPT.md`（职责边界与模板）、`OPENAPI.yaml` 的 advice 与档案授权部分、`UI_SPEC.md` 4.1 节。

**再后续**：阶段 6 管理端 → 阶段 7 系统测试 → 阶段 8 云服务器部署 → 阶段 9 文档与答辩。

## G. Agent 接力说明

接手顺序：

1. 读 `docs/project-management/PROJECT_OVERVIEW.md`（项目是什么、为什么、怎么做）。
2. 读 `PROJECT_PROGRESS.md`（做到哪、还差什么、下一步计划）。
3. 读 `DEVELOPMENT_LOG.md` 中与当前模块相关的记录（避免重复踩坑）。
4. 读本文件（当前断点与下一步）。
5. 检查实际代码、Git 状态、数据库结构与运行环境。
6. 确认断点与待人工确认事项。
7. 在不破坏既有设计的前提下继续开发，并在阶段结束时按流程更新文档。

若文档与代码不一致：先识别并说明差异，以代码和可验证结果为准，再修正文档。

**通用交接提示词（可整段复制给下一位 Agent）**

```text
你现在接手一个正在开发中的大学软件工程课程设计项目。

请先检查当前工作区，并依次阅读：

1. docs/project-management/PROJECT_OVERVIEW.md
2. docs/project-management/PROJECT_PROGRESS.md
3. docs/project-management/DEVELOPMENT_LOG.md
4. docs/project-management/CURRENT_CONTEXT.md

随后检查实际代码、Git 状态、数据库结构和相关配置。

你需要准确恢复项目当前状态，理解已有技术决策、开发进度、遗留问题和下一步任务。

严格遵守现有项目技术栈和设计约束，不要重复实现已经完成的功能，不要擅自修改已经确定的业务逻辑。

如果文档和代码存在不一致，先识别并说明差异。

在理解项目后，向用户简要汇报当前状态及准备执行的下一项任务。

未经用户确认，不要擅自扩大任务范围或改变核心架构。
```
