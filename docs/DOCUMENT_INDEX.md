# 项目文档总索引（DOCUMENT_INDEX）

> 更新时间：2026-12-18（DEC-076 外部评审 P0/P1 修复批次 1+2 文档同步：40 表（V011 同意/不透明邀请）、ER 9 物理页 40 实体/410 属性、服务端同意/导出/注销与 legal 三正文、限流、备份加密、301+安全头、旧 assistant 栈下线、NOTICE、career 口径修正）
> 事实口径：后端 **0.11.1**；**本地含 DEC-076 整改（已本地提交 b9bfeac（仅本地提交），部署已授权因网络暂缓），生产为 DEC-070 部署版本（公网 21/21+10/10）**；AI 助手阶段一~八全部完成，阶段七验收 **169/169（阶段七自测范围 P0=0——邀请码/同意/传输层不在该范围，DEC-076 已修复并重定级）**；数据库 **40 表**；vitest **98/98**（16 文件）、后端单测全量通过（总数见 DEC-076 回归报告）、E2E 20 含同意断言（2026-12-18 本地隔离栈复跑 20/20 通过，见回归报告）。
> 用途：一页找到全仓库所有文档——每份回答什么问题、放在哪里、冲突时以谁为准。本文件只做地图，不重复文档内容；细节一律打开原文。
> 配套学习文档：`docs/LEARNING_GUIDE.md`（按阶段的学习路线）；`docs/AI_ENGINEER_STUDY_PLAN.md`（AI 应用工程师 61 知识点 × B 站课程章节 × 源码 × 实战任务对照学习计划，DEC-071）。

**权威冲突规则**（与交接 SKILL 一致）：

1. 文档与代码/配置/实测结果冲突 → 以代码与可验证结果为准，差异记入 `CURRENT_CONTEXT.md`。
2. 当前进度与断点 → 以 `PROJECT_PROGRESS.md` + `CURRENT_CONTEXT.md` 为准（其他文档中的状态行可能是历史快照）。
3. 决策与问题细节 → `DEVELOPMENT_LOG.md`（ISSUE-001~008、DEC-001~077）与 `BUG_TRACKER.md`（编号至 BUG-071，实际登记 65 个，034–039 未启用）。
4. AI 八阶段计划 → `docs/ai-assistant/AI_DEVELOPMENT_PLAN.md`（用户重排后的权威版）。

## 1. 项目管理文档（docs/project-management/，7 份）

| 文档 | 回答的问题 | 备注 |
| --- | --- | --- |
| `PROJECT_OVERVIEW.md` | 项目是什么、技术栈、核心约束 | 主体为 2026-11-25 快照 + 后续现状修订；只放长期稳定信息 |
| `PROJECT_PROGRESS.md` | 处于哪个阶段、模块完成度、验收结论 | 阶段视角；功能表与里程碑表按 DEC 追加 |
| `DEVELOPMENT_LOG.md` | 踩过哪些坑、怎么解决、决策依据 | ISSUE-001~008（初始化期）+ DEC-001~077（决策/问题条目，含文件清单与验证数字） |
| `CURRENT_CONTEXT.md` | 现在做什么、断点在哪、下一步 | 交接视角；头部更新栏按时间追加，最新一条在末尾 |
| `BUG_TRACKER.md` | 缺陷全生命周期：级别/复现/根因/修复/状态 | BUG-001~071（实际 65 个；064~071 为 DEC-076 外部评审修复项）+ 版本变更记录表 |
| `BUG005_BUG021_FIX_PLAN.md` | BUG-005/021 怎么修：T1–T7 执行方案 | DEC-066 构思，DEC-067 实施 + DEC-069 收口（BUG-005/021 均已解决）；断连注入/浸泡/并发/E2E/SRS/用例/架构图 |
| `DEVELOPMENT_PLAN.md` | 项目阶段计划（早期） | **2026-11-29 快照，状态列未随进度更新**；进度一律以 PROGRESS/CURRENT_CONTEXT 为准 |

协作规范：`.trae/skills/project-handover/SKILL.md` —— 固定事实（§〇：仓库/服务器/生产形态/AI 开发路径）、开发前构思说明（§1b）、技术改进落档（§1c）、commit/push 仅在用户明确要求时执行（§〇 第 7 条，2026-12-10 修订）。**每次开发前必读**。

