# 当前交接上下文（CURRENT_CONTEXT）

> 更新时间：2026-12-03
> 当前阶段：AI 助手阶段一~八**全部完成**（2026-12-03）。阶段七全链路测试验收通过（169/169，P0=0）；**阶段八云服务器部署已完成并实测验收**（后端 **0.8.0**，Docker Compose 三容器上线阿里云 101.37.241.65，公网上线检查 16/16，备份恢复/回滚演练通过，见 `docs/deployment/DEPLOYMENT_ACCEPTANCE.md`、DEC-034）。课程阶段十的「文档整理与答辩」未开始；Git 推送与 tag v1.0.0 待用户确认。按要求阶段八结束后停止
> 权威依据：`PROJECT_OVERVIEW.md`、`PROJECT_PROGRESS.md`、本文件、`DEVELOPMENT_LOG.md`、`BUG_TRACKER.md`
> 系统名称：**药安鉴**（2026-11-29 由「药安查」更名）

## A. 一句话现状

项目 Vue 3 前端（用户端 8 路由 + 管理端 6 页面）已按 BLISTER 原型完成，保留 Spring Boot、MySQL、JWT 与全部业务逻辑。2026-12-01 依次补齐 F08 用药/反应记录、P4b 家属绑定、P5 AI 辅助建议与 P6 管理端：管理员可完成「新增药品 → 关联成分 → 审核规则 → 用户端生效」闭环；2026-12-02 管理端概览增加 ECharts 饼图并新增跨档案「用药记录」查询页；同日完成阶段九系统测试：后端单测 76/76、真实接口回归 53/53、数据库一致性核查与 6 个页面浏览器验收全部通过，修复 3 个 P2 缺陷，报告见 `docs/testing/TEST_REPORT.md`。同日交付《界面设计文档》`docs/interface-design/药安鉴_界面设计文档.docx`（V1.1：37 页、9 章、19 张真实运行截图，已含 AI 助手页，见 DEC-023/025）。2026-12-02 新增顶部导航「AI 助手」：本地知识库检索 + 规则引擎只读比对，可选外部大模型改写，未配置或调用失败时自动降级为知识库模板（DEC-024）。2026-12-03 完成 AI 助手阶段一「项目分析与总体架构设计」（5 份文档 + 架构图，待人工审核，**未编码**），目标架构为知识图谱 + 混合 RAG + LLM + 单 Agent + 独立规则引擎，见 `docs/ai-assistant/`。2026-12-03 完成 AI 助手阶段二「药物知识库与知识图谱开发」：V002 迁移新增 8 张知识表，10 个 `/api/knowledge/**` 查询接口，CSV/XLSX 导入与错误导出，11 个单测与 16 项真实接口集成断言。同日完成 AI 助手阶段三「药物知识混合 RAG 检索系统」：V003 迁移新增 RAG 文档/分段/版本表，文档上传/解析/清洗/分段/元数据/版本/审核，101 篇种子文档/1185 个分段；BM25 + 向量 + RRF + 图谱增强 + 证据不足与矛盾提示；`POST /api/rag/search`、`GET /api/rag/status` 与 8 个管理端接口；20 条领域测试集 **20/20**、Recall@5=1.0、MRR=1.0、准确率=1.0、P95=128ms。同日完成 AI 助手阶段四「大模型服务与 AI 基础问答」：DeepSeek 接入（Key 仅环境变量、可配置模型/地址/超时、重试与降级）、六类场景 Prompt 独立管理（`prompts.yml`）、V004 会话与消息表、会话 CRUD 与归属校验、`POST /api/ai/chat` 与 SSE 流式 `/api/ai/chat/stream`、回答统一返回 answer/citations/relatedDrugs/riskResult/warning/conversationId；新增 27 个单测（全量 **143/143**），`scripts/verify_ai_chat.ps1` 真实接口 **34/34**（含真实 DeepSeek 多轮问答、无效 Key 降级、注入、SSE），**待人工审核**。同日完成 AI 助手阶段五「药物过敏 AI Agent」：V005 迁移新增工具审计表 `ai_tool_call_log` 与待确认写入草稿表 `agent_pending_write`（数据库 **36 表**），`agent` 包实现 `AgentTool` 统一接口 + `ToolRegistry` 白名单 + 7 个业务工具（药品查询/个人过敏档案/药物成分/风险筛查/知识库检索/用药记录整理/过敏反应记录整理）+ `AgentOrchestrator` 确定性调度（紧急短路、确认写入、注入防护、意图路由、超时/限额、审计、风险一致性）+ 待确认写入两段式流程；接口 `POST /api/ai/agent/chat`、`/chat/stream`（SSE）、`GET /tools`、`GET /audit` 与 `GET /api/admin/agent/audit`；后端升级 **0.6.0**。新增 30 个单测覆盖 12 类场景，全量 `mvn test` **173/173**；`scripts/verify_agent.ps1` 真实接口 **48/48**（筛查 MATCHED/HIGH 来自规则引擎、草稿→确认→真实写入→清理、跨用户档案 DENIED、紧急短路、审计核对、SSE），**等待人工验收**。同日完成 AI 助手阶段六「Vue 3 AI 助手前端开发与业务集成」：后端 V006 迁移新增 `risk_details_json`/`evidence_json` 两列（版本 0.7.0，`mvn test` 173/173）；前端重写 `/assistant`（对话首页 + 流式对话 + 历史会话抽屉），新增 `RiskResultCard`（四态风险卡片）、`EvidencePanel`（可展开证据）、`ConfirmCard`（待确认写入）三组件与 `api/ai.js`（SSE fetch 流式：停止/超时/断线重试）、`utils/markdown.js`（marked + DOMPurify 消毒）；vitest 前端单测 **25/25**、`npm run build` 通过；浏览器验收三组全过（流式回答与工具摘要、风险卡片四要素、证据展开、草稿→确认写入 WRITE SUCCESS、历史切换、控制台无报错、390px 断点无溢出）；测试数据已清理，**等待人工验收**。部署与答辩材料尚未完成；阶段残余问题统一登记在 `BUG_TRACKER.md`。

2026-12-03 完成 AI 助手阶段七「全链路测试与安全验收」：`mvn test` **174/174**、`verify_agent` **48/48**（0.7.1 回归）、`verify_knowledge_graph` 16/16、`verify_ai_chat` 34/34、`evaluate_rag` **20/20**（Recall@5=1.0、MRR=1.0、P95=137ms；阈值 0.05/0.10/0.20/0.30 对比后保留默认 0.10）、`verify_stage7` **35/35**（医疗 M01-M10 / 安全 S01-S09 / 性能实采 / 异常）、`verify_stage7_exceptions` **16/16**（LLM 不可达/错误 Key/无 Key/Embedding 不可达故障注入，规则引擎均不受影响），真实接口断言合计 **169/169**。唯一产品缺陷 **BUG-020**（P2，缺必填参数 500→400）已修复并回归，后端升级 **0.7.1**；P0=0、P1=0。测试数据已清理（TEST-KG 残留物理删除、236 条测试会话软删除、`TEST-%` 归零）。交付 `docs/testing/AI_TEST_PLAN.md`、`AI_TEST_REPORT.md`、`AI_SECURITY_REVIEW.md`、`AI_MEDICAL_SAFETY_REVIEW.md` 与明细 JSON；覆盖缺口/已知限制登记 BUG-021/022。「开发前构思说明」规则已写入 `.trae/skills/project-handover/SKILL.md` §1b。**阶段七结束按要求停止，不部署**（DEC-033）。

