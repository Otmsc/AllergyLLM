# 项目进度管理

> 最后更新：2026-12-03
> 更新时机：每个开发阶段结束时必须更新，并区分"计划完成 / 实际完成 / 测试通过 / 等待验收"
> 判定原则：有设计文档 ≠ 已开发；有图片 ≠ 已接入；无代码与测试证据一律不计为完成

## 1. 状态定义

| 状态 | 含义 |
| --- | --- |
| 已完成 | 交付物齐备，且已按验收标准实际验证 |
| 部分完成 | 主体已产出，但存在明确缺口（缺脚本、缺章节或未验证） |
| 尚未开始 | 无任何对应交付物 |
| 需要确认 | 资料存在冲突或范围未定，无法判定 |
| 等待验收 | 已实现但尚未按验收标准检查 |

## 2. 阶段划分与当前状态

| 阶段 | 工作内容 | 状态 | 依据与说明 |
| --- | --- | --- | --- |
| 第一阶段 | 选题与项目规划 | **已完成**（文档层面） | 2026-11-25 用户补充 `选题.txt`（1,180 字节）：背景、双端范围、核心流程、AI 建议、预期成果齐全；名称与定位与既有报告一致。若课程要求正式开题/任务书，仍需单独归档 |
| 第二阶段 | 需求分析与竞品分析 | **部分完成** | 竞品实测（2 主竞品 + 2 补充案例）、F01-F10 与优先级已完成；缺正式需求规格说明书（SRS）与用例描述 |
| 第三阶段 | 可行性分析与系统设计 | **部分完成** | 可行性五维分析、8 周计划、三方案比较、风险矩阵齐全；已补 RESTful 契约 `OPENAPI.yaml`（18 个路径、43 个 schema）；仍缺 SRS、用例、架构图与模块图 |
| 第四阶段 | 数据库设计 | **已完成** | 20 张表 + 5 幅 E-R 图；`schema.sql` 已在 MySQL 8.0.34 实际执行通过（20 表、38 个外键），`sample_data.sql` 执行通过并可支撑完整筛查链路查询 |
| 第五阶段 | UI/UX 设计与原型设计 | **已完成** | 当前生效为 v5 **BLISTER 药板**设计系统（骨白纸 + 哑光铝箔 + 处方红，`docs/design/design-system.md`，2026-11-29）；Evidence Ledger 版式规格与旧 Calm Care 方案转为历史参考，旧 Clinical Editorial / v1.2 文档保留在 `docs/design/archive/` |
| 第六阶段 | 前端工程开发 | **部分完成** | 用户端 8 个路由保留完整业务闭环；2026-11-29 系统更名「药安鉴」并按 BLISTER 原型完成 v5 视觉重构；2026-12-01 记录页接入用药记录与反应日志、档案页接入家属成员管理、结果页接入 AI 建议；同日新增 `/admin` 管理端（概览、用户、药品、规则审核、基础数据 5 个页面）与管理员路由守卫，复用 BLISTER 样式；2026-12-02 新增顶部导航「AI 助手」`/assistant`（知识库检索、档案只读比对、依据引用与降级提示）；管理端页面浏览器验收未执行（BUG-012） |
| 第七阶段 | 后端工程开发 | **部分完成** | 阶段 2 交付认证/档案/过敏记录；阶段 3 交付药品知识库查询、规则引擎与筛查落库；2026-12-01 交付用药记录与过敏反应日志接口、家属绑定接口与 AI 辅助建议接口；同日交付管理端 `/api/admin/**`（用户分页与启停、药品分页/新增/编辑、药品-成分关联、成分与过敏原查询、规则列表/新建/审核、统计），所有知识库写操作写入 `knowledge_audit_log`；2026-12-02 新增 `/api/assistant/status`、`/api/assistant/chat`（知识库检索 + `ScreeningService.evaluate` 只读比对 + 可选模型降级）；缺外部模型真实调用复验（无 API Key） |
| 第八阶段 | 前后端联调与 AI 功能接入 | **部分完成** | 核心链路（登录→单独同意→档案→查药→候选→结果→记录）已在 1440/1024/390 三档浏览器实测通过，无横向滚动；用药/反应记录、家属绑定与 AI 建议均通过真实接口冒烟；2026-12-01 管理端真实接口闭环通过（8084）：普通用户访问 `/api/admin/**` 返回 403、匿名 401；新增药品→关联成分→新建规则审核前筛查 UNKNOWN→审核通过后 MATCHED/HIGH→驳回正常；2026-12-02 AI 助手真实接口与 1440/390 浏览器验收通过（无 Key 降级为本地模板，外部模型未真实调用）；管理端页面浏览器验收尚未执行 |
| 第九阶段 | 系统测试与优化 | **已完成** | 2026-12-02 交付 `docs/testing/TEST_REPORT.md`：`mvn test` 76/76、前端 `npm run build` 通过、真实接口回归 53/53、数据库一致性核查通过、用户端与管理端 6 个页面浏览器验收通过；修复非法日期 500、共享档案权限视角、管理端表格溢出 3 个 P2 缺陷并复测 |
| 第十阶段 | 部署、文档整理与答辩 | **部分完成**（部署已完成并实测验收，文档整理/答辩未开始） | 2026-12-03 AI 阶段八完成云服务器部署：Docker Compose 三容器（mysql/backend/nginx）上线阿里云 101.37.241.65，公网 `http(s)://101.37.241.65/yaoanjian/` 可访问，上线检查 16/16 通过，备份恢复演练与回滚演练通过，见 `docs/deployment/DEPLOYMENT_ACCEPTANCE.md`；仍缺课程报告整合与答辩材料 |