## 2. AI 助手文档（docs/ai-assistant/，25 份）

### 2.1 总体与架构（6 份）

| 文档 | 用途 |
| --- | --- |
| `AI_DEVELOPMENT_PLAN.md` | AI 八阶段权威计划（架构→知识图谱→RAG→LLM→Agent→前端→测试→部署） |
| `AI_ASSISTANT_ARCHITECTURE.md` | 目标架构：知识图谱 + 混合 RAG + LLM + 单 Agent + 独立规则引擎 |
| `AI_TECH_STACK_EVALUATION.md` | 技术选型对比与理由 |
| `AI_MODULE_DEPENDENCIES.md` | 模块依赖与调用关系 |
| `AI_DEPLOYMENT_DESIGN.md` | AI 服务部署设计（阶段八输入） |
| `AI_ASSISTANT_HANDOVER.md` | AI 助手专项交接文档（V1.4，DEC-076 同步；旧 `/api/assistant/*` 栈已删除，UI 统一 `/api/ai/*`） |

附图：`ai-assistant-architecture.svg`、`rag-ablation-chart.svg`（消融实验可视化，2026-12-17）。

### 2.2 知识图谱与数据（4 份）

| 文档 | 用途 |
| --- | --- |
| `AI_KNOWLEDGE_GRAPH_DESIGN.md` | 知识图谱表结构与实体关系设计（阶段二，DEC-027） |
| `AI_KNOWLEDGE_DATA_DICTIONARY.md` | 知识域数据字典 |
| `AI_KNOWLEDGE_IMPORT_GUIDE.md` | CSV/XLSX 导入规范与错误导出 |
| `AI_GENERAL_KNOWLEDGE_DESIGN.md` | 通用知识兜底设计（已实现 v0.9.0，DEC-036） |

### 2.3 RAG（6 份）

| 文档 | 用途 |
| --- | --- |
| `AI_RAG_DESIGN.md` | 混合 RAG 全设计（分段/BM25/向量/RRF/图谱增强/冲突提示；§15 已知限制随实测更新） |
| `AI_RAG_API.md` | RAG 检索与管理接口契约 |
| `AI_RAG_EVALUATION.md` | 评测口径与金标测试集说明 |
| `AI_RAG_EVALUATION_V3.md` | 金标 v3 + 九组通道消融 + NDCG + 忠实度双轨正式评测报告（DEC-069；三集合计 150 条） |
| `AI_RAG_OPTIMIZATION_PLAN.md` | 优化计划与实施记录（§9=DEC-047 六项优化，§10=DEC-061 语义 Embedding 实施） |
| `AI_CRAG_FEASIBILITY_REVIEW.md` | CRAG 外部增强可行性评审（已实现 DEC-036；**评审原文限额 10 次/日为历史口径，现行 50 次/人/日，DEC-037 调整**，以 `application.yml` 为准） |

### 2.4 LLM 服务（3 份）

| 文档 | 用途 |
| --- | --- |
| `AI_LLM_SERVICE.md` | DeepSeek 接入、超时/重试/降级链（DEC-029） |
| `AI_PROMPT_DESIGN.md` | 六类场景 Prompt 与输出纪律（`prompts.yml`；DEC-037/039 修订） |
| `AI_CONVERSATION_DESIGN.md` | 会话/消息模型与归属校验（V004） |

### 2.5 Agent（3 份）

| 文档 | 用途 |
| --- | --- |
| `AI_AGENT_ARCHITECTURE.md` | 单 Agent 确定性调度设计（DEC-030） |
| `AI_AGENT_TOOLS.md` | 7 个白名单业务工具契约 |
| `AI_AGENT_SECURITY.md` | 注入防护/越权/确认写入/审计设计 |

### 2.6 演进规划（3 份）