2026-12-03 完成 AI 助手阶段八「云服务器部署」（DEC-034）：确认仓库 `http://106.53.194.250:90/202401020204/AllergyLLM.git` 与服务器阿里云 ECS **101.37.241.65**（Alibaba Cloud Linux 3，2vCPU/1.8GB+2GB swap，ssh 别名 `xiaomi-server`；与 MiShop/TCM 共存，增量接入不破坏既有服务），固定事实已写入必读文档 SKILL.md §〇。后端升级 **0.8.0**（actuator 健康检查、移除 JWT 默认密钥、application-prod.yml、CORS 环境变量化），前端支持 `/yaoanjian/` 子路径。生产 `/opt/yaoanjian` 三容器（mysql:8.0.34 仅内网 / backend / nginx）全部 healthy，公网 **`http://101.37.241.65/yaoanjian/`** 与 **`https://101.37.241.65/yaoanjian/`**（自签名 IP 证书，无域名）上线检查 **16/16** 通过；36 表、知识种子与本地逐表一致；备份 cron + 独立库恢复演练（行数比对）+ 回滚演练通过；日志密钥 0 泄露；共存服务回归正常。部署期修复 BUG-023（P1，drug 表 8 字段 schema 漂移→V007 迁移）、BUG-024（P2，dash 不支持 /dev/tcp 健康检查）、BUG-025（P2，restore.sh 引号）。已知限制：无域名 HTTPS、备份同盘无异地、1.8GB 共享内存、本地哈希嵌入（BUG-021/022 承接）。交付 `deploy/` 全套与 `docs/deployment/` 四份文档 + 冒烟明细 JSON。本地提交完成，**推送与 tag v1.0.0 待用户确认**；按要求阶段八结束后停止。

## B. 运行与验证环境

- 前端：`frontend/`，Vite 开发服务，当前实例 `http://127.0.0.1:5199/`。
- 后端：最新构建 `backend/target/allergy-platform-0.8.0.jar`（阶段八部署版：actuator + 无 JWT 默认密钥 + prod profile）。日常开发由 IDE `AllergyApplication` 运行配置启动 8080（DEC-032：命令行 jar 与 IDE 二选一，不占用 8080）；前端 5199 代理指向 8080。IDE 进程如早于 0.8.0 编译需重启。
- **生产环境（2026-12-03 上线）**：`ssh xiaomi-server` → `/opt/yaoanjian`；访问 `http(s)://101.37.241.65/yaoanjian/`（HTTPS 自签名 IP 证书）；API 前缀 `/yaoanjian/api`，健康检查 `/yaoanjian/actuator/health`。生产密钥仅在服务器 `/opt/yaoanjian/.env`（600，不入仓库/文档）；生产账号 admin/demo 口令由用户另行保管（部署会话已单独告知）。运维命令见 `docs/deployment/SERVER_OPERATIONS.md`；**严禁破坏共存服务 MiShop/TCM**。
- 数据库：本机 MySQL 8.0.34，库 `allergy_llm`（36 表：20 原有 + 8 知识图谱 + 1 知识版本 + 2 RAG + 1 RAG 版本 + 2 AI 会话 + 2 Agent 审计/草稿；`ai_conversation_message` 含 risk_result/risk_details/evidence/tool_calls 四类 JSON 快照列）。
- 后端启动必须注入环境变量，**密码不写入仓库、不写入本文档**；本机默认 JDK 命令异常，需使用 `C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe`：

```powershell
$env:DB_PASSWORD="<用户本地提供>"
$env:JWT_SECRET="<至少 32 字符的随机串>"
# 可选：配置外部 AI 模型；不配置时自动使用本地规则模板
# $env:AI_BASE_URL="https://api.openai.com/v1"
# $env:AI_API_KEY="<模型服务密钥>"
# $env:AI_MODEL="gpt-4o-mini"
# $env:AI_TIMEOUT_MS="8000"
# 可选：配置 RAG Embedding；不配置时使用 local-hash-ngram-v1 兜底
# $env:AI_EMBEDDING_BASE_URL="https://api.siliconflow.cn/v1"
# $env:AI_EMBEDDING_API_KEY="<Embedding 服务密钥>"
# $env:AI_EMBEDDING_MODEL="BAAI/bge-m3"
# $env:AI_EMBEDDING_VERSION="2024-01"
# 可选：配置基础问答大模型（DeepSeek）；Key 只能通过环境变量注入，不写入仓库
# $env:LLM_API_KEY="<DeepSeek API Key>"
# $env:LLM_BASE_URL="https://api.deepseek.com/v1"
# $env:LLM_MODEL="deepseek-chat"
# 未配置 LLM_API_KEY 时基础问答自动降级为本地知识模板
C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe -jar backend\target\allergy-platform-0.8.0.jar
```

- 前端启动：

```powershell
cd frontend
npm run dev -- --host 127.0.0.1 --port 5173
```

- 验证账号：`user / 123456`（`profileId=7`，档案「我的过敏档案」）。2026-11-29 验证时在该档案写入一条**测试用**过敏记录：青霉素类（重度、医生已确认、临床记录、备注「验收测试数据」）。
- 验证用筛查样本：#12 阿莫西林胶囊 → MATCHED / HIGH（命中）；此前的 #11 为 MATCHED / UNKNOWN（未命中）。

## C. 技术栈与目录

- 前端：Vue 3 + Vite + Vue Router + 自定义 reactive store + Axios + Element Plus。
- 后端：Spring Boot 3.2 + MyBatis-Plus + MySQL + JWT。
- 关键目录：
  - `frontend/src/styles/tokens.css`：BLISTER Token（纸、墨、铝箔、处方红；旧变量名到新值的兼容映射）。
  - `frontend/src/styles/ledger.css`：全局重置、顶栏、按钮/输入/标签/印章、抽屉、Element Plus 映射、响应式与打印。
  - `frontend/src/components/BlisterBoard.vue`：药板组件（有效成分/辅料分组、动态列宽、stagger 入场、命中冲压、gapcell）。
  - `frontend/src/components/`：`AppLayout.vue`、`ToolDrawer.vue`、`SpectrumBar.vue`、`ScanRitual.vue`、`AllergenModal.vue`、`DoseIcon.vue`、`AppIcon.vue`、`RiskGauge.vue`（已不被结果页使用）。
  - `frontend/src/views/`：登录、同意、档案、查药、候选、结果、记录。
  - `docs/design/design-system.md`：当前 BLISTER 设计系统；`docs/design/archive/` 与 `reference/v1.2/`：历史资料（仅追溯）。

## D. 路由与页面职责