**阶段 0（工程初始化）已完成并通过验收**：Git 仓库、目录骨架 `backend/ frontend/ deploy/ docs/`、`.gitignore`、`README.md`；首次提交 `eb058d8`。阶段 1 成果已合并入 `develop` 并打标签 `v0.1.0`，2026-11-25 推送至远程仓库（`develop`、`feature/stage-1-design`、`v0.1.0` 已同步；`main` 尚未创建，待确认是否启用保护分支）。

## 3. 当前整体进度

- **所处阶段**：用户端核心闭环、v5 BLISTER 视觉、用药/反应记录、家属绑定、AI 辅助建议、管理端与阶段九系统测试均已完成；AI 助手阶段一~八全部完成（2026-12-03）：阶段七全链路测试 169/169 通过（P0=0），**阶段八云服务器部署已完成并实测验收**（后端 0.8.0，Docker Compose 三容器上线阿里云 101.37.241.65，上线检查 16/16，备份恢复/回滚演练通过，共存服务无影响）。当前断点：课程阶段十的「文档整理与答辩」未开始；Git 推送与 tag v1.0.0 待用户确认。残余问题统一登记在 `BUG_TRACKER.md`。
- **完成比例（按阶段计）**：10 个阶段中 4 个已完成（第一、第四、第五、第九）、6 个部分完成（第二、第三、第六、第七、第八、第十；其中第八阶段联调已具备本地与公网验收证据，第十阶段的部署部分已完成并实测验收）；核心闭环、管理端、AI 助手与生产部署均已可运行，仍缺 SRS/架构图与答辩交付物。
- **对应可行性报告 8 周计划**：约等于第 1 周（需求、数据库、接口设计）基本完成——数据库与接口契约已落地，SRS 与架构图仍缺。

## 4. 已完成成果（按类型严格区分）

| 类型 | 内容 | 证据 |
| --- | --- | --- |
| 设计成果 | 功能清单 F01-F10 与优先级；业务边界；规则与 AI 职责划分；20 表数据模型与关系设计；筛查状态与降级策略 | 竞品报告 p.3-5；数据库说明书 p.7-18 |
| 文档成果 | 选题说明、竞品与功能需求报告、可行性分析报告、数据库设计说明书；《界面设计文档》；AI 助手架构设计文档；AI 知识图谱文档；AI 混合 RAG 设计/API/评测报告；AI 基础问答 LLM/Prompt/会话设计 | 工作区根目录 4 份文件；`docs/interface-design/药安鉴_界面设计文档.docx`（V1.1：37 页、9 章、19 张真实截图，含 AI 助手页，2026-12-03）；`docs/ai-assistant/`（架构 5 份 + 知识图谱 3 份 + RAG 3 份 + 基础问答 3 份 + 架构图，2026-12-03） |
| 视觉成果 | AI 助手形象 1 张 | `ai助手小医仙人物形象.png` |
| 代码成果 | 后端工程 + 前端工程 | 后端 `backend/`（认证、档案、过敏记录、药品知识库、规则引擎与筛查）；前端 `frontend/`（Vue 3 + Vite + Element Plus，7 个用户端路由，当前为 **BLISTER 药板 v5** 设计系统） |
| 测试成果 | 数据库脚本 + 后端测试 + 接口冒烟 + 浏览器验证 | 历史：库已建（20 表）、`mvn test` 17/17、阶段 2 冒烟 23/23、阶段 3 冒烟 18/18；2026-11-29 Calm Care 新 UI 最终 `npm run build` 通过，真实 API + UI 跑通搜索→筛选→筛查，1440/390 共 14 个页面状态无横向滚动、无控制台错误；同日 BLISTER v5 再次构建通过，真实 API 验证命中与未命中两类样本，1440/430 截图核查通过；2026-12-02 阶段九 `mvn test` 76/76、真实接口回归 53/53、6 个页面浏览器验收通过，详见 `docs/testing/TEST_REPORT.md`；2026-12-03 阶段三 RAG 新增 16 个单测（全量 116/116）、20 条领域测试集 20/20、Recall@5=1.0、MRR=1.0、准确率=1.0、P95=128ms，详见 `AI_RAG_EVALUATION.md` |
| 部署成果 | 生产环境 Docker 化部署 + 运维脚本 + 部署文档（2026-12-03，AI 阶段八） | `deploy/`（backend/frontend Dockerfile、docker-compose.prod.yml、宿主 nginx 增量片段、.env.example、init/migrations V002-V007、知识种子、server-setup/deploy/backup/restore/healthcheck 脚本、本地 upload/smoke-test）；`docs/deployment/DEPLOYMENT_GUIDE.md`、`SERVER_OPERATIONS.md`、`DEPLOYMENT_CHECKLIST.md`（全勾选）、`DEPLOYMENT_ACCEPTANCE.md`、`stage8_smoke_results.json`；公网 `http(s)://101.37.241.65/yaoanjian/` 实测 16/16 通过 |

## 5. 尚未完成的任务