| 文档 | 用途 |
| --- | --- |
| `AI_GAP_CLOSURE_PLAN.md` | 短板补全 15 项四组 A/B/C/D（DEC-059；A1/A2/B1/B2/C3 已实施，状态行已更新） |
| `AI_CAPABILITY_ROADMAP.md` | 能力扩展 E1–E7 + 里程碑 M1–M5（DEC-060；与 GAP 冲突处以本文件为最新口径） |
| `AI_FOUR_STAGE_OPTIMIZATION_PLAN.md` | 四阶段优化构思与可行性评估（DEC-068；RAG 评估/Agent 工程/Python sidecar/AI 工程化；**阶段一/二/四统计已实施（DEC-069）**，阶段三与部署收口未实施，与 GAP/ROADMAP 冲突处以本文件为最新口径） |

### 2.7 测试数据资产（test-data/）

| 资产 | 说明 |
| --- | --- |
| `rag_testset.json` | 金标 v1（20 条，围绕种子文档） |
| `rag_testset_v2.json` | 金标 v2（60 条 9 类别独立冻结集，DEC-047） |
| `rag_testset_v3.json` | 金标 v3（70 条 7 类别含对抗 30，分级相关度支撑 NDCG，先标注后冻结，DEC-069） |
| `rag_eval_v{1,2,3}_{bm25,vector,both}.json` | 九组通道消融证据（3 金标 × BM25/向量/混合，DEC-069） |
| `faithfulness_testset.json` / `faithfulness_eval_results.json` / `faithfulness_manual_review.md` | 忠实度双轨 36 条测试集 / run2 结果（36/36 hardFail=0，DEC-069）/ 10 条人工抽检清单（F-03 已裁决为引擎映射缺陷，DEC-076 已修；F-28 增「每日两次」断言；F-03 改阴性用例**已复跑**（第三跑 36/36、hardFail=0）） |
| `quality_regression_summary*.json` | 一键质量回归汇总（run1 10 步 5 败 → run2 6/6 PASS，DEC-069） |
| `rag_eval_results*.json`、`rag_eval_t0.*.json` | 哈希向量时代评测与阈值扫描存档 |
| `rag_eval_semantic_v1.json` / `rag_eval_semantic_v2.json` | 语义 bge-m3 终评存档（DEC-061：v1 20/20、v2 59/60） |
| `loadtest/` | k6 压测汇总 JSON + 资源采样 CSV（DEC-047；DEC-067 两批：20261208-225810 压测 / 20261208-231012 浸泡三件套） |
| `db_failover_20261208-222245.json` | T2 数据库断连注入证据（18/18 PASS，恢复 11s，DEC-067） |
| `knowledge-graph-test.csv` / `knowledge-instruction-test.xlsx` | 知识导入样例 |

## 3. 测试文档（docs/testing/）

### 3.1 报告（6 份）

| 文档 | 内容 |
| --- | --- |
| `AI_TEST_PLAN.md` | 阶段七测试计划（功能/医疗/权限/RAG/性能/异常） |
| `AI_TEST_REPORT.md` | 阶段七全链路真实报告（169/169，P0=0） |
| `AI_SECURITY_REVIEW.md` | 权限/隐私/提示词注入安全审查 |
| `AI_MEDICAL_SAFETY_REVIEW.md` | 医疗安全 M01–M10 审查（规则引擎唯一权威） |
| `TEST_REPORT.md` | 阶段九系统测试报告（**含测试账号信息，仅限内部查阅，不得复制到对外材料**） |
| `COVERAGE_CLOSURE_REPORT.md` | BUG-021 测试缺口收口总报告（T1–T5 实测数字 + 剩余缺口，DEC-067） |

### 3.2 回归记录（26 份）→ 决策映射