| 路由 | 页面 | 说明 |
| --- | --- | --- |
| `/login` | 登录 / 注册 | 账号密码 + JWT；协议勾选；左侧问题句 + 右侧纸面表单 |
| `/consent` | 敏感信息单独同意 | 同意书编号、处理规则、签署位；状态存 `localStorage['allergy.consent.v1']` |
| `/profile` | 我的过敏档案 | 档案抬头 + 已核验大数字 + 四列过敏清单 + 诚实提示 + 档案变更 + 最近筛查 / 家庭档案成员管理（生成邀请码、粘贴接受、VIEW/EDIT 权限切换、移除与退出共享） |
| `/search` | 查药 | 左大标题 + Rx 搜索条 + 最近关键词；右过敏档案卡与本月统计；下最近筛查三行台账 |
| `/candidates` | 候选药品 | 剂型/厂商索引筛选、平铺台账、同名多规格提示、上次筛查结论 |
| `/common-drugs` | 常见药品 | 本地药库分页列表、关键词筛选、整行进入详情、手动页码跳转与越界提示 |
| `/assistant` | AI 助手 | 顶部导航第 5 项；对话检索本地药品/过敏原/已审核规则，可按当前档案只读比对；展示依据引用、模型来源与降级提示；不写入筛查记录 |
| `/drugs/:id` | 药品详情 | 本地药品基本信息、说明书字段、图片与来源；未获得的数据留空 |
| `/result/:id` | 筛查结果 | 药品抬头 + 左侧药板（有效成分/辅料）+ 右侧 sticky 结论栏 + 判定依据表 + AI 辅助建议（解释/替代方向/就医提醒/应急处理，可降级）+ 药品信息 |
| `/records` | 用药与反应记录 | 用药记录与反应日志的录入、编辑、删除与分页列表；筛查台账、复诊摘要、近 90 天统计 |
| `/admin/overview` | 管理端概览 | 用户、档案、药品、成分、过敏原、规则与筛查统计卡片；ECharts 饼图（规则审核分布、筛查风险分布、用户账号状态） |
| `/admin/users` | 用户管理 | 用户分页、关键词/角色/状态筛选、启用与停用（禁止停用自己、保留至少一个管理员） |
| `/admin/drugs` | 药品与成分 | 药品分页/新增/编辑、药品-成分关联与取消关联 |
| `/admin/rules` | 规则审核 | 规则筛选、新建待审核规则、通过/驳回并填写原因 |
| `/admin/medications` | 用药记录 | 跨档案用药记录分页；按用药开始日期、药品名称、反应类型（严重程度）筛选；展示档案所有者、用药状态与反应汇总 |
| `/admin/reference` | 基础数据 | 成分与过敏原分页查询、新增与编辑（名称唯一、类型/类别/状态校验） |
| 旧路径 | 重定向 | `/profiles`、`/drugs`、`/screen`、`/screenings/:id`、`/assistant` 均重定向到新路由 |

## E. 当前设计系统摘要（BLISTER v5）

- 方向：骨白纸 `#F2EFE6` + 4px 网点 + 哑光铝箔药板 + 处方红 `#B32E24`；最大圆角 5px，无玻璃、无彩色渐变、无大投影。
- 字体：标题与结论用宋体（Songti SC / STSong / SimSun），正文 PingFang / 微软雅黑，编号与元信息 IBM Plex Mono。
- 结构：区块以 1px / 2px 墨线分隔；结论用斜置双线处方章；表格与台账以横线组织，不用卡片阴影。
- 药板编码：大小=地位（有效 58% / 辅料 42%）；红=命中、琥珀=交叉、银=未命中、灰+45°斜纹=未录入；辅料整组缺失渲染整行 `.gapcell`。
- 文案红线：未命中 ≠ 安全；不可判定 ≠ 通过；低风险 ≠ 可随意服用；交叉反应不代表必然发生。
- 无障碍：保留风险文字/图形/颜色多重编码、可见焦点、移动端触控目标。

## F. 已实现功能与真实边界

已实现（真实接口）：

- 登录 / 注册、JWT 会话、路由守卫。
- 敏感信息单独同意记录。
- 档案列表 / 创建 / 重命名 / 切换；过敏记录增删改、完整度、档案变更记录（由真实过敏记录生成，不伪造版本号）。
- 药品关键词搜索、候选筛选、发起筛查、结果四态（高/中/低/未完成）、药板成分编码、命中依据、交叉链路、来源弹窗。
- 筛查记录分页、近 90 天统计、复诊摘要复制（含过敏史、筛查、用药与反应）、最近查看风险标尺。
- 用药记录：新增 / 编辑 / 删除、剂量频次、起止日期、CURRENT/COMPLETED/STOPPED 状态、分页加载。
- 过敏反应日志：关联用药记录自动带出药名、发生时间、症状描述、严重程度、后续情况、来源、增删改与分页。
- 记录页写操作按档案权限控制：OWNER / EDIT 可写，只读共享档案隐藏操作并提示。
- 家属绑定：档案所有者生成无状态 JWT 邀请码并设置 VIEW/EDIT；家属粘贴邀请码加入；所有者查看成员、切换权限、移除成员；被授权家属可退出共享；成员列表按视角过滤。
- AI 辅助建议：`GET/POST /api/screenings/{id}/advice`；未配置外部模型时由本地规则模板生成「解释 / 替代药物方向 / 就医提醒 / 应急处理」四段内容，配置 `AI_API_KEY` 后调用 OpenAI 兼容接口，超时或失败自动降级；调用记录写入 `ai_advice_record`，仅含药品与规则结果。
- 管理端：`/api/admin/**` 提供用户分页与启停、药品分页/新增/编辑、药品-成分关联、成分与过敏原查询、规则列表/新建/审核、概览统计、跨档案用药记录查询；知识库写操作写入 `knowledge_audit_log`（前后快照 + 操作人 + 原因）；`/admin` 路由由 `meta.requiresAdmin` 与 `roleCode==='ADMIN'` 双重守卫。
- AI 助手：`GET /api/assistant/status`、`POST /api/assistant/chat`；先检索本地药品/过敏原/已审核规则，提供 `profileId` 时复用 `ScreeningService.evaluate` 做只读比对（不落库）；配置 `AI_API_KEY` 时调用 OpenAI 兼容模型改写，未配置或失败自动降级为知识库模板；回答附规则引擎依据与「不构成诊断」声明。
- 混合 RAG：`POST /api/rag/search` 返回 documents/entities/relations/evidence/confidence/insufficientEvidence；BM25（中文二元组 + 实体精确加权）+ 向量余弦 + RRF 融合 + 图谱增强；普通用户仅检索 APPROVED 文档与关系，管理员可 `includeUnreviewed=true` 查看待审核数据；无证据明确返回 `insufficientEvidence=true`。文档管理端点：上传/列表/详情/审核/停用/种子/重建向量（仅 ADMIN）。当前实际 Embedding 为 `local-hash-ngram-v1` 兜底，生产推荐 `BAAI/bge-m3`。
- AI 基础问答：`POST /api/ai/chat`（非流式）与 `POST /api/ai/chat/stream`（SSE：meta→delta*→done/error）；复用 RAG 证据组织上下文，六类场景 Prompt（`prompts.yml`），DeepSeek 调用失败自动降级本地知识模板（`fallback=true`）；返回 answer/citations/relatedDrugs/riskResult/warning/conversationId；`riskResult` 仅在显式传 `profileId`+`drugId` 时由规则引擎只读筛查产生，模型不得自填。会话接口：`/api/ai/conversations` 新建/列表/消息/删除，归属校验越权 404。
- 界面模式（默认/完整）、导航收起/恢复、移动底部标签栏；用户端与管理端顶栏统一 56px、选中墨底 + 字号放大 + 点击轻微震动；移动底部标签栏改为 5 项（档案/查药/药库/记录/助手），工具入口保留在顶栏。

明确未接入（页面必须如实标注，不得造假）：

- AI 未配置外部模型时，结果页如实标注「本地规则模板（未配置外部模型）」，不冒充模型输出。

本地联调说明：Vite 代理默认指向 8080，可用 `VITE_API_TARGET=http://127.0.0.1:8084 npm run dev` 指向独立后端；后端 CORS 已允许 localhost 任意端口。

## G. 后端接口现状