1. 正式需求规格说明书（SRS）与用例、权限矩阵。
2. 系统架构图、模块划分图、部署架构。
3. 正式需求规格说明书（SRS）与用例、权限矩阵（接口契约已完成，SRS 仍缺）。
4. ~~建表 DDL 与初始化数据~~（已完成，见 `docs/design/schema.sql`、`sample_data.sql`）。
5. 高保真页面视觉稿与逐页交互说明（低保真原型与设计规范已完成）。
6. ~~前端工程（脚手架、路由权限、请求封装、页面）~~（用户端 7 路由、管理端 5 页面、BLISTER 视觉、记录页录入、家属成员管理与 AI 建议展示已完成）。
7. ~~后端工程（统一响应与异常、鉴权、业务接口、规则引擎）~~（阶段 2、3、用药记录、家属绑定、AI 建议与管理端接口已完成）。
8. ~~AI 接入（API 封装、提示词模板、降级、调用记录）~~（2026-12-01 已完成：模板降级 + 可选 OpenAI 兼容模型 + `ai_advice_record` 留痕）。
9. ~~测试用例与执行记录（功能、异常、越权、边界）~~（2026-12-02 已完成，见 `docs/testing/TEST_REPORT.md`）。
10. ~~家属账号绑定与授权（F09）~~（2026-12-01 已完成：无状态邀请码、成员管理、权限变更与撤销）。
11. ~~Docker 化、部署演练、备份恢复验证~~（2026-12-03 AI 阶段八已完成：生产部署 + 备份恢复演练 + 回滚演练，见 `docs/deployment/DEPLOYMENT_ACCEPTANCE.md`）。
12. 课程报告整合、答辩 PPT、演示脚本。
13. ~~AI 助手阶段四~八~~（2026-12-03 全部完成：基础问答、Agent、前端助手体验、阶段七测试验收 169/169、阶段八云部署）；后续为课程阶段九文档与答辩、BUG-021/022 覆盖缺口补充。

## 6. 后续开发路线

> 详细阶段划分、每阶段交付物/验收标准、Git 提交与云服务器部署安排见 `DEVELOPMENT_PLAN.md`（阶段 0-9）。本节为汇总视图。

| 阶段 | 工作内容 | 交付物 | 验收标准 |
| --- | --- | --- | --- |
| P1 设计收口 | SRS、架构图、接口清单、DDL 与样例数据 | SRS、OpenAPI、`schema.sql`、`data.sql` | 接口字段与数据库字段一一对应；DDL 在 MySQL 8.0 一次执行成功 |
| P2 后端骨架 | 工程搭建、统一响应与异常、登录鉴权、档案 CRUD | 可运行后端 + Swagger | 登录与档案接口通过接口测试；越权访问被拒绝 |
| P3 知识库与规则 | 药品/成分/过敏原维护接口；规则匹配引擎 | 规则引擎 + 管理端基础接口 | 命中/未命中/数据缺失三种结果正确且可追溯 |
| P4 前端主流程 | 登录、档案、查询、详情、结果页 | 可演示前端 | 与真实接口联调通过；加载/成功/失败/空四态齐全 |
| P4b 家属绑定 | F09 成员档案、切换与可见范围控制（按选题纳入） | 家属档案与授权功能 | 仅授权账号可查看对应档案；越权访问被拒绝 |
| P5 AI 辅助建议接入 | 结果页解释、替代药物方向（信息性）、就医提醒、应急处理建议、失败降级、调用记录 | AI 辅助建议功能 | 断网/超时下规则结果不受影响；三类建议内容齐全且均标注非诊断、不构成处方；记录可查 |
| P6 测试与优化 | 功能、异常、越权、边界测试 | 测试用例与执行记录 | 核心链路用例全部通过；P0 缺陷清零 |
| P7 部署与答辩 | Docker 化、部署演练、文档与答辩材料 | 可运行版本 + 答辩材料 | 按文档可从零启动；演示完整走通核心闭环 |

配套约束：

1. 先转化设计为工程，不继续扩写设计文档。
2. 核心闭环优先于 F08、统计与家属绑定（F09）等后置项；F09 已按选题纳入范围，不得取消。
3. AI 按选题提供解释、替代药物方向（信息性）、就医提醒与应急处理建议，但统一采用单轮、固定模板，不引入自主决策。
4. 数据库、后端接口、前端页面以 OpenAPI 为唯一契约保持一致。
5. 未通过验收的阶段不得进入下一阶段，也不得降低验收标准。

## 7. 主要问题与风险

| 风险 | 等级 | 影响 | 应对 |
| --- | --- | --- | --- |
| 无接口契约即开工 | 高 | 字段错位、返工 | 先出 OpenAPI，联调唯一依据 |
| 知识库数据质量与覆盖不足 | 高 | 错误匹配或大量"未完成筛查" | 固定样例 + 管理员审核 + 缺失不判定 |
| 无 UI 设计规范 | 中 | 风格不统一、返工 | 先定配色/字体/组件规范（可从助手形象取色） |
| 范围扩张 | 中 | 核心闭环延期 | 冻结第一版功能清单（含 F09），按排序实施 |
| AI 建议越界 | 中 | 合规与信任风险 | 按选题输出三类建议，但限定为信息性表述，强制非诊断声明，不输出个体化处方 |
| 文档与代码不同步 | 中 | 交接失真 | 阶段结束同步更新本文件与 `CURRENT_CONTEXT.md` |
| 时间风险 | 中 | 无法按期交付 | 按优先级裁剪范围，不压缩测试 |

需用户确认的事项见 `PROJECT_OVERVIEW.md` 第 12.1 节（D2、D4-D7）与 `CURRENT_CONTEXT.md` 第 E 节；D3、D8、D9 已按选题确认。

## 8. AI 助手专项阶段（2026-12-03 起）

> 与课程十阶段并行推进的 AI 能力升级；阶段一仅完成设计，**审核通过前不进入编码**。详细交付物与验收标准见 `docs/ai-assistant/AI_DEVELOPMENT_PLAN.md`。

