# 当前开发上下文（Agent 接力交接）

> 最后更新：2026-11-25
> 性质：项目实时快照，不是开发日志的复制品。保持简短、准确、最新
> 使用方式：接手项目时按第 G 节顺序阅读；若本文与代码冲突，以代码与可验证结果为准，并同步修正本文

## A. 项目基本信息

| 项 | 内容 |
| --- | --- |
| 项目名称 | 基于大模型与过敏原知识库的药物过敏风险智能筛查与安全用药平台 |
| 项目根目录 | `c:\Users\tom\Desktop\软件工程课程设计` |
| 代码仓库 | **尚未初始化**（无 `.git`、无前后端工程、无 SQL 脚本） |
| 技术栈 | Vue 3 + Vite + Element Plus / Java 17 + Spring Boot 3 / MyBatis-Plus / MySQL 8.0 / RESTful + Swagger |
| 开发工具 | TRAE CN（后续可能切换其他 Agent 工具） |
| 管理文档 | `docs/project-management/` 下四份管理文档 + `DEVELOPMENT_PLAN.md`（阶段 0-9 安排） |
| 原始资料 | 工作区根目录 5 份：`选题.txt`、竞品与功能需求报告 PDF、可行性报告 PDF、数据库设计说明书 PDF、AI 助手形象 PNG |

关键约束：不得擅自更换技术栈；规则引擎负责风险判定，大模型仅解释；不得把"未匹配"表述为"安全"；不改动既定数据库设计；不覆盖用户未提交的修改。

## B. 当前开发阶段

- **阶段**：阶段 0（工程初始化）与阶段 1（设计收口）已验收通过并推送（`v0.1.0`）；阶段 2（后端基础骨架）尚未开始。
- **当前阶段名称**：阶段 1 设计收口（已交付，未验收）。
- **阶段目标**：把数据库设计与功能需求转化为可执行契约（DDL + OpenAPI + 原型 + 规范），作为前后端开发的唯一依据。
- **完成比例**：业务代码 0%；设计文档基本收口（SRS 与架构图仍缺）。
- **已完成**：选题说明；竞品与功能清单；可行性分析；20 表数据模型；`schema.sql`、`sample_data.sql`、`OPENAPI.yaml`、`UI_SPEC.md`、`prototype.html`、`AI_PROMPT.md`；Git 仓库与骨架提交。
- **未完成**：SRS 与用例、架构图、高保真视觉稿、前后端工程代码、测试、部署与答辩材料。

## C. 最近一次开发记录

- **日期**：2026-11-25
- **本次任务**：完成阶段 0（仓库初始化）与阶段 1（设计收口）
- **新增文件**：
  - `.gitignore`、`README.md`、`backend/` `frontend/` `deploy/`（占位目录）
  - `docs/design/schema.sql`（20 表 DDL）、`sample_data.sql`（演示数据）
  - `docs/design/OPENAPI.yaml`（18 路径、43 schema）
  - `docs/design/UI_SPEC.md`、`docs/design/prototype.html`、`docs/design/AI_PROMPT.md`
  - `docs/project-management/DEVELOPMENT_PLAN.md`（前一批次）
- **删除文件**：无
- **修改文件**：`PROJECT_PROGRESS.md`、`CURRENT_CONTEXT.md`、`PROJECT_OVERVIEW.md`、`DEVELOPMENT_LOG.md`
- **数据库结构变化**：新增建表脚本；在隔离的临时 MySQL 8.0.34 实例中执行验证，未触碰本机既有 MySQL 数据
- **接口变化**：首版 RESTful 契约落盘（认证、档案、过敏记录、药品、筛查、AI 建议、用药、管理端）
- **关键技术决策**：默认分支 `develop`，阶段成果提交到 `feature/stage-1-design`；未验收前不推送、不合并；提交署名暂用 `202401020204@localhost` 占位
- **版本库状态**：`develop` 已与远程同步，含合并提交与标签 `v0.1.0`；`feature/stage-1-design` 已推送；`main` 尚未创建（是否需要保护分支待确认）

## D. 当前系统状态

| 项 | 状态 |
| --- | --- |
| 前端工程可启动 | 否（不存在） |
| 后端工程可启动 | 否（不存在） |
| 数据库可连接 | 是：本机 MySQL 8.0.34（utf8mb4 / utf8mb4_0900_ai_ci），已创建 `allergy_llm` 库并导入 20 表与样例数据；开发期使用 root，密码不写入任何文件 |
| 已实现功能 | 无业务代码（仅工程骨架与设计产物） |
| 已验证功能 | `schema.sql`、`sample_data.sql` 已在目标库执行：20 表、3 用户、3 药品、3 条规则；样例链路查询返回“阿莫西林 / HIGH / 青霉素类” |
| 已知 Bug | 无（无代码） |
| 依赖服务 | 规划需要 MySQL 8.0、JDK 17、Node.js、大模型 API（均未配置、未验证） |