- `/api/auth/login`、`/api/auth/register`
- `/api/profiles`（列表/创建/更新/删除）、`/api/profiles/{id}/allergies`（增删改查）
- `/api/allergens`（搜索/列表）
- `/api/drugs`（分页搜索、详情、说明书来源）
- `/api/screenings`（发起筛查、分页列表、详情与明细快照）
- `/api/screenings/{id}/advice`（GET 读取最近一次 AI 建议、POST 生成；需档案读权限）
- `/api/assistant/status`（模型配置状态与建议问题）、`/api/assistant/chat`（知识库检索 + 规则只读比对 + 可选模型改写；`profileId` 可选，越权档案返回 403）
- `/api/rag/search`（混合 RAG 检索）、`/api/rag/status`（模型/文档/阈值状态）
- `/api/admin/rag/sources`（可用知识来源）、`/api/admin/rag/documents`（上传/列表）、`/api/admin/rag/documents/{id}`（详情/停用）、`/api/admin/rag/documents/{id}/review`（审核）、`/api/admin/rag/seed`（种子文档）、`/api/admin/rag/reindex`（重建向量）
- `/api/ai/status`（模型配置）、`/api/ai/chat`（非流式问答）、`/api/ai/chat/stream`（SSE 流式）、`/api/ai/conversations`（新建/列表）、`/api/ai/conversations/{id}/messages`（历史）、`DELETE /api/ai/conversations/{id}`（结束）
- `/api/profiles/{profileId}/medications`（用药记录分页、新增、更新、删除）
- `/api/profiles/{profileId}/reactions`（反应日志分页、新增、更新、删除，可按 medicationId 过滤）
- `/api/family/invite`（生成邀请码）、`/api/family/accept`（接受邀请）、`/api/family/members`（成员列表）、`/api/family/members/{accessId}`（撤销/退出）、`/api/family/members/{accessId}/permission`（变更权限）
- `/api/admin/users`（分页）、`/api/admin/users/{id}/status`（启停）
- `/api/admin/drugs`（分页/新增）、`/api/admin/drugs/{id}`（编辑）、`/api/admin/drugs/{id}/ingredients`（查询/关联）、`/api/admin/drugs/{id}/ingredients/{linkId}`（取消关联）
- `/api/admin/ingredients`、`/api/admin/allergens`（基础数据分页）
- `/api/admin/rules`（分页/新建）、`/api/admin/rules/{id}/review`（APPROVED/REJECTED）
- `/api/admin/stats`（概览统计）
- `/api/admin/medications`（跨档案用药记录分页，支持 `fromDate`/`toDate`/`drugName`/`reactionType`）；以上全部要求 `ROLE_ADMIN`，匿名 401、普通用户 403

规则引擎只使用 `APPROVED` 规则，取最高风险合并；数据不足时返回 UNKNOWN / INCOMPLETE，不推测、不降级。前端只呈现，不得在页面侧改写判定。

## H. 已知缺口与下一步

> 阶段残余问题（含"待验证/未开始"项）统一登记在 `docs/project-management/BUG_TRACKER.md`，此处只列推进方向。

1. ~~**阶段 9 系统测试**~~（2026-12-02 已完成：功能 / 异常 / 越权 / 边界回归 53/53、单测 76/76、管理端/家属绑定/AI 建议/记录页浏览器验收通过，见 `docs/testing/TEST_REPORT.md`）。
2. ~~**AI 助手阶段七评测与安全**~~（2026-12-03 验收通过：169/169、P0=0/P1=0，DEC-033）。~~**AI 助手阶段八云服务器部署**~~（2026-12-03 完成并实测验收：16/16 上线检查、备份恢复/回滚演练通过，DEC-034，`docs/deployment/DEPLOYMENT_ACCEPTANCE.md`）。
3. **阶段 10 剩余：文档整理与答辩**（部署部分已完成）：SRS / 架构图 / 课程报告整合 / 答辩 PPT / 演示脚本；另有 BUG-021 测试覆盖缺口、BUG-022 语义 Embedding 与规则库扩充、生产 Key 更换与异地备份等运营改进项。~~Docker Compose、环境变量模板、初始化数据~~（阶段八已交付）。~~界面设计文档~~（2026-12-02 已交付，V1.1 于 2026-12-03 补充 AI 助手页，见 DEC-023/025）。
4. ~~**管理端**~~（2026-12-01 已完成：`/api/admin/**` + `/admin` 五页面 + 真实接口闭环，页面验收见 BUG-012）。
5. ~~**F08 用药记录 / 反应日志**~~（2026-12-01 已完成）。
6. ~~**P4b 家属档案绑定**~~（2026-12-01 已完成：5 个接口 + 档案页成员管理）。
7. ~~**P5 AI 辅助建议**~~（2026-12-01 已完成：模板降级 + 可选外部模型 + 调用记录 + 结果页四段展示）。

## I. 本轮验证记录