| 阶段 | 内容 | 状态 | 依据 |
| --- | --- | --- | --- |
| 阶段一 | 项目分析与 AI 助手总体架构设计 | **已完成，待人工审核** | `AI_ASSISTANT_ARCHITECTURE.md`、`AI_TECH_STACK_EVALUATION.md`、`AI_MODULE_DEPENDENCIES.md`、`AI_DEVELOPMENT_PLAN.md`、`AI_DEPLOYMENT_DESIGN.md`、`ai-assistant-architecture.svg` |
| 阶段二 | 知识层与数据治理（知识块、回填、索引刷新） | **已完成，待人工验收**（本阶段实现范围：实体/表/导入/查询/测试；知识块与向量索引按阶段三再实施） | `deploy/migrations/V002__knowledge_graph.sql`、`docs/ai-assistant/AI_KNOWLEDGE_*.md`、`backend/src/main/java/com/hnucm/allergy/kg/**`、`scripts/verify_knowledge_graph.ps1` |
| 阶段三 | 图谱与混合检索（Graph/Hybrid/评测） | **已完成，待人工审核** | `AI_RAG_DESIGN.md`、`AI_RAG_API.md`、`AI_RAG_EVALUATION.md`、`V003__rag_documents.sql`、`backend/src/main/java/com/hnucm/allergy/rag/**`、`scripts/evaluate_rag.ps1` |
| 阶段四（用户重排） | 大模型服务与 AI 基础问答 | **已完成，待人工审核** | `AI_LLM_SERVICE.md`、`AI_PROMPT_DESIGN.md`、`AI_CONVERSATION_DESIGN.md`、`V004__ai_conversation.sql`、`backend/src/main/java/com/hnucm/allergy/llm|conversation|chat/**`、`prompts.yml`、`scripts/verify_ai_chat.ps1` |
| 阶段四 | Agent 与工具层（白名单、守卫、日志） | **已完成**（用户重排后作为「阶段五：药物过敏 AI Agent」交付，2026-12-03） | 见「阶段五（用户重排）」行 |
| 阶段五（用户重排） | 药物过敏 AI Agent（单 Agent + 受控工具调用） | **已完成，待人工验收** | `AI_AGENT_ARCHITECTURE.md`、`AI_AGENT_TOOLS.md`、`AI_AGENT_SECURITY.md`、`V005__agent_tool_audit.sql`、`backend/src/main/java/com/hnucm/allergy/agent/**`、`scripts/verify_agent.ps1`、`mvn test` 173/173、真实接口 48/48 |
| 阶段五 | 会话、LLM 编排与流式（SSE） | **部分完成**（会话/编排/SSE/降级已在重排后的阶段四交付；引用编号校验与幻觉评测留待后续） | 第 7 节 |
| 阶段六 | 前端助手体验（流式、引用、会话） | **已完成（2026-12-03），待人工验收** | `AssistantView.vue` 重写（对话首页/流式对话/风险卡片/证据/确认写入/历史会话）、`frontend/src/api/ai.js`（SSE fetch 流式+取消/超时/重试）、`components/assistant/*` 三组件、25 个前端单测、浏览器三组验收通过；后端 V006 增 `risk_details_json`/`evidence_json` 结构化风险与证据快照，版本 0.7.0 |
| 阶段七 | 评测、安全与性能（金标、红队、压测） | **已完成，验收通过（2026-12-03）** | 真实接口断言 169/169、P0=0/P1=0、BUG-020 修复后 0.7.1；`docs/testing/AI_TEST_PLAN/AI_TEST_REPORT/AI_SECURITY_REVIEW/AI_MEDICAL_SAFETY_REVIEW.md`、DEC-033 |
| 阶段八 | 部署与运维（Docker/Nginx/HTTPS/备份） | **已完成，部署实测验收通过（2026-12-03）** | 后端 0.8.0 三容器上线阿里云 101.37.241.65（增量共存，不破坏 MiShop/TCM）；上线检查 16/16、备份恢复演练与回滚演练通过、日志密钥 0 泄露；HTTPS 为自签名 IP 证书（无域名，如实标注）；`docs/deployment/DEPLOYMENT_ACCEPTANCE.md`、DEC-034；推送与 tag v1.0.0 待用户确认 |

## 9. 更新记录