| 回归记录 | 对应决策 | 主题 |
| --- | --- | --- |
| `regression-2026-12-04.md` | DEC-035 | SSE 收尾误报 + 意图路由劫持（0.8.1） |
| `regression-2026-12-04-v0.10.md` | DEC-036 | 通用知识兜底 + CRAG 外部增强（0.10.0） |
| `regression-2026-12-04-v0.10.1.md` | DEC-037 | 输出纪律 + 话题门禁 + 限额 50 |
| `regression-2026-12-04-v0.10.2.md` | DEC-038 | 外部检索改写 + 相关性门禁 + 红旗分层 |
| `regression-2026-12-04-v0.10.3.md` | DEC-039 | 回答话术信任修复 + 工具摘要移除 |
| `regression-2026-12-05-nav-tap.md` | DEC-040 | 服务器错误排查 + 导航震动移除 |
| `regression-2026-12-05-frontend-enhancements.md` | DEC-041 | 会话搜索导出/反应时间线/成分关系图/骨架屏 |
| `regression-2026-12-05-copy-cleanup.md` | DEC-042 | 全站标题说明小字移除 |
| `regression-2026-12-05-admin-ai-audit.md` | DEC-043 | AI 身份净化 + 管理端对话审计 + 90 天清理 |
| `regression-2026-12-05-knowledge-enrichment.md` | DEC-044 | 知识丰富 + 图片补齐 + 权威规则批量审核 |
| `regression-2026-12-05-cn-drug-enrichment.md` | DEC-045 | 国内药品占位图与缺失字段补全 |
| `regression-2026-12-06-rag-optimization.md` | DEC-047 | RAG 六项优化（预热/金标 v2/OCR 分支/k6 压测） |
| `regression-2026-12-06-backend-startup-race.md` | DEC-048 | 启动时序竞态 + 开发就绪自检 |
| `regression-2026-12-07-uimode-removal.md` | DEC-050 | 界面模式开关移除 |
| `regression-2026-12-07-prod-upgrade-0105.md` | DEC-052/053 | 生产升级 0.10.5（19/19）+ 白屏修复（§6，复检 21/21） |
| `regression-2026-12-07-public-ui-fixes.md` | DEC-054 | 公网浏览器巡检 + 图片前缀/外链字体/index 缓存 |
| `regression-2026-12-07-login-401-fix.md` | DEC-055 | 登录 401 静默无提示修复 |
| `regression-2026-12-07-mango-tool-timeout.md` | DEC-056 | 检索超时误报「未查询到」+ ASYNC 鉴权噪音 |
| `regression-2026-12-07-profile-invite-audit.md` | DEC-057 | 家属邀请/新建档案修复 + 全功能重审（API 78/78） |
| `regression-2026-12-07-family-remark-copy.md` | DEC-058 | 家属备注 + HTTP 降级复制 |
| `regression-2026-12-07-semantic-b2-deploy.md` | DEC-061 | 语义 Embedding + 实体守卫 + 向量快照 + 生产 0.10.10 |
| `E2E_REGRESSION_20261208.md` | DEC-067 | 前端 Playwright E2E 20/20（T5） |
| `LOADTEST_STRESS_20261208.md` | DEC-067 | 100 VU 高并发压测 23539 请求 0 失败（T3） |
| `LOADTEST_SOAK_20261208.md` | DEC-067 | 60min 浸泡 overallPass=true（T4） |
| `regression-2026-12-10-dec069-quality.md` | DEC-069 | 四阶段实施质量回归（run2 6/6：mvn 337/337、multiturn 20/20、faults 18/18、忠实度 36/36） |
| `regression-2026-12-10-dec070-prod-deploy.md` | DEC-070 | 生产升级 0.11.1 部署验收（21/21+10/10，V010 手动执行，备份 6,043,803B，users 基线 2→3） |
| `regression-2026-12-18-dec076.md` | DEC-076 | 外部评审 P0/P1 修复批次 1+2 回归（vitest 98/98、后端单测全量通过总数以本报告为准、E2E 含同意断言见 CI；DEC-076 执行者撰写） |

纯文档/设计类决策无回归文件：DEC-046/049/051/059/060/062/063/064/065/066/068/071/073/077（交付物即文档本身）。

### 3.3 结果 JSON

`stage7_results.json`、`stage7_exception_results.json`（阶段七明细）；`rag_eval_final.json`、`rag_eval_minscore_005/020/030.json`（早期阈值对比）。

## 4. 部署文档与部署资产

### 4.1 文档（docs/deployment/，4 份 + 1 JSON）