- 2026-11-29 `npm run build` 通过（1706 个模块；仅有 Vite 大包体积提示，无构建错误）。
- 使用真实 Spring Boot API 与 MySQL 验证：登录 `user/123456`；档案 7 添加测试过敏原后，阿莫西林胶囊筛查返回 MATCHED / HIGH，明细含「阿莫西林 → 青霉素类」，规则依据为直接对应；未命中样本返回 MATCHED / UNKNOWN。
- 用 Edge headless 截图核查登录、查药、结果、档案、记录五页：1440 宽正常；430 宽通过 iframe 实测 `innerWidth = scrollWidth = 430`，无横向溢出；移动端底部标签栏、药板单列、结论印章完整可见。
- 验证过程中生成的截图、seed/diag 临时页已删除，未留在仓库。
- 1024 档本轮未重新截图，因布局为 980px 断点以上的桌面两栏，结论沿用同日桌面核查。
- 2026-11-30 NMPA `datasearch` 页直接请求为 HTTP 412，自动化浏览器为 HTTP 400；仅取得分类文本，未取得药品记录，未绕过安全机制。百度直抓进入验证码页，因此改用搜索接口与可公开读取的监管/厂家说明书。
- 100 种本地药原有英文名/用法用量/适应症覆盖 88/73/73；经两轮逐药补全后为 **99/99/99**，禁忌、不良反应、贮藏分别为 **99/99/99**，共 151 条药品-来源关联。SQL 由 `scripts/supplement_cn_labels.mjs` 生成至 `scripts/_cn_label_supplement.sql`（中文说明书）与 `scripts/enrich_drugs.mjs --safety-only` 生成 `scripts/_enrich_safety.sql`（openFDA），均只填空值，不覆盖既有内容与图片。
- openFDA 安全字段采用严格匹配：通用名必须完全相同，且剂型须与说明书声明的剂型/释放特征一致（缓释、肠溶、分散片单独校验），并排除 “capsule shaped tablets” 这类形似描述；无剂型声明的候选直接排除。最终 34 种药、78 个字段命中，未匹配的改用中文说明书补齐。
- 仍留空且已确认原因的项：胰岛素注射液（“优泌林 300U:3ml”同时对应常规型、NPH 与 70/30 三种制剂，无法唯一确定）用法、适应症、禁忌、不良反应、贮藏全部留空；复方鲜竹沥液未获得可靠英文名。
- `CommonDrugsView.vue` 手动跳页实测：第 6 页首条索引 101；输入 0 显示「请输入 1 至 6 之间的整数页码」且不跳页；再跳第 3 页首条索引 41；控制台无错误。`npm run build` 与后端 `mvn -q -DskipTests package` 均通过。
- 药品详情页「说明书来源」改为按真实发布方逐条列出（最多 5 条），不再只显示 `labelVersion`；来源来自 `drug_source` + `knowledge_source`。前端 `npm run build` 通过。
- 最新后端 Jar 在 8081 复验：阿莫西林胶囊、阿莫西林克拉维酸钾片、双氯芬酸钠缓释片、奥美拉唑镁肠溶片、乳果糖口服溶液、缬沙坦胶囊、琥珀酸美托洛尔缓释片、复方鲜竹沥液均返回禁忌/不良反应/贮藏与来源；胰岛素按预期为空。**当前 IDEA 8080 进程仍为旧 DTO，需在 IDEA 中重启后端才能在页面看到全部字段。**
- 2026-12-01 F08 验证：`mvn -q test` 25/25 通过（新增 8 个用药/反应单测）；以 `spring-boot:run` 在 8082 启动最新代码，真实接口冒烟通过——新增用药记录 → 分页列表 → 新增反应（自动带出药名）→ 更新为 STOPPED → 非法严重程度返回 400 → 访问不存在档案返回 404 → 删除用药记录后反应日志保留且 `medicationId` 置空 → 清理后用药记录为 0。前端 `npm run build` 通过（1712 模块）。记录页浏览器验收尚未执行；IDEA 8080 需重启后才有两组新接口。
- 2026-12-01 P4b 验证：`mvn -q test` 37/37 通过（新增 12 个家属绑定单测）；8083 真实接口冒烟 11 条通过——生成 VIEW 邀请码 → 新账号接受（accessId 落库）→ 所有者看到 OWNER + 成员 → 升级 EDIT → 成员视角只返回自己一条 → 成员自撤销后 `access_status=0` → 无效邀请码 400 → 自邀请 400 → 非所有者改权限 403 → 跨档案撤销被拒；前端 `npm run build` 通过。家属页面浏览器验收尚未执行（见 BUG_TRACKER BUG-001）。
- 2026-12-01 P5 AI 验证：新增 8 个 AI 单测，`mvn -q test` 45/45 通过；8083 真实接口冒烟——`POST /api/screenings/18/advice` 返回 TEMPLATE/SUCCESS，命中样本解释为「阿莫西林与过敏原青霉素类存在直接对应关系；最高风险等级为高风险」，四段内容与免责声明齐全；`GET` 返回同一条记录；`NOT_FOUND` 样本返回「知识库中未找到…」；跨用户调用返回 403；`ai_advice_record` 的 `input_summary` 仅含药品与规则结果，无姓名手机号；前端 `npm run build` 通过。外部模型真实调用与页面浏览器验收未执行（无 API Key），降级逻辑由单测覆盖。
- 2026-12-01 P6 管理端验证：新增 18 条管理端单测（知识库 9、用户 5、统计 1、访问控制 3），`mvn test` **63/63** 通过；`npm run build` 通过（新增 5 个管理页面）。8084 实例真实接口闭环：匿名访问 `/api/admin/users` → 401，普通 USER 访问 `/api/admin/stats` → 403；临时将 `user`(10) 提升为 ADMIN 后：统计 200、新增药品 213、关联成分 2、新建规则 4（PENDING）→ 审核前筛查 MATCHED/UNKNOWN（matched=0）→ 审核通过 → 筛查 MATCHED/HIGH（matched=1）→ 新建规则 5 并驳回为 REJECTED → 禁止停用当前账号返回 400；验证后已将用户 10 恢复 USER，并将药品 213 置 `drug_status=0`、规则 4/5 置 `REJECTED` 以消除副作用。级联删除冒烟残留被安全策略拦截，筛查 19/20 与审计日志 2-7 保留（BUG-014）。管理端页面浏览器验收尚未执行（BUG-012）。
- 2026-12-01 BUG 集中修复验证：`mvn test` **71/71** 通过（新增 JwtAuthFilter 3、筛查无效 drugId 2、成分/过敏原 3）；`npm run build` 通过。5174 浏览器（Vite `VITE_API_TARGET` → 8084）实测：管理员登录后 `/admin/overview` 9 个统计卡片、`/admin/users` 12 条、`/admin/drugs` 124 条、`/admin/rules` 1 条、`/admin/reference` 5 条成分均正常，控制台无错误、无横向溢出；`/records` 实测新增、编辑剂量、删除 SMOKE-MED-01 全链路通过且记录已清理。CORS 预检对 5174 返回 200。用户 10 角色已恢复 USER，8084/5174 进程已停止。
- 2026-12-01 管理员与数据清理：`admin` 密码重置为 `123456`，8080 最新后端实测登录成功；`/api/admin/stats` 直连 8080 与经 5173 代理均返回 200。删除测试账号 11/12、档案 8、授权 2 及 BUG-014 冒烟数据，复核计数均为 0。当前 8080 后端由本轮启动，5173 前端开发服务器保持运行，管理端访问地址 `http://localhost:5173/admin/overview`。
- 2026-12-02 概览饼图：`/api/admin/stats` 新增 `rejectedRuleCount`、`mediumRiskScreeningCount`、`lowRiskScreeningCount`、`unknownRiskScreeningCount`；8084 实测返回 HIGH=10、UNKNOWN=8、MEDIUM/LOW=0，规则 PENDING=1/APPROVED=2/REJECTED=0。`mvn test` 与 `npm run build` 通过；5174 浏览器实测三个饼图均以 canvas 渲染、统计卡片同源、控制台无错误。IDEA 的 8080 进程（10:49 启动）早于本次编译，需重启后前端才能拿到新字段；若 5173 在 echarts 安装前启动，重启 `npm run dev` 即可。
- 2026-12-02 基础数据补充：`scripts/supplement_reference_and_rules.sql` 幂等执行后，`ingredient=203`（ACTIVE 158 / EXCIPIENT 45）、`allergen=122`（FOOD 49 / OTHER 32 / DRUG 41）、`ingredient_allergen=70`（APPROVED 3 / PENDING 67）、`knowledge_source=158`；脚本连续执行两次计数不变。登记 WHO/IUIS Allergen Nomenclature、COMPARE、AllergenOnline v24（2026-01-26）、Allergome、Allergenia 五个来源，过敏原描述含 Ara h 1、Bos d 4、Gal d 1、Der p 1、Bet v 1 等官方命名。重新构建后端后在 8080 真实接口验证：成分 total=203、过敏原 total=122、待审核规则 total=67（第 4 页 7 条），关键词「头孢」13 条、「尘螨」2 条，`/api/admin/stats` 计数一致；验证进程已停止。新增规则全部 PENDING，需在 `/admin/rules` 人工复核，审核前不参与筛查。
- 2026-12-02 阶段九系统测试：`mvn test` **76/76**（新增 `GlobalExceptionHandlerTest`）、`npm run build` 通过；`scripts/verify_system_test.ps1` 真实接口回归 **53/53**（认证、越权、核心链路、用药/反应、家属绑定、AI、管理端、边界）；数据库核查重复名称 0、孤儿规则 0、停用引用 0；浏览器验收结果页 AI 四段建议、记录页、管理端概览 9 卡片 + 3 饼图、管理端用药记录 4 筛选器、家属 VIEW 视角「共享·只读」均通过。修复：非法日期由 500 改为 400；共享档案权限视角与所有者操作误显示；管理端表格 8px 水平溢出。测试临时账号、用药、反应、筛查与 AI 记录已清理，数据库恢复测试前状态（用户 10、筛查 18、AI 记录 3）。
- 2026-12-02 《界面设计文档》交付：`docs/interface-design/药安鉴_界面设计文档.docx`（1.9 MB、33 页、9 章、17 张图）。截图取自已运行的前后端（8080 + 5199），经 Chrome CDP 定视口截取并按区块拆分长页（`user-result-1/2`、`user-records-1/2`）；`sanitize.py` 后处理，Word 导出 PDF 逐页墨量检测无空白页（`near-blank []`）。详见 `DEVELOPMENT_LOG.md` DEC-023。
- 2026-12-02 AI 助手验证：`mvn test` **76/76**（含 `ScreeningService` 9 条，确认 `create` 重构后行为不变）、`npm run build` 通过。真实接口：`GET /api/assistant/status` 返回 `modelConfigured=false` / `TEMPLATE`；`POST /api/assistant/chat` 用「阿莫西林胶囊有哪些成分？」返回单一药品、有效成分阿莫西林、已审核规则「阿莫西林 → 青霉素类（直接对应 · 高风险）」、按档案 7 只读比对 `HIGH/命中 1 条`、3 条依据；「阿莫西林有什么禁忌？」命中同名不同剂型；「青霉素过敏，用药要注意什么？」命中过敏原「青霉素类」并排除「青霉」前缀误匹配；无知识条目问题如实返回通用说明；空 message 返回 400、无效令牌 401。请求前后档案 7 的筛查总数均为 **8**，确认只读比对未落库。浏览器：1440/390 均无横向溢出、控制台无错误，顶部导航出现第 5 项「05 AI 助手」且选中态正确，移动底部标签栏 5 项。外部模型真实调用未执行（本机无 API Key），模型失败降级由代码路径保证、未伪造模型输出。
- 2026-12-03 《界面设计文档》V1.1：补充 3.10 AI 助手（默认状态与回答两张真实截图）、3.11 移动端适配顺延；同步导航 05、移动标签栏「助手」、权限矩阵、F11、路由与接口、截图索引与版本记录。重截 `assistant-empty.png`、`assistant-answer.png` 与更新后的 `mobile-search.png`（5 项标签栏）。`keepNext` 修正「主要功能」与「3.11」孤立标题；Word 导出 PDF 共 **37 页**，逐页墨量检测 `near-blank []`。详见 DEC-025。
- 2026-12-03 AI 助手阶段一设计交付：`docs/ai-assistant/` 下 `AI_ASSISTANT_ARCHITECTURE.md`、`AI_TECH_STACK_EVALUATION.md`、`AI_MODULE_DEPENDENCIES.md`、`AI_DEVELOPMENT_PLAN.md`、`AI_DEPLOYMENT_DESIGN.md` 与 `ai-assistant-architecture.svg`。本阶段只读取代码/文档/数据库并编写设计，未修改业务代码、未建表、未引入依赖、未部署。实际读取：20 表 schema、现有 assistant/AI/screening 代码、路由与接口；2026-12-03 接口实测：10 用户、7 档案、139 药品、203 成分、122 过敏原、70 规则（APPROVED 3 / PENDING 67）、18 筛查，`modelConfigured=false`。发现差异与风险：`PROJECT_OVERVIEW.md` 仍为 2026-11-25 快照、`AI_PROMPT.md` 标注未接模型、无 actuator、`application.yml` 有 JWT 默认值、现有模型调用路径会外发命中过敏原名称。详见 DEC-026。
- 2026-12-03 AI 助手阶段二知识图谱：V002 迁移执行成功，数据库 29 表（20 现有 + 8 新增 + 版本表）；`/api/knowledge/**` 10 个只读接口；CSV/XLSX 导入（GRAPH/INSTRUCTION）、校验、重复识别、错误 CSV、批次统计、单事务；新增 11 个单测，全量 `mvn test` **87/87**；`scripts/verify_knowledge_graph.ps1` 真实接口 **16/16**（药品→成分→过敏原→证据、已审核/未审核、403、成分缺失、无来源拒绝、错误导出、清理）。测试数据 `TEST-KG-*` 已清理；正式数据未被删除。详见 DEC-027。
- 2026-12-03 AI 助手阶段三混合 RAG：V003 迁移执行成功，数据库 **32 表**；`ai_rag_document` / `ai_rag_chunk`，101 篇种子文档、1185 个分段（来源均为已核验药品说明书，非模型生成）。新增 `RagDocumentService`、`RagSeedService`、`Bm25Retriever`、`VectorRetriever`、`RrfFusionService`、`RagGraphEnhancer`、`ConflictDetector` 与 `POST /api/rag/search`、`GET /api/rag/status`、8 个管理端接口。PDFBox 3.0.3 支持 PDF 解析；本地无 Embedding Key，实际使用 `local-hash-ngram-v1` 1.0.0 512 维，明确标注非语义模型。新增 29 个 RAG 单测，全量 `mvn test` **116/116**；`scripts/evaluate_rag.ps1` 20 条测试集 **20/20**，Recall@5=1.0、MRR=1.0、准确率=1.0、平均 97.4ms、P95=128ms；阈值扫描 0.10/0.15 准确率 1.0，0.20 起丢失多药品召回，因此本地默认 0.10、远程建议 0.30。测试文档 `TEST-RAG-*` 已清理并重建索引，正式知识库恢复 101 篇/1185 段。详见 DEC-028。
- 2026-12-03 AI 助手阶段四大模型服务与基础问答：V004 迁移执行成功，数据库 **34 表**（`ai_conversation` / `ai_conversation_message`）；`llm` 包实现 `LlmProvider` 统一接口 + `DeepSeekLlmProvider`（JDK HttpClient，SSE 解析，错误映射）+ `LlmService`（网络/超时/5xx 重试，401 不重试）+ `StreamHandle`（可取消流式）；`PromptRegistry` + `prompts.yml` 独立管理六类场景 Prompt；`conversation` 包会话 CRUD 与归属校验（越权 404）；`chat` 包问答编排（RAG 证据→上下文→模型→引用/相关药品/风险快照/警告）+ SSE 流式（meta→delta*→done/error，`Connection: close` 修复缺失终止分块）。Key 仅经环境变量 `LLM_API_KEY` 注入，本地以用户提供的 DeepSeek Key 实测真实多轮问答成功；无效 Key 实测降级 `fallback=true`。新增 27 个单测，全量 `mvn test` **143/143**；`scripts/verify_ai_chat.ps1` 真实接口 **34/34**（多轮、引用、无证据、紧急、非医疗、注入、400 校验、筛查集成、会话 CRUD、跨用户 404、SSE 完整事件）。测试会话数据已清空（0 行）。详见 DEC-029。
- 2026-12-03 登录「网络异常」修复：阶段四开发期间后端多次重启（打包/换 Key 测试），窗口期内 Vite 代理返回 HTTP 500 空响应，前端 http.js 将所有无 message 的错误一律显示为模糊的「网络异常」。已改为区分超时/后端不可达：后端停止时实测代理返回 500 空体，新提示「服务器响应异常：请确认后端服务已启动（http://127.0.0.1:8080）」会命中该分支。修复后浏览器实测 admin 登录 200 → 跳转管理端；`npm run build` 通过。当前本机存在两个 Vite 实例（5199 文档实例、5174 用户侧实例），两者代理均正常，建议统一使用 5199。
- 2026-12-03 AI 助手阶段五药物过敏 AI Agent：V005 迁移执行成功，数据库 **36 表**（`ai_tool_call_log`、`agent_pending_write`、`ai_conversation_message.tool_calls_json`）；`agent` 包：`AgentTool`/`ToolRequest`/`ToolResult`/`ToolRegistry` 白名单 + 7 个工具（DRUG_LOOKUP/PROFILE_ALLERGY/INGREDIENT_LOOKUP/RISK_SCREENING/KNOWLEDGE_SEARCH/MEDICATION_DRAFT/REACTION_DRAFT）+ `AgentOrchestrator`（确定性路由、紧急短路、注入防护、确认写入、单工具 3s 超时/单请求 ≤5 次、审计）+ `ToolAuditService` + `PendingWriteService`；接口 `POST /api/ai/agent/chat`、`/chat/stream`、`GET /tools`、`GET /audit`、`GET /api/admin/agent/audit`；prompts.yml 新增 agent 模板，`app.agent` 配置，pom 0.6.0。新增 30 个单测（12 类场景），全量 `mvn test` **173/173**；`scripts/verify_agent.ps1` 真实接口 **48/48**（白名单 7 工具、缺药名追问、筛查 MATCHED/HIGH 且声明以规则引擎为准、档案、药品+成分顺序调用、知识检索、用药草稿→未确认拒绝→确认写入+1→清理、反应草稿→确认写入→清理、紧急 120 不调工具、跨用户档案 DENIED 且不泄露、注入标注、会话审计含脱敏参数、管理端审计、SSE done 含 toolCalls）。数据库核查：审计表含 SUCCESS/DENIED 记录，草稿表 PENDING→EXECUTED 流转正确，消息表含 `tool_calls_json` 快照。详见 DEC-030。
- 2026-12-03 AI 助手阶段六前端开发与业务集成：后端 V006 迁移新增 `ai_conversation_message.risk_details_json`/`evidence_json`（版本 **0.7.0**，`mvn test` 173/173）；`AgentReplyView` 增 `riskDetails`（四态/命中成分/过敏原/依据/来源/需核实信息）与 `evidence`（来源/标题/片段/审核状态），工具调用明细含草稿结构化 data，`MessageView` 同步暴露（历史会话可重放风险卡片与证据）。前端：重写 `AssistantView.vue`（首页欢迎语/常见问题/药品查询与风险筛查快捷入口/输入框/历史入口；对话界面流式输出/停止生成/复制/重新生成/错误重试；历史会话抽屉切换与删除）；新增 `components/assistant/RiskResultCard.vue`、`EvidencePanel.vue`、`ConfirmCard.vue`；`api/ai.js`（Agent chat + SSE fetch 流式（AbortController 取消、180s 超时、断线提示重试）+ 会话 CRUD）；`utils/markdown.js`（marked + DOMPurify 消毒）；新增依赖 marked/dompurify，devDeps vitest/@vue/test-utils/jsdom。前端单测 **25/25**（SSE 解析 6、Markdown 消毒 4、风险卡片 5、证据 3、确认卡片 5），`npm run build` 通过。浏览器验收（5199 + 8080）：三组全过——首页六元素、流式回答与「工具调用 · DRUG_LOOKUP 成功 / INGREDIENT_LOOKUP 成功」摘要、风险卡片四要素（药品名/状态徽章/命中成分→过敏原/依据来源/脚注）、证据可展开（来源/标题/片段/APPROVED）、待确认记录卡片→确认写入→「WRITE SUCCESS · 已写入」、历史抽屉列出与切换会话、控制台无红色报错；移动端 390px 断点样式核实（单列入口、msg 100% 宽、抽屉全宽）无横向溢出。期间修复：5199 Vite dev server 因写入窗口缺文件致 import-analysis 失败（页面空白），重启并清 `.vite` 缓存后恢复。测试数据已清理（会话/审计/草稿 0，测试用药记录已删除）。详见 DEC-031。
- 2026-12-03 阶段六代码已提交并推送远程：提交 `64b7489`（26 个文件），`feature/stage-4-frontend` 与 `develop`（快进）均推送 origin 成功；工作区干净。后端 8080 运行 0.7.0、前端 5199 运行最新代码。
- 2026-12-03 AI 助手阶段七全链路测试：8084 运行 0.7.0 基线→0.7.1 修复版，8085 独立实例做故障注入（不可达 LLM 地址/错误 Key/空 Key/不可达 Embedding）。真实结果：`mvn test` **174/174**（新增缺参 400 回归单测）、`verify_agent` **48/48**、`verify_knowledge_graph` 16/16、`verify_ai_chat` 34/34、`evaluate_rag` **20/20**（P95=137ms，阈值 0.20/0.30 均 19/20 漏召回 Q14 多药品，保留默认 0.10）、`verify_stage7` **35/35**、`verify_stage7_exceptions` **16/16**，合计真实接口断言 **169/169**。性能实采：药品查询 P50=38ms/P95=57ms、LLM 问答 P95≈1.7s、Agent P95≈1.5s、SSE 3/3 done、并发 20 错误 0、内存 434→639-674MB、MySQL Threads_connected=21/max 151。修复 BUG-020（`GlobalExceptionHandler.handleMissingParam`→400 VALIDATION，0.7.1）；修正测试脚本问题 8 项（PS 5.1 编码/断言误设/字段名/SSE 事件格式/管道死锁等）。数据清理：TEST-KG 药品 234/235 及关联数据与 1 篇 APPROVED 状态 RAG 文档 API 停用+SQL 物理删除（分段→文档→药品），`TEST-%` 全库归零，清理后 RAG 终测 20/20；236 条测试会话经 API 软删除归零。未覆盖项如实登记（E03 断连/E05 集成超时/Hikari 指标/金标准与对抗集规模/浸泡测试，BUG-021/022）。详见 DEC-033 与 `docs/testing/` 四份交付文档。