不得将任何功能标记为"正常"——当前没有可运行系统。

## E. 当前任务断点

- 上一个 Agent 完成到：阶段 0、阶段 1 全部交付物已交付、验收通过并推送远程。
- 尚未完成：阶段 1 的用户验收；阶段 2 起的后端与前端工程。
- 当前卡点：无阻塞。阶段 1 已合并 `develop`、打标签 `v0.1.0` 并推送；下一步从阶段 2 开始。
- **已确认，无需再问**：D3/D9 家属绑定（F09）纳入平台范围、D8 AI 建议范围以选题为准（见 `PROJECT_OVERVIEW.md` 12.1）；仓库为 `AllergyLLM.git`；凭证由 Windows 凭据管理器加密保存；本地数据库 `allergy_llm` 已建；每阶段完成后必须等待用户验收。
- 仍需人工确认（详见 `PROJECT_OVERVIEW.md` 第 12.1 节）：
  1. 仓库地址已确认（`AllergyLLM.git`，空仓库）；推送凭证已由 Git Credential Manager 加密存储并通过 API 验证（200），**无需明文保存**。
  2. D2 文档时序差异下以哪份为范围基准（建议以选题 + 功能清单综合）。
  3. D4 Docker 是否列入交付物。
  4. D5 管理端"用户管理""数据统计"的具体功能与统计指标。
  5. D6 AI 助手正式名称、形象授权与视觉规范。
  6. D7 接口文档形式（OpenAPI YAML 即可，还是需生成 Swagger UI）。
  7. Git 提交署名（姓名与邮箱）待补充。
- 暂不可修改：根目录原始资料（5 份）与 `docs/project-management/` 之外的既有文件。

## F. 下一步开发任务

**下一批次 = 阶段 2（后端基础骨架）**，验收标准见 `DEVELOPMENT_PLAN.md`。

**任务 T3：Spring Boot 3 工程骨架 + 登录鉴权 + 档案 CRUD**

1. **目标**：产出可启动的后端工程，打通"注册 → 登录 → 取得令牌 → 创建/查询本人档案"最小闭环。
2. **需要创建的文件**：
   - `backend/pom.xml`：Java 17、Spring Boot 3.x、MyBatis-Plus、MySQL 驱动、springdoc-openapi、spring-security、validation、test。
   - `backend/src/main/resources/application.yml`（不含明文密码，敏感项走环境变量）。
   - 统一响应 `ApiResponse<T>`、全局异常处理、业务错误码。
   - 认证：`/api/auth/register`、`/api/auth/login`、`/api/users/me`；密码 BCrypt。
   - 档案：`/api/profiles` 与 `/api/profiles/{id}` 的查询/创建/更新/停用，按 owner 与 `profile_access` 校验权限。
   - `/api/profiles/{id}/allergies` 的增删改查（依赖 `profile_allergy`）。
   - Swagger UI 可访问。
3. **数据库**：使用 `docs/design/schema.sql` + `sample_data.sql`；数据库账号由用户提供并只经环境变量注入。
4. **验收标准**：
   - `mvn -q clean package` 成功；应用可启动并连接数据库。
   - 注册 → 登录 → 携带令牌访问 `/api/users/me` 成功。
   - 未登录访问受保护接口返回 401；越权访问他人档案返回 403。
   - 参数校验失败返回统一错误结构；密码字段不出现在任何响应与日志中。
   - 至少 3 个测试类通过（认证、档案权限、档案 CRUD）。
5. **风险**：本机 root 账号已可用（密码只在执行时经环境变量传入）；JWT 密钥必须走环境变量；MyBatis-Plus 与 Spring Boot 3 版本兼容性需在 `pom.xml` 中固定；阶段 8 前应改用最小权限数据库账号。
6. **开发前必读**：`OPENAPI.yaml` 认证与档案部分；`PROJECT_OVERVIEW.md` 第 9、13 节；`DEVELOPMENT_PLAN.md` 阶段 2 验收条款。

**再后续**：阶段 3 规则引擎 → 阶段 4 前端主流程 → 阶段 5 家属绑定与 AI → 阶段 6 管理端 → 阶段 7 测试 → 阶段 8 云服务器部署 → 阶段 9 文档答辩。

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