| 文档 | 内容 |
| --- | --- |
| `DEPLOYMENT_GUIDE.md` | 部署操作手册（上传→迁移→重建→验证→回滚） |
| `SERVER_OPERATIONS.md` | 日常运维（容器/日志/备份/恢复/磁盘/健康） |
| `DEPLOYMENT_CHECKLIST.md` | 部署前检查清单 |
| `DEPLOYMENT_ACCEPTANCE.md` | 部署验收报告（初版 16/16；§10=DEC-052 升级 19/19；§11=DEC-061 升级 21/21；§12=DEC-070 升级 21/21+10/10；**§13=DEC-076 整改验收清单，待生产部署后执行**） |
| `stage8_smoke_results.json` | 阶段八公网冒烟明细 |

### 4.2 部署资产（deploy/）

| 路径 | 职责 |
| --- | --- |
| `docker-compose.prod.yml` | 三容器编排：mysql 8.0.34（仅内网）/ backend / nginx；internal data 网络、内存限制、健康检查、命名卷 |
| `.env.example` | 生产环境变量模板（真实 Key 仅在服务器 `/opt/yaoanjian/.env`，权限 600，不入 Git） |
| `backend/Dockerfile` | ARG 版本精确 COPY jar（BUG-048 教训：禁止通配符 COPY） |
| `frontend/Dockerfile` + `frontend/nginx.conf` + `frontend/security-headers.conf` | dist 镜像；`chmod -R a+rX`（BUG-049）；index no-cache（BUG-052）；安全头 snippet（X-Frame-Options/nosniff/Referrer-Policy/CSP）server 与自带 add_header 的 location 显式 include（DEC-076，修 /assets/ 与 SSE 丢头） |
| `nginx/host-yaoanjian.conf` | 宿主 nginx `/yaoanjian/` 增量接入（SSE 代理、与既有项目共存）；DEC-076 两个 location 加 HTTP→HTTPS 301 强跳（仅本路径，不影响 MiShop/TCM；不做 HSTS） |
| `init/01-schema.sql` + `02-migrations.sh` + `03-seed.sh` | 首次启动建表 + 迁移 + 种子（02-migrations.sh 仅空库首次自动，存量库须手动执行新迁移） |
| `migrations/V002__*.sql` ~ `V011__*.sql` | 幂等增量迁移（V006/007/009 仅加列；V010 新增 `ai_llm_usage`；**V011 新增 `user_consent`/`family_invitation`，全库 40 表**，DEC-076） |
| `scripts/server-setup.sh` / `deploy.sh` / `backup.sh` / `restore.sh` / `healthcheck.sh` / `init-accounts.sh` | 环境安装 / 发布（自动预备份+回滚）/ 备份（gzip 后 AES-256-CBC 加密，BACKUP_PASSPHRASE 未配置拒绝备份，仅存 .sql.gz.enc）/ 恢复（.enc 解密+旧 .gz 兼容，演练期望 40 表）/ 健康（http 期望 301）/ 账号初始化 |
| `local/upload.ps1` / `smoke-test.ps1` / `stage8-verify.sh` | 本地上传（清理旧产物）/ 冒烟 / 阶段八验证 |
| `seed/knowledge_data.sql.gz` | 知识种子快照 |

## 5. 设计与接口文档

### 5.1 docs/design/