- 2026-12-03 AI 助手阶段八云部署验收（全部公网实测，明细 `docs/deployment/stage8_smoke_results.json`）：三容器 healthy（mysql 129.8MiB/512m、backend 293.6MiB/768m、nginx 3.9MiB/64m，宿主可用内存约 1058MB）；上线检查 16/16——前端 200/132ms、demo 与 admin 登录、错误口令 40101、健康 UP/95ms、药品查询 total=4/125ms、DeepSeek provider=DEEPSEEK fallback=False/1454ms、RAG hits=5 evidence=7/258ms、Agent DRUG_LOOKUP+INGREDIENT_LOOKUP 审计 2 条/1403ms、未登录档案 401、跨用户会话 404/40401、跨用户档案 403/40301、阿莫西林 vs 青霉素过敏 MATCHED/HIGH matchedCount=1/151ms、SSE 6492B event:done/2070ms、HTTPS(-k) 200/118ms。数据库 36 表，种子计数与本地一致（139/203/122/70/101/1185）；备份 802556B + cron 30 3 * * *；独立库恢复演练 8 表行数逐一相等后删库；`deploy.sh rollback 0.8.0` 执行成功；backend stdout/文件日志/nginx 日志密钥扫描 0 命中；MiShop 80 / TCM 8080 / TCM 443 回归均 200。修复 BUG-023/024/025（V007 迁移、bash 健康检查、restore.sh 直传参数）。详见 DEC-034 与 `DEPLOYMENT_ACCEPTANCE.md`。