| 日期 | 变更 |
| --- | --- |
| 2026-11-25 | 初始化本文档；建立十阶段进度表；基于工作区实际扫描确认无任何代码与测试证据 |
| 2026-11-25 | 用户补充 `选题.txt` 后复评：第一阶段由"部分完成"调整为"已完成"（文档层面） |
| 2026-11-25 | 按用户决定统一 D3/D8/D9：AI 建议（含替代药物方向、就医提醒、应急处理建议）与家属绑定（F09）以选题为准，纳入范围；开发路线新增 P4b 并调整 P5 验收标准 |
| 2026-11-25 | 新增 `DEVELOPMENT_PLAN.md`：划分阶段 0-9，每阶段设验收门禁与 Git 提交/打标签要求，阶段 8 为云服务器部署（仓库与服务器信息待提供） |
| 2026-11-25 | 阶段 0/1 验收通过：`feature/stage-1-design` 合并入 `develop`，打标签 `v0.1.0`，推送 `develop`、特性分支与标签成功；`main` 暂停创建，待确认 |
| 2026-11-25 | 阶段 2 完成（待验收）：后端工程、JWT 认证、档案与过敏记录 CRUD、11 个接口；10 个单测与 23 项接口冒烟通过；提交在 `feature/stage-2-backend`，未推送 |
| 2026-11-26 | 阶段 3 完成（待验收）：药品知识库搜索/详情、规则引擎（仅 APPROVED 规则、最高风险合并、UNKNOWN/NOT_FOUND/AMBIGUOUS/INCOMPLETE）、筛查记录与明细快照；新增 7 个单测（合计 17/17）与 18 项接口冒烟通过；分支 `feature/stage-3-engine` |
| 2026-11-26 | 阶段 4 完成（待验收）：Vue 3 + Vite + Element Plus 前端 10 个页面、Axios 封装与路由守卫、后端 CORS；浏览器实测登录、筛查高风险结果、药品详情、档案过敏记录均通过；分支 `feature/stage-4-frontend` |
| 2026-11-26 | 阶段 5 完成：Evidence Ledger「药历卷宗」方向定稿，交付设计方向、设计系统、逐页规格、旧版审计与 Moodboard；旧 Clinical Editorial / v1.2 文档归档到 `docs/design/archive/` |
| 2026-11-26 | 前端视觉改造落地（待验收）：新增 `tokens.css` / `ledger.css`，重写 7 个用户端路由与应用外壳，新增工具抽屉、风险标尺、登记抬头、判定印章、账线证据表；删除旧 `v12.css` / `app.css`；`npm run build` 通过 |
| 2026-11-26 | 三档浏览器验收通过：1440 / 1024 / 390 下登录、同意、档案、查药、候选、记录、结果、工具抽屉、过敏原抽屉、比对演示与空结果均无横向滚动、无控制台错误；内联盾牌 favicon 修复 404 |
| 2026-11-29 | 按用户要求借鉴 CAREBridge 完成当前 UI 重构：重写 Calm Care Tokens 与全局样式，统一登录、档案、查药、候选、报告、记录、同意页及共享组件；最终 `npm run build` 通过。使用隔离 MySQL 和真实后端 API 验证搜索→候选筛选→发起筛查及工具抽屉，1440 / 390 共 14 个页面状态无横向溢出、无控制台错误；截图复查后修正查药主标题孤字换行并复验通过。正式数据库未读取或修改 |
| 2026-11-29 | 系统更名为「药安鉴」并按 BLISTER 原型完成 v5 重构：重写 `tokens.css` / `ledger.css`，新增 `BlisterBoard.vue`，重排登录、同意、档案、查药、候选、结果、记录七页与外壳；`npm run build` 通过；用真实 API 验证 MATCHED/HIGH 命中（阿莫西林 → 青霉素类）与 MATCHED/UNKNOWN 未命中两类样本；1440 与 430（iframe 真宽）截图核查无横向溢出；同步更新 `design-system.md`、`DEVELOPMENT_PLAN.md` 第 7 节与本文件 |
| 2026-11-30 | 核验 NMPA 数据查询页：直接 HTTP 请求返回 412 JavaScript 安全挑战，自动化浏览器返回 400，未获得药品记录，未绕过安全机制。改用公开搜索结果、监管页面、厂家说明书逐药核对，只补空值并写入字段级来源；100 种本地药的英文名/用法用量/适应症覆盖达到 95/99/92，胰岛素个体化剂量与 5 种无可靠英文名药品保持空值。常见药品新增手动页码输入、整数/范围校验及页内错误提示；前端构建和真实浏览器 6→非法值→3 跳页验证通过，无控制台错误。最新后端包在 8081 验证详情字段与来源正常；IDEA 当前 8080 进程仍为旧 DTO，需重启后展示新增字段 |