| 资产 | 说明 |
| --- | --- |
| `schema.sql` / `sample_data.sql` | 全库建表基线（与 `deploy/init/01-schema.sql` 同步）/ 样例数据 |
| `OPENAPI.yaml` | **初版 20 路径，未同步现有 27 Controller（DEC-065 实数更正）；接口契约以运行时 Swagger（`/swagger-ui.html`）为准** |
| `ER_DIAGRAM.drawio` + `er-page1~9.png` | **9 个物理页**手绘风格 Chen 记法 ER 图（逻辑第 1–8 页，总览为第 4 页；第 8 页=同意与邀请，物理导出索引 5；第 8 页属性物理索引 9；**40 实体/410 属性**，DEC-076 重生成，避障路由 11 条零穿框；新增 `er-page8-consent-invite.png`/`er-page9-consent-attrs.png`，`er-page4-overview.png` 重导出；历史：DEC-051 初绘 37 实体、2026-12-17 补 V010 至 38 实体/393 属性；draw.io CLI 导出） |
| `ARCHITECTURE.drawio` + `architecture-page1-overview.png` / `architecture-page2-modules.png` | 2 页系统级架构图（页1 总览 40 单元/17 连线、页2 模块依赖 67 单元/41 边，DEC-067 T7，draw.io CLI 导出） |
| `CLASS_DIAGRAM.drawio` + `CLASS_DIAGRAM_PAGE1_AGENT.png` / `CLASS_DIAGRAM_PAGE2_RAG.png` / `CLASS_DIAGRAM_PAGE3_LLM.png` | 3 页 AI 子系统 UML 类图（页1 Agent 调度与工具 20 节点 / 页2 混合 RAG 23 节点 / 页3 LLM+会话 15 节点；全部属性/方法取自真实源码签名，节选带省略行；DEC-073，draw.io CLI 导出；生成脚本 `scripts/generate_class_drawio.mjs`） |
| `UML_CLASS_AUTH.drawio` + `UML_CLASS_AUTH.png` | 单页登录认证链路标准 UML 类图（13 真实类/接口/record，15 条关系边带 UML 语义与多重性标注：构造注入关联/依赖/接口泛化/泛型绑定；DEC-074，draw.io CLI 导出目检通过；生成脚本 `scripts/generate_uml_auth_class.mjs`） |
| `UML_CLASS_BASIC3.drawio` + `UML_CLASS_BASIC3_PAGE1_AUTH.png` / `PAGE2_DRUG.png` / `PAGE3_FRONTEND.png` | 3 页基础链路 UML 类图（认证/药品/前端；DEC-074 配套，生成脚本 `scripts/generate_uml_basic3_drawio.mjs`） |
| `use-case / class / sequence / activity / communication / state / family-class` 各 `.svg`+`.png` | UML 图（技术面试/项目讲解用） |
| `design-system.md` / `design-direction.md` / `page-design-spec.md` / `ui-audit-report.md` / `AI_PROMPT.md` | BLISTER 设计体系与页面规范 |
| `archive/`（6 份）+ `reference/v1.2/` | 历史视觉方案归档（Evidence Ledger/Calm Care 等）与 v1.2 原型参考 |
| `audit-baseline/` `audit-after/` `audit-current/`、`moodboard.html` | UI 审计截图与情绪板 |

### 5.2 docs/interface-design/

`README.md`（导航）、`药安鉴_界面设计文档.docx`（V1.1，37 页真实运行截图）、`界面设计与功能说明书.pdf`、`界面设计阶段交付.zip`（**DEC-076 起移出 git 跟踪，.gitignore 忽略，本地留存**）、`admin-prototype.html` / `functional-document.html`、`screenshots/`（v1/v2/v3 三代截图）。

### 5.3 docs/requirements/

| 文档 | 内容 |
| --- | --- |
| `SRS.md` | 正式软件需求规格说明书（9 章：功能需求/非功能 NFR/权限矩阵/约束与验收，DEC-067 T6，BUG-005 收口；DEC-076 同步：发起筛查 EDIT、同意/撤回/注销/导出 FR、40302/42901、限流与备份加密 NFR、40 表） |
| `USE_CASES.md` | 文字用例描述（22 个 UC：主/备/异常流与前后置条件，与用例图节点一一对应，DEC-067 T7） |

### 5.4 前端法务与同意资产（DEC-076 新增）

| 路径 | 说明 |
| --- | --- |
| `frontend/src/legal/terms.md` / `privacy.md` / `sensitive.md` | 用户协议 / 隐私政策 / 敏感个人信息处理规则三份正文（披露 DeepSeek/SiliconFlow/博查·Bing 外发字段、90 天 AI 审计保留、注销即删） |
| `frontend/src/views/LegalView.vue` + `/legal/*` 路由 | 法务页免登录可读；LoginView 协议改 router-link |
| `frontend/src/stores/consent.js`（+ consent.test.js）/ `api/index.js` 同意端点（+ api/consent.test.js） | 同意状态 store：先 POST 服务端再镜像 localStorage；路由健康页同意守卫 |
| `backend/.../consent/`（ConsentController/ConsentService/UserConsent） | 服务端同意 v2.0（GET/POST /api/users/me/consent、POST withdraw）；健康写操作强校验数据主体同意（40302） |
| `backend/.../security/RateLimitFilter.java` / `RateLimitService.java` | 接口限流与登录失败锁定（42901，进程内单实例口径） |