## J. 约束与禁区

- 不改后端判定逻辑、数据库结构与 OpenAPI 契约；前端不得伪造风险结论或 AI 输出。
- 不删除必要信息与操作；不以视觉改造为由削弱无障碍。
- 敏感信息（过敏史）不得发送到第三方，除非 P5 明确合规方案并获得用户同意。
- 数据库密码、JWT 密钥只通过本地环境变量注入，不写入仓库与文档。
- 未通过验收的阶段不得进入下一阶段。
- **AI 助手阶段四/五未经人工审核/验收前，不得进入下一阶段**：阶段六前端助手体验（SSE 消费/引用/会话）待阶段五验收通过后启动；Agent 侧不得新增工具注册表外能力、不改 `/api/ai/**` 既有返回契约、不部署。
- 混合 RAG 只使用已审核文档与已审核关系；`insufficientEvidence=true` 不得被调用方解释为“安全”；`PENDING/REJECTED` 与 `formal=false` 不得作为正式医学结论。
- 不因语义相似度高而忽略药品名/成分名精确匹配；向量阈值不得硬编码 0.5，调整后必须重跑测试集。
- 基础问答：模型不得编造证据外的成分/禁忌/过敏关系；`riskResult` 只能由规则引擎产生；LLM API Key 只经环境变量注入，不写入仓库与文档。
- 敏感信息外发：AI 助手若接入外部模型，默认只发送问题、药品知识与去标识化规则结论；不得发送姓名、手机号、档案备注或完整过敏史，具体策略待阶段一评审确认。
- BLISTER 编码规则（药片大小=地位、颜色/斜纹=状态、缺组不造假）不得为视觉效果更改。