| 2026-11-30 | 补齐 100 种本地药说明书安全字段：新增 `enrich_drugs.mjs --safety-only` 安全模式（严格成分+剂型+释放特征匹配、排除 “capsule shaped tablets” 误判、只填空值），配合中文公开说明书逐药核对，将英文名/用法用量/适应症/禁忌/不良反应/贮藏覆盖提升至 99/99/99/99/99/99（每种仅胰岛素 1 项按原因留空）；新增 151 条药品-来源关联；药品详情页「说明书来源」改为列出真实发布方；`npm run build` 通过，8081 最新后端复验字段与来源正常，IDEA 8080 需重启 |
| 2026-12-01 | 完成 F08 用药记录与反应日志：新增 `medication` 包（实体、DTO、Service、Controller）与两个 Mapper，提供 `/api/profiles/{profileId}/medications`、`/api/profiles/{profileId}/reactions` 的增删改查与分页；写操作要求 OWNER/EDIT 权限，删除用药记录前解除反应日志关联以保留历史；前端新增 `RecordDrawer.vue` 并在记录页接入录入/编辑/删除、状态与严重程度标签、复诊摘要；新增 8 个单测，`mvn test` 25/25 通过，8082 真实接口冒烟通过，`npm run build` 通过 |
| 2026-12-01 | 完成 P4b 家属绑定：新增 `family` 包（Service/Controller/DTO）与 12 条单测，提供邀请码生成、接受、成员列表（视角过滤）、权限变更（VIEW/EDIT）、撤销/退出共享 5 个接口；邀请码为无状态 JWT，不新增数据表；档案页替换「未接入」为真实成员管理 UI；`mvn test` 37/37 通过，8083 真实接口 11 条链路冒烟通过，`npm run build` 通过 |
| 2026-12-01 | 完成 P5 AI 辅助建议：新增 `ai` 包（实体、Mapper、DTO、Provider、Service、Controller），提供 `GET/POST /api/screenings/{screeningId}/advice`；未配置 `AI_API_KEY` 时使用本地规则模板生成「解释 / 替代药物方向 / 就医提醒 / 应急处理」四段内容，配置后调用 OpenAI 兼容接口，失败自动降级；调用记录写入 `ai_advice_record`，只含药品与规则结果，不含姓名手机号；结果页展示四段内容与非诊断声明；新增 8 个单测（`mvn test` 45/45 通过），8083 真实接口冒烟通过（MATCHED/HIGH 命中、NOT_FOUND 样本、跨用户 403），`npm run build` 通过 |
| 2026-12-01 | 建立 `BUG_TRACKER.md`：登记 P4b、F08、管理端、AI、文档与测试数据类残余问题，改为按阶段自主推进并统一在 bug 文档暂存遗留项 |
| 2026-12-01 | 完成 P6 管理端：新增 `/api/admin/**` 五组接口（用户、药品、成分/过敏原、规则审核、统计）与 `knowledge_audit_log` 审计；新增 `/admin` 五页面与 ADMIN 路由守卫；18 条管理端单测，`mvn test` 63/63 通过；8084 真实接口闭环通过（403/401、审核前 UNKNOWN → 审核后 MATCHED/HIGH、驳回、禁止停用自己）；`npm run build` 通过。管理端浏览器验收见 BUG-012 |
| 2026-12-01 | 按 `BUG_TRACKER` 集中修复：无效 drugId 改为 404 明确提示（BUG-011）；JWT 过滤器校验账号状态与数据库角色（BUG-013）；成分/过敏原新增编辑接口与页面（BUG-016）；CORS 允许本地任意端口、Vite 代理支持 `VITE_API_TARGET`（BUG-007）；5174 浏览器实测管理端 5 页与记录页新增/编辑/删除（BUG-004/012）。`mvn test` 71/71、`npm run build` 通过。BUG-001/003 双账号家属链路仍待浏览器验收 |
| 2026-12-01 | 按用户确认清理测试数据：删除 `famtest`(11)、`fammember`(12)、档案 8、授权 2 及 BUG-014 冒烟药品/规则/筛查/审计，复核计数为 0；将 `admin` 密码重置为 `123456` 并验证登录；在 8080 启动最新后端，管理端经 5173 代理访问 `/api/admin/**` 返回 200，「系统内部错误」已消除 |
| 2026-12-02 | 管理端概览新增 ECharts 饼图：`/api/admin/stats` 增加 `rejectedRuleCount` 与 `medium/low/unknownRiskScreeningCount`；新增 `AdminStatPie.vue`（模块化引入、空数据处理、resize/dispose），概览页展示「规则审核分布 / 筛查风险分布 / 用户账号状态」三个饼图，配色沿用 BLISTER 风险色。`mvn test` 通过、`npm run build` 通过；8084/5174 实测三个饼图 canvas 渲染、统计卡片同源、控制台无错误。IDEA 8080 进程需重启加载新统计字段 |
| 2026-12-02 | 管理端新增「用药记录」模块：新增 `GET /api/admin/medications`，跨档案分页返回用药记录、档案与所有者信息，并汇总关联反应（条数、最高严重程度、最近反应时间与症状）；支持用药开始日期范围、药品名称、反应类型（严重程度 LOW/MEDIUM/HIGH/UNKNOWN）筛选。前端新增 `/admin/medications` 页面、API、导航与概览入口。新增 4 条单测，`mvn test` 75/75 通过；`npm run build` 通过；8084 真实接口验证时间/药名/反应类型筛选与 400 参数校验，5199 浏览器实测列表与轻度空状态、控制台无错误 |
| 2026-12-02 | 补充管理端基础数据：新增幂等脚本 `scripts/supplement_reference_and_rules.sql`，成分 203 条（ACTIVE 158 / EXCIPIENT 45）、过敏原 122 条（FOOD 49 / OTHER 32 / DRUG 41）、成分-过敏原规则 70 条（新增 67 条全部 PENDING），登记 WHO/IUIS、COMPARE、AllergenOnline v24、Allergome、Allergenia 五个权威来源；过敏原描述采用 Ara h 1、Bos d 4、Gal d 1、Der p 1、Bet v 1 等官方命名。脚本重复执行计数不变；8080 真实接口验证成分/过敏原/待审核规则分页与关键词筛选，stats 计数一致。未修改数据库结构，未删除既有数据 |
| 2026-12-02 | 阶段九系统测试完成（验收通过）：后端单测 76/76、前端构建通过、真实接口回归 53/53（认证/越权/核心链路/用药/家属/AI/管理端/边界）、数据库一致性核查通过、用户端结果页与记录页、管理端概览与用药记录、家属共享档案 6 个页面浏览器验收通过；修复 3 个 P2 缺陷（非法日期 500、共享档案权限视角、管理端表格溢出）并复测；测试数据已清理。交付 `scripts/verify_system_test.ps1` 与 `docs/testing/TEST_REPORT.md` |
| 2026-12-02 | 交付《界面设计文档》：`docs/interface-design/药安鉴_界面设计文档.docx`（1.9 MB、33 页、9 章），含用户端 10 节、管理端 6 节、功能文档 F01–F10、状态文案、权限安全、响应式与附录；17 张截图取自已运行的 8080 + 5199，长页按区块拆分；Word 导出 PDF 逐页墨量检测无空白页 |
| 2026-12-02 | 顶部导航新增「AI 助手」：新页面 `/assistant`、导航第 5 项与移动标签栏第 5 项；后端新增 `/api/assistant/status`、`/api/assistant/chat`，先检索本地药品/过敏原/已审核规则，可选按档案只读比对（`ScreeningService.evaluate`，不落库），配置 `AI_API_KEY` 时调用 OpenAI 兼容模型，未配置或失败自动降级为知识库模板。`mvn test` 76/76、`npm run build` 通过；真实接口覆盖完整药名/简称/过敏原/无知识条目/400/401，请求前后筛查总数不变；1440/390 浏览器无溢出、控制台无错误 |
| 2026-12-03 | 《界面设计文档》V1.1：新增 3.10 AI 助手（默认与回答两张真实截图）、3.11 移动端适配顺延，同步导航、权限矩阵、F11、路由、接口、截图索引与版本记录；重截 `assistant-*.png` 与更新后的 `mobile-search.png`。`keepNext` 修正孤立标题；Word 导出 PDF 37 页、逐页墨量检测无空白页 |
| 2026-12-03 | 完成 AI 助手阶段一「项目分析与总体架构设计」（未编码）：交付 `docs/ai-assistant/` 下 5 份设计与评估文档 + 总体架构 SVG；确认知识图谱 + 混合 RAG + LLM + 单 Agent + 独立规则引擎架构，第一版不引入 Neo4j/向量库/Redis/Spring AI；记录现有 AI 助手能力边界、文档与代码差异、过敏史外发风险与部署待确认项。等待人工审核 |
| 2026-12-03 | 完成 AI 助手阶段二「药物知识库与知识图谱开发」：新增 V002 迁移（8 张知识表 + 版本表，29 表），实现药品/成分/过敏原/类别/反应/证据/说明书模型；新增 10 个 `/api/knowledge/**` 只读接口与 CSV/XLSX 导入（校验、重复识别、错误导出、批次统计、单事务）；新增 11 个单测，全量 `mvn test` 87/87；真实接口集成脚本 16/16 通过，测试数据已清理。待人工验收 |
| 2026-12-03 | 完成 AI 助手阶段四「大模型服务与 AI 基础问答」：V004 迁移新增会话/消息表（34 表）；`llm` 包实现 `LlmProvider` 统一接口 + DeepSeek 客户端（JDK HttpClient、SSE 解析、错误映射）+ 重试与降级；`prompts.yml` + `PromptRegistry` 独立管理六类场景 Prompt；会话 CRUD、归属校验（越权 404）与多轮上下文（8 轮/400 字截断）；`POST /api/ai/chat` + SSE 流式（meta→delta*→done/error，Connection: close 修复终止分块）；回答统一 answer/citations/relatedDrugs/riskResult/warning/conversationId，riskResult 仅由规则引擎产生；Key 仅经环境变量注入。新增 27 个单测，全量 `mvn test` 143/143；`scripts/verify_ai_chat.ps1` 真实接口 34/34（真实 DeepSeek 多轮、无效 Key 降级、注入、SSE curl 退出码 0）。测试会话已清空。待人工审核 |
| 2026-12-03 | 交付 `docs/ai-assistant/AI_ASSISTANT_HANDOVER.md`：整理项目整体进度/结构与 AI 助手子项目（阶段一~四交付、代码包结构、AI 接口清单、34 表、红线、阶段五七工具→现有服务复用映射、运行命令与 143/143、16/16、20/20、34/34 验证基线），供接手 Agent 快速接力开发阶段五（单 Agent + 受控工具调用，用户规范已附于交接文档第 9 节） |
| 2026-12-03 | 完成 AI 助手阶段五「药物过敏 AI Agent 开发」：V005 迁移新增 `ai_tool_call_log`（工具审计：会话/用户/工具名/脱敏参数/状态/错误/耗时）与 `agent_pending_write`（待确认写入草稿），`ai_conversation_message` 增 `tool_calls_json`（34→36 表）；新增 `agent` 包：`AgentTool` 统一接口 + `ToolRegistry` 白名单 + 7 个业务工具（药品查询/个人过敏档案/药物成分/风险筛查/知识库检索/用药记录整理/过敏反应记录整理），全部复用既有 kg/RAG/规则引擎/档案/用药服务；`AgentOrchestrator` 确定性调度（紧急短路→确认写入→注入防护→实体识别→意图路由→白名单→参数/权限校验→超时 3s/单请求 ≤5 次→审计→风险一致性→LLM 解释），模型不选工具不填风险，写操作两段式（草稿→用户确认→真实写入）；风险四态映射（明确匹配/需核实/未发现已知匹配≠安全/信息不足）；接口 `POST /api/ai/agent/chat`、`/chat/stream`（SSE）、`GET /tools`、`GET /audit`、`GET /api/admin/agent/audit`；prompts.yml 新增 agent 模板，`app.agent` 安全配置，后端升级 0.6.0。新增 30 个单测覆盖 12 类场景（单/多工具、多轮追问、参数错误、工具失败、越权档案、改他人档案、模型伪造工具、提示词注入、引擎与模型冲突、未确认写入、紧急场景），全量 `mvn test` 173/173；`scripts/verify_agent.ps1` 真实接口 48/48（含草稿→确认→真实写入→清理、跨用户 DENIED、审计核对）。**完成后停止，等待人工验收** |
| 2026-12-03 | 按用户要求提交本地与远程仓库：`.gitignore` 补充工作区临时目录与非本项目文件（600 个文件入库）；`feature/stage-4-frontend` 推送 origin 并 `develop` 快进至 `22abf66`（阶段 5-9 + AI 助手阶段一~五全部成果）。随后启动阶段六 |
| 2026-12-03 | 完成 AI 助手阶段六「Vue 3 AI 助手前端开发与业务集成」：后端 V006 迁移增 `risk_details_json`/`evidence_json`（36 表不变，消息表增两列），`AgentReplyView` 增 `riskDetails`/`evidence`/工具调用明细 data，`MessageView` 同步暴露历史风险卡片与证据，版本 0.7.0（`mvn test` 173/173 保持全绿）；前端重写 `AssistantView.vue`（对话首页：欢迎语/常见问题/药品查询与风险筛查快捷入口/输入框/对话历史入口；对话界面：流式输出/Markdown（marked+DOMPurify 消毒）/复制/重新生成/停止生成/错误重试/历史会话切换）、新增 `components/assistant/RiskResultCard.vue`（四态风险卡片：命中成分/关联过敏原/依据/来源/需核实信息/「未命中≠安全」）、`EvidencePanel.vue`（可展开证据：来源/标题/片段/审核状态）、`ConfirmCard.vue`（待确认内容展示→明确确认→已写入/失败结果）、`api/ai.js`（统一封装：Agent chat/SSE fetch 流式（AbortController 停止、180s 超时、断线错误重试）/会话 CRUD/工具列表/审计）、`utils/markdown.js`（XSS 消毒）；vitest 前端测试 25/25（SSE 解析 6、Markdown 消毒 4、风险卡片 5、证据 3、确认卡片 5）；`npm run build` 通过；浏览器验收三组全过（首页六元素、流式对话与工具摘要、风险卡片四要素、证据展开、待确认→确认写入 WRITE SUCCESS、历史抽屉与切换、控制台无报错、390px 断点样式核实无横向溢出）；测试数据已清理（会话/审计/草稿/用药记录归零）。**完成后停止，等待人工验收** |
| 2026-12-03 | 阶段六代码提交并推送远程仓库：提交 `64b7489`（V006 迁移、后端 riskDetails/evidence 扩展、前端页面与三组件、API/SSE 封装、vitest 测试与文档，共 26 个文件）；`feature/stage-4-frontend` 与 `develop`（快进 `22abf66..64b7489`）均推送 origin 成功。工作区干净，等待人工验收 |
| 2026-12-03 | 「开发前构思说明」规则写入必读文档 `.trae/skills/project-handover/SKILL.md` §1b：每次功能开发前必须先说明方案、技术选型、环境配置、新建/修改文件及位置、技术原理，再进入编码 |
| 2026-12-03 | 完成 AI 助手阶段七「全链路测试与安全验收」（验收通过）：真实接口断言 **169/169**——`mvn test` **174/174**、`verify_agent` 48/48（0.7.1 回归）、`verify_knowledge_graph` 16/16、`verify_ai_chat` 34/34、`evaluate_rag` 20/20（Recall@5=1.0、MRR=1.0、P95=137ms，阈值对比 0.05/0.10/0.20/0.30 后保留默认 0.10）、`verify_stage7` **35/35**（医疗 M01-M10 15 断言 + 安全 S01-S09 + 性能 P01-P08 实采 + 异常）、`verify_stage7_exceptions` **16/16**（LLM 不可达/错误 Key/无 Key/Embedding 不可达故障注入，规则引擎均不受影响）。发现并修复唯一产品缺陷 **BUG-020**（P2：缺必填参数 500→400，`GlobalExceptionHandler`，版本 **0.7.1**，含单测+S09 回归）；P0=0、P1=0。性能实采：药品查询 P95=57ms、LLM P95≈1.7s、并发 20 错误 0、内存 <700MB。测试数据清理：TEST-KG 残留物理删除（含 1 篇污染索引的 APPROVED 文档）、236 条测试会话软删除，`TEST-%` 归零。交付 `docs/testing/AI_TEST_PLAN/AI_TEST_REPORT/AI_SECURITY_REVIEW/AI_MEDICAL_SAFETY_REVIEW.md` + 明细 JSON + 2 个可重复验证脚本；覆盖缺口与已知限制登记 BUG-021/022。**阶段七结束按要求停止，不部署** |
| 2026-12-03 | 完成 AI 助手阶段八「云服务器部署」（部署实测验收通过）：确认仓库 `http://106.53.194.250:90/202401020204/AllergyLLM.git` 与服务器阿里云 ECS 101.37.241.65（Alibaba Cloud Linux 3，2vCPU/1.8GB+2GB swap，ssh 别名 xiaomi-server），固定事实写入必读文档 SKILL.md §〇。后端升级 **0.8.0**（引入 actuator 健康检查、移除 JWT 默认密钥、新增 application-prod.yml、CORS 环境变量化）；前端支持 `/yaoanjian/` 子路径构建。交付 `deploy/` 全套（Dockerfile x2、docker-compose.prod.yml、宿主 nginx 增量片段、.env.example、init+V002-V007 迁移、知识种子 gz、server-setup/deploy/backup/restore/healthcheck/init-accounts 脚本、本地 upload/smoke-test）与 `docs/deployment/` 四份文档。生产三容器（mysql:8.0.34 仅内网 / backend / nginx）healthy，公网 `http(s)://101.37.241.65/yaoanjian/` 上线检查 **16/16** 通过（登录/健康/药品/DeepSeek 真实调用/RAG/Agent+审计/越权 401-403-404/筛查 MATCHED-HIGH/SSE done/HTTPS）；36 表、知识种子与本地逐表一致（139 药/203 成分/122 过敏原/101 文档/1185 分段）；备份 cron + 独立库恢复演练（8 表行数相等）+ 回滚演练通过；日志密钥 0 泄露；MiShop/TCM 共存服务回归正常。修复 BUG-023（P1 schema 漂移→V007）、BUG-024（P2 dash 健康检查）、BUG-025（P2 restore.sh 引号）；已知限制如实登记（自签名 IP 证书无域名 HTTPS、备份同盘无异地、1.8GB 共享内存、本地哈希嵌入）。本地提交 `9aac98b`（55 文件），**推送与 tag v1.0.0 待用户确认**；按要求阶段八结束后停止 |