## 6. 求职与技术面试材料（docs/career/，3 份）

| 文档 | 内容 |
| --- | --- |
| `AI_PROJECT_INTERVIEW.md` | 简历版项目描述 + 六大技术亮点 + 24 道 AI 应用面试问答 + 诚实话术与数字出处（DEC-062；DEC-076 口径修正：演示环境/仅测试数据、40 表、不透明邀请、确认语义、vitest 98、评审整改叙事；DEC-077 定位改个人独立开发项目） |
| `SE_FULLSTACK_DEFENSE_100.md` | 软件工程与全栈技术面试 100 问（10 组×10 题）+ 面试策略 + 3 条高频追问链（DEC-063；2026-12-17 数字刷新到 0.11.1；DEC-076 口径修正与评审整改叙事；DEC-077 答辩框架改技术面试框架，文件名不变） |
| `TECHNICAL_CHALLENGES.md` | **11** 大技术难点与解决路径（规则/LLM 边界、混合 RAG、SSE 稳定性、Agent 安全、小内存生产化、部署产物一致性、静默失败取证、降级可观测、测试证据链、文档治理、**外部评审驱动的 P0 整改（DEC-076 新增第 11 节）**）+ 已知限制 |

## 7. 脚本与数据资产（scripts/）

| 分组 | 文件 | 用途 |
| --- | --- | --- |
| 真实接口验证 | `verify_system_test / verify_knowledge_graph / verify_ai_chat / verify_agent / verify_stage7 / verify_stage7_exceptions / verify_general_knowledge / verify_admin_ai_audit`（.ps1）、`verify_dec044_agent / verify_dec044_search / verify_prod_0105 / verify_prod_0111`（.mjs） | 各阶段真实接口断言（阶段七合计 169/169；生产升级断言 21/21 + 0.11.1 专项 10/10；DEC-076 起生产探针改 https+NODE_TLS_REJECT_UNAUTHORIZED=0，仅探针口径） |
| RAG 评测 | `evaluate_rag.ps1`（`-TestSet` 可指定金标；通道开关走后端 env `RAG_BM25_ENABLED`/`RAG_VECTOR_ENABLED`） | Recall@K / MRR / NDCG@5/@10 / 准确率 / 耗时（DEC-069 增 NDCG 与九组消融） |
| 质量回归（DEC-069） | `run_quality_regression.ps1`（强制 :8082 + 8 个 -Skip 开关）/ `evaluate_faithfulness.ps1` / `verify_agent_multiturn.ps1` / `verify_agent_faults.ps1` | 一键 10 步质量回归 / 忠实度双轨 36 条 / 多轮上下文 20 断言 / 异常注入 18 断言（工具超时/错 Key 降级/断库） |
| 压测 | `loadtest/k6_rag.js` + `run_loadtest.ps1`、`k6_stress.js` + `run_stress.ps1`（100 VU，DEC-067）、`k6_soak.js` + `run_soak.ps1`（60min + 自动判读，DEC-067） | k6 并发 + SSE + 资源采样 + 高并发/浸泡 |
| 隔离测试栈 | `teststack/teststack.ps1`（含 Start-ServerDetached 分离启动，BUG-062 修复）/ `teststack/sync_knowledge_from_dev.ps1` / `verify_db_failover.ps1` | MySQL 3307 第二实例 + 8082/5174 隔离栈、知识基线只读同步、断连注入 18/18（DEC-067 T1/T2） |
| 环境自检 | `check_dev_ready.ps1` / `enable_semantic_embedding.ps1` | 开发就绪三段自检 / 语义 Embedding 一键启用（-Jar 需传当前版本） |
| 数据丰富 | `enrich_drugs*.mjs` / `enrich_knowledge_2026.mjs` / `fetch_images_*.mjs` / `fix_images_dec044.mjs` / `supplement_cn_labels.mjs` / `dec044_bocha_probe.mjs` / `dec045_*.mjs` | DEC-044/045 知识与图片补全（字段级证据留存） |
| SQL 补充 | `supplement_reference_and_rules.sql` / `_cn_label_supplement.sql` / `_enrich_safety.sql` | 数据补充脚本 |
| 设计生成 | `generate_er_drawio.mjs` / `draw_er_diagram.mjs` / `generate_architecture_drawio.mjs` / `generate_class_drawio.mjs` / `generate_uml_auth_class.mjs` / `generate_uml_basic3_drawio.mjs` | ER 图生成（DEC-046/051，2026-12-17 补 V010；**DEC-076 重生成 9 物理页 40 实体/410 属性**）/ 系统架构图生成（DEC-067 T7）/ AI 子系统 UML 类图生成（DEC-073）/ 认证链路与基础链路 UML 类图生成（DEC-074，脚本即数据源） |
| 其他 | `gen_seed.js` / `HashPwd.java` / `ocr_pdf.py` | 种子生成 / BCrypt 哈希工具 / OCR 外部引擎（D1 储备，默认关闭） |
| 语料目录 | `knowledge-2026/`（15 txt）/ `dec045-labels/`（4 md） | 知识丰富语料 |
| 过程中间证据 | `_dec044_*` / `_dec045_*` | 取证与丰富过程存档（审计追溯用） |