## K. 文档索引

- 项目管理：`docs/project-management/PROJECT_OVERVIEW.md`、`PROJECT_PROGRESS.md`、`DEVELOPMENT_LOG.md`、`CURRENT_CONTEXT.md`、`DEVELOPMENT_PLAN.md`（第 7 节为名称与前端设计基线）。
- AI 助手设计（阶段一，待审核）：`docs/ai-assistant/AI_ASSISTANT_ARCHITECTURE.md`、`AI_TECH_STACK_EVALUATION.md`、`AI_MODULE_DEPENDENCIES.md`、`AI_DEVELOPMENT_PLAN.md`、`AI_DEPLOYMENT_DESIGN.md`、`ai-assistant-architecture.svg`。
- AI 知识图谱（阶段二，待验收）：`docs/ai-assistant/AI_KNOWLEDGE_GRAPH_DESIGN.md`、`AI_KNOWLEDGE_IMPORT_GUIDE.md`、`AI_KNOWLEDGE_DATA_DICTIONARY.md`、`deploy/migrations/V002__knowledge_graph.sql`、`scripts/verify_knowledge_graph.ps1`。
- AI 混合 RAG（阶段三，待审核）：`docs/ai-assistant/AI_RAG_DESIGN.md`、`AI_RAG_API.md`、`AI_RAG_EVALUATION.md`、`deploy/migrations/V003__rag_documents.sql`、`scripts/evaluate_rag.ps1`、`docs/ai-assistant/test-data/rag_testset.json`、`rag_eval_results.json`。代码位于 `backend/src/main/java/com/hnucm/allergy/rag/`，单测位于 `backend/src/test/java/com/hnucm/allergy/rag/`。
- AI 基础问答（阶段四，待审核）：`docs/ai-assistant/AI_LLM_SERVICE.md`、`AI_PROMPT_DESIGN.md`、`AI_CONVERSATION_DESIGN.md`、`deploy/migrations/V004__ai_conversation.sql`、`scripts/verify_ai_chat.ps1`、`backend/src/main/resources/prompts.yml`。代码位于 `backend/src/main/java/com/hnucm/allergy/llm|conversation|chat/`，单测位于 `backend/src/test/java/com/hnucm/allergy/llm|conversation|chat/`。
- AI 助手接力交接（阶段五入口）：`docs/ai-assistant/AI_ASSISTANT_HANDOVER.md`（项目现状 + AI 子项目进度/代码结构/接口/数据库/红线/可复用服务映射/阶段五实施要点/运行与测试基线，供接手 Agent 快速接力）。
- AI Agent（阶段五，待验收）：`docs/ai-assistant/AI_AGENT_ARCHITECTURE.md`、`AI_AGENT_TOOLS.md`、`AI_AGENT_SECURITY.md`、`deploy/migrations/V005__agent_tool_audit.sql`、`scripts/verify_agent.ps1`。代码位于 `backend/src/main/java/com/hnucm/allergy/agent/`，单测位于 `backend/src/test/java/com/hnucm/allergy/agent/`。
- 界面设计交付：`docs/interface-design/药安鉴_界面设计文档.docx`（V1.1：37 页、9 章，含 AI 助手）；截图原图 `docs/interface-design/screenshots/v3/`（19 张，1440 / 390 视口）。
- 当前视觉实现依据：`frontend/src/styles/tokens.css`、`frontend/src/styles/ledger.css`、`frontend/src/components/BlisterBoard.vue`。
- 当前设计系统：`docs/design/design-system.md`（BLISTER v5）。
- 历史设计资料（仅追溯）：`docs/design/design-direction.md`、`page-design-spec.md`、`ui-audit-report.md`、`moodboard.html`、`.trae/documents/前端按原型v1.2重建计划.md`。
- 契约与数据：`docs/design/OPENAPI.yaml`、`schema.sql`、`sample_data.sql`
- 测试报告与回归脚本：`docs/testing/TEST_REPORT.md`、`scripts/verify_system_test.ps1`
- 部署与运维（阶段八）：`docs/deployment/DEPLOYMENT_GUIDE.md`、`SERVER_OPERATIONS.md`、`DEPLOYMENT_CHECKLIST.md`、`DEPLOYMENT_ACCEPTANCE.md`、`stage8_smoke_results.json`；`deploy/`（Dockerfile、compose、迁移、种子、脚本）；公网上线冒烟 `deploy/local/smoke-test.ps1`。
- 历史归档：`docs/design/archive/`（旧 Clinical Editorial、v1.2 落地说明、旧 UI 审计与设计系统）

## L. 文档与代码差异（2026-12-03）

| 编号 | 文档表述 | 代码/实际 | 处理 |
| --- | --- | --- | --- |
| D-01 | `PROJECT_OVERVIEW.md` 主体仍为 2026-11-25 设计快照，称管理端/家属/用药/AI 未开始 | 均已实现并通过测试 | 已在概览顶部与“当前代码状态”追加现状修订；历史内容保留 |
| D-02 | `docs/design/AI_PROMPT.md` 标注“未接入真实模型” | 已有 `AssistantLlmClient` / `OpenAiCompatibleProvider`；未配置 Key，真实调用未验证 | 作为历史提示词基线；阶段四重新设计 |
| D-03 | `PROJECT_OVERVIEW.md` 称无多轮会话表 | 实际也没有；当前历史在浏览器 sessionStorage | 阶段五新增 `ai_chat_session` / `ai_chat_message` |
| D-04 | `SecurityConfig` 放行 `/actuator/health` | `pom.xml` 未引入 actuator，端点不可用 | **已解决（0.8.0）**：引入 actuator 仅暴露 health，生产探活实测 UP |
| D-05 | `application.yml` 提供 JWT 默认密钥 | 生产若漏注入会使用默认值 | **已解决（0.8.0）**：默认值已删除，密钥缺失/过短启动即失败 |
| D-06 | 约束称过敏史不得发送第三方 | 现有 AI 建议/助手在配置模型后会发送命中过敏原名称 | 阶段一已列为高优先级风险；上线前整改或单独同意 |
| D-07 | 界面设计 README 指向旧 PDF/原型 | 当前交付为 `药安鉴_界面设计文档.docx` V1.1 | 以新版 DOCX 为准，旧文件仅追溯 |
