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

- **阶段**：阶段 0、1 已验收并推送（`v0.1.0`）；**阶段 2（后端基础骨架）已完成，等待验收**；阶段 3 起未开始。
- **当前阶段名称**：阶段 2 后端基础骨架（已交付，未验收）。
- **阶段目标**：产出可启动的后端工程，打通"注册 → 登录 → 令牌 → 创建/查询本人档案与过敏记录"最小闭环。
- **完成比例**：阶段 2 交付物已完成并通过本地验证（编译、10 个单元测试、23 项接口检查）；整体实现进度约 15%-20%（无量化基线，属估算）。
- **已完成**：Spring Boot 3.2.5 工程（Java 17）；统一响应与全局异常；JWT 认证与 BCrypt；档案 CRUD 与权限校验；过敏记录 CRUD；过敏原查询；Swagger；单元测试 10 个；接口冒烟 23 项全部通过。
- **未完成**：规则引擎与筛查、前端工程、AI 建议、管理端、系统测试、部署、答辩材料。

## C. 最近一次开发记录

- **日期**：2026-11-25
- **本次任务**：完成阶段 2（后端基础骨架：认证 + 档案 + 过敏记录）
- **新增文件**：`backend/pom.xml`、`application.yml`，Java 代码 25 个（启动类、common、security、user、profile、allergen、mapper 及 3 个测试类）
- **删除文件**：无
- **修改文件**：四份管理文档、`README.md`
- **数据库结构变化**：无（复用已有 20 表）；冒烟测试新增了 `smoke_a_*`、`smoke_b_*` 等测试账号与档案，**尚未清理**（清理需用户授权）
- **接口变化**：新增 11 个可用接口——注册、登录、当前用户、档案列表/创建/详情/更新/停用、过敏记录列表/新增/更新/删除、过敏原列表
- **关键技术决策**：Service 采用单类实现，不拆接口/实现层；所有 Mapper 统一放 `com.hnucm.allergy.mapper`；JWT 密钥与数据库口令只经环境变量注入
- **验证结果**：`mvn clean test` 通过（10/10）；打包后启动成功；接口冒烟 23/23 通过（含 401、403、409、400、404 与中文数据校验）
- **版本库状态**：成果提交在 `feature/stage-2-backend` 分支，**未推送、未合并**（等待验收）

## D. 当前系统状态

| 项 | 状态 |
| --- | --- |
| 前端工程可启动 | 否（不存在） |
| 后端工程可启动 | 是：`java -jar backend/target/allergy-platform-0.2.0.jar`，需环境变量 `DB_PASSWORD`、`JWT_SECRET`（≥32 字符） |
| 数据库可连接 | 是：本机 MySQL 8.0.34（utf8mb4 / utf8mb4_0900_ai_ci），库 `allergy_llm` 已建；开发期使用 root，密码不写入任何文件 |
| 已实现功能 | 注册、登录、JWT 鉴权、当前用户；档案列表/创建/详情/更新/停用；过敏记录 CRUD；过敏原列表；统一错误结构；Swagger UI |
| 已验证功能 | 单元测试 10/10 通过；接口冒烟 23/23 通过：未登录 401、越权 403、重复用户名 409、弱密码 400、非法枚举 400、停用后 404、中文过敏原名称正常；`/v3/api-docs` 200 |
| 已知 Bug | 样例账号 `alice/bob/admin` 的密码哈希是占位值，无法登录（预期行为，非缺陷） |
| 遗留数据 | 冒烟测试生成 `smoke_a_*`、`smoke_b_*` 账号及 1 个档案、1 条过敏记录，尚未清理 |
| 依赖服务 | JDK 17（`C:\Users\tom\.jdks\ms-17.0.19`）、Maven 3.9.9（`C:\Users\tom\.cache\maven\apache-maven-3.9.9`，镜像 `C:\Users\tom\.m2\settings.xml`）、MySQL 8.0.34；Node.js 与大模型 API 尚未配置 |

不得将任何功能标记为"正常"——当前没有可运行系统。

## E. 当前任务断点

- 上一个 Agent 完成到：阶段 2 全部交付物已完成并通过本地验证，提交在 `feature/stage-2-backend`（未推送）。
- 尚未完成：阶段 2 的用户验收；阶段 3 起的规则引擎与后续阶段。
- 当前卡点：**等待验收**。验收通过后才推送特性分支、合并 `develop`、打 `v0.2.0`。
- **已确认，无需再问**：D3/D9 家属绑定（F09）纳入平台范围、D8 AI 建议范围以选题为准（见 `PROJECT_OVERVIEW.md` 12.1）；仓库为 `AllergyLLM.git`；凭证由 Windows 凭据管理器加密保存；本地数据库 `allergy_llm` 已建；每阶段完成后必须等待用户验收。
- 仍需人工确认（详见 `PROJECT_OVERVIEW.md` 第 12.1 节）：
  1. 仓库地址已确认（`AllergyLLM.git`，空仓库）；推送凭证已由 Git Credential Manager 加密存储并通过 API 验证（200），**无需明文保存**。
  2. D2 文档时序差异下以哪份为范围基准（建议以选题 + 功能清单综合）。
  3. D4 Docker 是否列入交付物。
  4. D5 管理端"用户管理""数据统计"的具体功能与统计指标。
  5. D6 AI 助手正式名称、形象授权与视觉规范。
  6. D7 已解决：接口文档采用 OpenAPI YAML + 运行期 Swagger UI 双份。
  7. 是否授权清理库中冒烟测试数据（`smoke_a_*`、`smoke_b_*` 及其档案、过敏记录）。
  8. Git 提交署名（姓名与邮箱）待补充；当前为 `202401020204@localhost` 占位。
- 暂不可修改：根目录原始资料（5 份）与 `docs/project-management/` 之外的既有文件。

## F. 下一步开发任务

**下一批次 = 阶段 3（知识库查询与规则引擎）**，验收标准见 `DEVELOPMENT_PLAN.md`。

**任务 T4：药品查询 + 规则匹配 + 筛查落库（核心链路）**

1. **目标**：打通"选档案 → 查药品 → 读成分 → 匹配 APPROVED 规则 → 生成可追溯筛查记录"。
2. **需要新增**：实体与 Mapper（drug、drug_alias、ingredient、drug_ingredient、ingredient_allergen、knowledge_source、screening_record、screening_detail）；接口 `GET /api/drugs?keyword=`、`GET /api/drugs/{id}`、`POST /api/screenings`、`GET /api/screenings/{id}`、`GET /api/screenings?profileId=`。
3. **规则要求**：
   - 只使用 `review_status='APPROVED'` 的规则；`PENDING`/`REJECTED` 不参与判定。
   - 风险等级取命中规则中的最高级别；无命中为 `UNKNOWN`（不得输出"安全"）。
   - 药品未匹配 → `NOT_FOUND`；多候选 → `AMBIGUOUS` + 候选列表；成分缺失 → `INCOMPLETE`。
   - 明细写入名称、依据、来源快照，保证历史可追溯。
4. **验收标准**：3 类场景全部通过（直接命中 HIGH、无规则 UNKNOWN、药品未找到）；快照字段落库；越权筛查他人档案返回 403；新增测试 ≥5 个且全部通过；接口冒烟覆盖上述场景。
5. **风险**：同名药与别名导致候选歧义，需先返回候选再由用户确认；AI 解释仍不参与本阶段。
6. **开发前必读**：`OPENAPI.yaml` 药品与筛查部分；`PROJECT_OVERVIEW.md` 第 6、9 节；`AI_PROMPT.md` 仅作边界参考。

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