## 8. 根目录与本地辅助

- 根目录：`README.md`（项目入口，2026-12-18 更新：演示环境定位横幅、40 表、DEC-076 能力与口径；DEC-077 定位改个人独立开发项目）、`LICENSE`、**`NOTICE`（DEC-076 新增：DailyMed/openFDA 公开数据、博查图搜与检索引用、药典/WHO/IUIS 等科普整理来源、DeepSeek/SiliconFlow/Bing 服务、前端库许可声明）**、`选题.txt`、`个人竞品分析与功能需求报告.pdf`、`可行性分析报告.pdf`、`数据库设计说明书.pdf`（项目前期调研资料：需求/竞品/可行性/数据库设计；截图页需图像核读，见 ISSUE-001）、`gpt.txt`（学习笔记）。原根目录 `ai助手小医仙人物形象.png` 已删除（现用 `frontend/public/ai-assistant.png`）。
- **CI**：`.github/workflows/ci.yml`（DEC-075 新增；当前为 backend mvn test + frontend npm ci/test/build 单测+构建；integration job（MySQL service + 真实后端 + Playwright E2E）DEC-076 执行者撰写中，落地见 DEC-076 回归报告）。
- `backend/.run/`（**git 忽略，不入仓库**）：`start-8081.ps1` 临时启动脚本（`-Jar` 需显式传当前版本）、各轮回归日志、探针脚本、浏览器截图、本地凭据缓存。换机器接手时此目录不存在属正常，按 `CURRENT_CONTEXT.md` 的启动说明重建。
- 本地工具：draw.io CLI（`D:\draw`，ER 图导出用，不入仓库）。

## 9. 推荐阅读顺序

1. **新人学习**：`README.md` → `docs/LEARNING_GUIDE.md` → `PROJECT_OVERVIEW.md` → 按指南分阶段深入代码；要系统补课（B 站课程+源码+实战任务对照）用 `docs/AI_ENGINEER_STUDY_PLAN.md`。
2. **接手 Agent**：SKILL §〇 固定事实 → `CURRENT_CONTEXT.md`（最新更新栏+断点）→ `PROJECT_PROGRESS.md` → `DEVELOPMENT_LOG.md` 最近 DEC → `BUG_TRACKER.md` 未关闭项 → `AI_ASSISTANT_HANDOVER.md`。
3. **查一次改动/缺陷**：BUG 或 DEC 编号 → `DEVELOPMENT_LOG.md` 对应条目（含文件清单）→ 本文件 §3.2 映射表找回归记录 → 代码核对。
4. **技术面试/求职**：`career/AI_PROJECT_INTERVIEW.md` → `career/SE_FULLSTACK_DEFENSE_100.md` → `AI_TEST_REPORT.md` → `DEPLOYMENT_ACCEPTANCE.md` → `design/` UML 与 ER。
5. **部署/运维**：`DEPLOYMENT_GUIDE.md` → `SERVER_OPERATIONS.md` → `DEPLOYMENT_CHECKLIST.md` → `DEPLOYMENT_ACCEPTANCE.md`。
