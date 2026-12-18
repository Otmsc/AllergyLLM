# 能力补全与扩展路线图（DEC-060，纯构思未实施）

> 日期：2026-12-07
> 状态：**部分已实施**（2026-12-07 DEC-061：A1/A2/B1/B2/C3 完成，另修复 BUG-060）；其余项仍为构思，实施前按 SKILL §1b 再确认细节，实施后按 §1c 落档。
> 基线（档案核实）：本地后端 **0.10.8**（commit 59ebf00 已推送），生产 **0.10.7**（DEC-058 未部署，生产库未执行 V009）。用户引用的「云上 0.8.0 / 本地 0.10.5」为 DEC-052 之前的旧评估口径，已过时：0.10.5/0.10.6/0.10.7 均已部署生产。
> 2026-12-07 DEC-061 更新：A1 生产升级（0.10.7→**0.10.10**，含 V009）+ A2 向量快照 + B1 语义 Embedding（bge-m3，阈值 0.46）+ B2 库外药名守卫 + C3 独立生产 DeepSeek Key 已实施并部署，**生产=本地=0.10.10**；BUG-045 已修复、BUG-046 部分解决（V2-23 留 E1）、BUG-022 语义部分解决、BUG-026 剩 C1/C2。明细 `docs/testing/regression-2026-12-07-semantic-b2-deploy.md`。
> 与 DEC-059 的关系：`AI_GAP_CLOSURE_PLAN.md` 是短板补全总表（A/B/C/D 组 15 项）；本文按用户 2026-12-07 提出的 6 个方向重新组织，复用 DEC-059 编号，新增扩展项 **E1–E7**。两文冲突时以本文为最新构思口径。
> 2026-12-18 DEC-077 定位包装变更（所有者指示）：对外定位调整为个人独立开发项目，原「论文/答辩」线统一重述为「项目展示材料与实验证据」线（A4/E3），BUG-010 待办统一为「演示视频与项目介绍材料」；技术内容与数字不变。

## 〇、总览（用户 6 方向 → 子项映射）

| 用户方向 | 子项 | 编号 | 外部依赖（需用户提供） | 优先级 | 预估工时 |
| --- | --- | --- | --- | --- | --- |
| 1 检索语义缺口 | 语义 Embedding 接入 | B1 | **SiliconFlow API Key** | P1 | 1 天 |
| 1 检索语义缺口 | 库外药名守卫精细化 | B2 | 依赖 B1 | P1 | 1 天 |
| 1 检索语义缺口 | VectorRetriever 向量常驻缓存 | A2 | 无 | P1 | 1 天 |
| 2 生产落后/运营 | 生产升级 0.10.8 + V009 | A1 | 仅部署确认 | 立即 | 半天 |
| 2 生产落后/运营 | 域名 + 可信 HTTPS | C1 | 域名 + ICP 备案 + DNS | P2 | 半天（不含备案等待） |
| 2 生产落后/运营 | OSS 异地备份 + 恢复演练 | C2 | OSS Bucket + RAM AK | P2 | 半天 |
| 2 生产落后/运营 | 独立生产 DeepSeek Key | C3 | 新 DeepSeek Key | P2 | 1 小时 |
| 3 知识规模小 | 权威来源扩充管线 + 数据溯源档案 | **E1** | 无必需（博查 Key 已在服务器）；审核授权确认 | P1 | 3–5 天分批 |
| 4 测试缺口 | 断连注入/浸泡/并发/连接池指标 | D6 | 本机 Docker 可用 | P2 | 1 天 |
| 4 测试缺口 | 金标 v3（100 条 + 对抗 30） | A3 | 无（人工标注） | P2 | 1–2 天 |
| 4 测试缺口 | 前端自动化 E2E | **E2** | 无 | P2 | 2 天 |
| 5 展示材料欠账 | SRS/用例/架构图/项目介绍材料 | A4 | 演示视频与项目介绍材料（BUG-010） | P2 | 2–4 天 |
| 5 展示材料欠账 | 实验设计（受控对比） | **E3** | 随 B1/E5/E7 产出 | P2 | 随各项 |
| 6 扩展 | 药物相互作用检查 | **E4** | 种子规则审核决策（可授权） | P2 | 2–3 天 |
| 6 扩展 | 说明书拍照 OCR 入库 | D1 | Python 3.11 安装同意 + 样本 | P3 | 1 天 |
| 6 扩展 | 多 Agent 拆分对比实验 | **E5** | 无（DeepSeek Key 已有） | P2 | 3–4 天 |
| 6 扩展 | 长辈模式 / 语音输入 | **E6** | 一期无；二期复用 SiliconFlow Key | P3 | 1+1 天 |
| 6 扩展 | NMPA 等权威源对接 | 并入 E1 | 无必需 | P1 | 含 E1 |
| 6 扩展 | RAGAS 类生成忠实度评测 | **E7** | 无（Python 3.11 与 D1 共用） | P2 | 2 天 |

## 一、方向 1：检索语义能力（B1 + B2 + A2，当前最大技术缺口）

- **现状核实**：线上嵌入为 `local-hash-ngram` 512 维哈希向量（词面指纹，无语义泛化）；v2 金标 60 条实测 55/60（Recall@5=0.96、MRR=0.8807）；BUG-045（P2 库外药名误召回）与 BUG-046（P3 单字过敏原/口语症状）根因均在此。`scripts/enable_semantic_embedding.ps1` 已就绪（默认 `-Jar` 仍指 0.10.5，实施时传 0.10.8）。
- **方案**：远程 OpenAI 兼容 Embedding API，首选 SiliconFlow 托管 `BAAI/bge-m3`（1024 维，中文强，有免费额度）；备选智谱 `embedding-3`（付费）。自部署 TEI 需 2GB+ 内存，生产 1.8GB 放不下，不采用。**零后端代码改动**：现有 `app.rag.embedding.*` 配置与模型/维度变更强制重建防护直接复用。
- **环境**：`AI_EMBEDDING_BASE_URL / AI_EMBEDDING_API_KEY / AI_EMBEDDING_MODEL / AI_EMBEDDING_DIM` 四变量；Key 只进进程 env 与服务器 `.env`(600)。生产 `deploy/docker-compose.prod.yml` backend environment 与 `deploy/.env.example` 补透传。
- **步骤**：本地一键脚本 → 1245 分段全量重嵌入 → v1 20 条 + v2 60 条双评测 → 阈值重扫（0.30 起步，按 Recall/拒答率曲线定）→ A2 向量缓存配套 → B2 守卫 → 达标后随 A1 或单独升级上生产（生产 reindex 低峰执行）。
- **B2 守卫**：药名形态词缀（替尼/单抗/格鲁肽/西林/沙星等）+ `KnowledgeDictionary`/KG 别名精确匹配；实体在药品库与命中文档正文均不存在 → 证据不足诚实拒答；科普问句不受影响（避免重蹈 DEC-037 误伤）。修改 `rag/query` 评估层（或新增 `DrugEntityGuard`）+ `AgentOrchestrator` 衔接 + 三组单测。
- **A2 缓存**：`rag/retrieval/VectorRetriever.java` 改进程内向量缓存 + 文档级失效，随 `RagIndexWarmupListener` 预热加载，审核/下线钩子失效，原子替换引用；1245×512≈2.5MB（语义 1024 维≈5MB），消除 BUG-054 的性能根因（每查询全量 DB 读取）。
- **验收口径**：v1 20/20 不回退；v2 ≥55/60 且 BUG-045/046 失败案例逐条复测；对抗集拒答正确率如实报表；哈希与语义向量不混检；金标冻结不为通过率改标注。
- **用户提供**：SiliconFlow 账号（注册+实名）创建的 API Key。**这是全路线图性价比最高的一项资源**。

## 二、方向 2：生产同步与运营（A1 + C1 + C2 + C3）

- **事实纠正**：生产已是 0.10.7（DEC-057 部署，上线检查全过），落后的是 DEC-058 一轮（家属备注 + 邀请码 HTTP 降级复制，0.10.8）。不存在「五轮未部署」。
- **A1**：沿用 DEC-057 成熟链路——`mvn package` → jar scp → 生产库执行 V009（幂等，只加可空列）→ `deploy.sh up` 自动预备份重建 → 上线检查 21/21 + 家属备注/复制专项公网回归。回滚 `deploy.sh rollback 0.10.7` 可用。**用户提供：一句部署确认。**
- **C1 域名 HTTPS**：购域名 → ICP 备案（国内主机必需，1–2 周）→ DNS A 记录 → 免费 DV 证书 → 宿主 nginx 增 server_name + 301；容器与前端零改动；附带 `navigator.clipboard` 主路径复活。**用户提供：域名 + 备案配合 + DNS 控制权。** 红线：不动 MiShop/TCM 既有 server 块，私钥不入仓库。
- **C2 异地备份**：OSS 标准存储 + RAM 最小权限子账号 + ossutil；`backup.sh` 追加上传，本地 7 天/OSS 30 天；从 OSS 拉回→独立库恢复→行数比对做真实演练。**用户提供：OSS Bucket + RAM AK。** 成本每月元级。
- **C3 独立 Key**：platform.deepseek.com 新建生产专用 Key（设月限额）→ 替换服务器 `.env` 的 `AI_LLM_API_KEY` → 重启回归；可选每日用量 cron 告警。**用户提供：新 DeepSeek Key。**

## 三、方向 3：知识规模与数据来源（E1，含 NMPA 对接，面试「数据从哪来、能撑多大」的正面回答）

- **现状（档案口径）**：139 种药品、290 成分、220 药-成分关联、122 过敏原、78 条 APPROVED + 10 条 PENDING 规则（`knowledge_reaction`/`allergen_reaction`，V002）、120 篇 RAG 文档 / 1245 分段 / 160 来源。覆盖度靠「未命中≠安全」话术兜底是诚实设计，但规模确实撑不起「平台」叙事。
- **分阶段目标（诚实可达）**：一期药品 139→200、文档 120→180、规则 78→100；二期药品→300（以《国家基本药物目录（2018 年版）》685 种为优先清单）、文档→300、规则→130+、分段约 3000。
- **来源分级**：
  - A 级（官方，可沿用 DEC-044 用户授权直通审核，范围需再确认）：NMPA 说明书修订公告与药品批准文号公开查询页、国家卫健委合理用药指南/专家共识、国家药典委员会公开标准、openFDA/DailyMed（已在用）。
  - B 级（权威转载，人工审核）：经博查检索定位的权威站点正文（三甲医院科普、中华医学会系列杂志公开摘要等），逐篇来源留痕。
  - C 级（不入库）：商业库 bulk 抓取（药智数据/用药助手等，版权与许可风险）、无来源自媒体。
- **NMPA 对接的现实约束**：NMPA 无开放 bulk API，官网有反爬；方案为「公告页定向低速采集 + 博查检索定位官方 URL 兜底」，尊重 robots 与限速，每条数据带 source_url/获取日期/许可说明。不承诺「全量 NMPA 同步」，承诺「可溯源的权威增量」。
- **管线（复用既有资产）**：新增 `scripts/enrich_knowledge_dec060.mjs`（沿用 `dec044_bocha_probe.mjs`/`enrich_knowledge_2026.mjs`/`enrich_drugs_dec045.mjs` 模式）：博查检索（`WEB_SEARCH_API_KEY` 已在服务器与本地 env）→ 白名单域过滤 → 正文抓取 → 结构化草稿（来源 frontmatter）→ 走既有管理端 RAG 上传/审核 API → A 级直通/B 级人工 → reindex → v1/v2 评测不回退。药品目录字段与图片沿用 DEC-045 模式（openFDA 补空字段、博查图搜+人工看图复核，无可靠图保留占位不编造）。
- **数据溯源档案（面试弹药）**：新增 `docs/ai-assistant/DATA_PROVENANCE.md`——来源清单/许可/数量/审核流程/版本快照；容量分析：3000 分段×1024 维 float≈12MB 进程内缓存，BM25 同量级，MySQL 行数无压力，**千篇级仍可单机进程内索引，万篇级再考虑独立向量服务**（与 AI_RAG_DESIGN §15 口径一致）；瓶颈是嵌入 API 成本与审核工时，不是运行时。
- **修改文件**：新增上述脚本与档案；管理端审核页零改动复用；如来源字段不足再评估小迁移（先核实 `ai_rag_document` 现有 source 列，预计够用）。
- **用户提供**：无必需资源；需确认①A 级直通授权范围沿用②规模目标（200/300）③B 级审核由谁做（可授权按证据卡建议执行）。预估 3–5 天分批，每批出真实计数与评测报表。

## 四、方向 4：测试补齐（D6 + A3 + E2）

- **D6 后端覆盖缺口（BUG-021）**：本机 Docker 起独立 MySQL 做 E03 断连注入（docker stop/toxiproxy，不碰共享开发库与生产）；actuator 已引入，补 Hikari 指标采集脚本；k6 浸泡 30–60 分钟低并发（复用 `scripts/loadtest/`）+ 并发梯度 10→50 VU 找 p95 拐点；全部开发机口径如实标注，不对生产做破坏性压测。
- **A3 金标扩充**：v2 60 条保持冻结；新增 `docs/ai-assistant/test-data/rag_testset_v3.json`（40 常规 + 30 对抗：品牌名子串陷阱、多药联合、剂量单位混淆、跨语言别名、提示词注入式提问）。`evaluate_rag.ps1` 已有 `-TestSet` 参数，只需补多集合并报表脚本。
- **E2 前端自动化 E2E（新增）**：现状 vitest 72/72 只覆盖组件/逻辑，页面链路靠人工与临时脚本（`verify_prod_0105.mjs` 等）。方案：frontend 加 `@playwright/test` devDependency + `frontend/e2e/` 8–12 条 spec（登录错密码提示、档案 CRUD+邀请+备注、筛查 HIGH 全链路、助手 SSE 回答+证据、记录筛选、管理端规则审核+对话审计），`playwright.config.js` 本地起 vite preview + 后端 jar；失败留 trace/截图；`npm run test:e2e` 一键。**仓库已于 2026-12-14 切换为 GitHub 公开仓（`https://github.com/Otmsc/AllergyLLM.git`，DEC-072；原自建 Git 106.53.194.250:90 已弃用），GitHub Actions 可用但本项目尚未配置 CI**；CI 形态为本地一键 + 可选服务器 cron 只读 smoke（测试账号+用后清理）。
- **用户提供**：无必需；生产 smoke 沿用 demo 测试账号。工时 D6 1 天 + E2 2 天 + A3 1–2 天。

## 五、方向 5：项目展示材料与实验证据（A4 + E3）

- **定位（诚实）**：本项目是工程集成创新（规则引擎权威 + 混合 RAG + Agent 白名单工具 + CRAG + 安全话术纪律），算法层新颖性有限；技术深度靠**受控实验设计**撑起，而非宣称新算法。
- **A4 材料**：正式 SRS（功能需求用例表 + 非功能需求 + 约束）、10–15 个核心用例描述（主/备流程）、系统架构图/部署图/Agent SSE 与筛查时序图（ER 图已交付 7 页）、演示视频与项目介绍材料。放 `docs/showcase/`。
- **E3 实验矩阵（新增，实验报告核心章节）**：
  - 实验一 检索消融：hash vs BGE-M3；BM25-only vs vector-only vs hybrid；阈值扫描曲线。指标 Recall@K/MRR/检索准确率/拒答正确率，冻结 v1/v2/v3+对抗集。
  - 实验二 单 Agent vs 多 Agent（E5 产出）：忠实度/幻觉率/安全合规率/延迟/token 成本。
  - 实验三 生成忠实度（E7 产出）：证据门控 on/off、CRAG 外部增强 on/off 对比。
  - 实验四 性能：向量缓存 on/off p95、并发梯度曲线、浸泡稳定性（开发机口径）。
  - 统计口径：固定温度/种子、每配置重复 3 次报均值±极差、LLM judge 人工抽检 20% 校准、金标冻结、失败案例如实列举。
- **用户提供**：项目介绍材料的形式与侧重点确认（演示视频时长、展示对象）。这是展示材料线唯一必需外部输入。

## 六、方向 6：扩展功能逐项

### 6.1 药物相互作用检查（E4，复用成分图谱，确定性规则引擎扩展）

- **方案**：与过敏筛查同构的**确定性规则引擎**（`screening/ScreeningService.java` 为权威范式），LLM 只解释不判定。新增 `deploy/migrations/V011__drug_interaction_rule.sql`：成分对（规范化排序唯一约束）、严重度 LOW/MODERATE/HIGH、机制、证据来源/URL、状态 PENDING/APPROVED/REJECTED、审核留痕。检查流程：用户当前用药（`medication_record`）+ 候选药 → 经 `drug_ingredient`（220 关联）展开成分 → 成对匹配 APPROVED 规则 → 最高严重度 + 证据列表；成分信息不全 → 明确「不可判定」清单；无匹配 → 「未发现已知相互作用≠安全」。
- **种子数据**：30–50 对权威证据卡（华法林+NSAIDs 出血、ACEI+保钾利尿剂 高钾、他汀+贝特 肌病、MAOI+SSRI 5-HT 综合征、地高辛+胺碘酮、喹诺酮+钙/铁螯合、头孢哌酮/甲硝唑+酒精双硫仑样反应等），人工审核后 APPROVED；PENDING 不进判定（红线沿用）。
- **新建文件**：V011 迁移、`interaction/InteractionService.java` + Controller + DTO、`mapper/InteractionRuleMapper.java`、前端筛查页「相互作用」模式（`SearchView.vue`/`ResultView.vue` 扩展或新 tab）、助手白名单只读工具 `INTERACTION_CHECK`（`agent/tool/`，审计沿用）。
- **测试**：已知对 HIGH、多成分展开、成分缺失诚实、PENDING 排除、跨用户 403、无匹配话术；mvn 全量 + 真实接口探针。
- **用户提供**：种子规则审核决策（或授权按证据卡建议执行）。无其他。预估 2–3 天。

### 6.2 说明书拍照 OCR 入库（D1，分支已预留）

- **方案**：本机装 Python 3.11（与 3.15 共存）→ venv `paddlepaddle`(CPU)+`paddleocr` → 真实样本跑 `scripts/ocr_pdf.py` → PdfParser OCR 分支联调（`RAG_OCR_ENABLED=true` 仅本地）→ 产物 `ocr=true` 低置信标记，人工审核不放松；生产默认关闭（1.8G 内存）。扩展：前端上传入口接受 jpg/png 拍照件，走同一 OCR 脚本。
- **用户提供**：同意安装 Python 3.11（约 500MB 依赖）+ 1–2 份扫描/拍照说明书样本。预估 1 天。

### 6.3 多 Agent 拆分「检索-校验-生成」对比（E5，实验性，默认不上生产）

- **方案**：保留 `AgentOrchestrator` 单 Agent 为基线；新增配置 `AI_AGENT_PIPELINE=single|multi`（`AgentProperties`）与 `agent/pipeline/` 包：RetrievalStage（查询改写+工具调用，复用 `ToolRegistry`）→ VerificationStage（确定性守卫：实体存在性/证据充分性/规则权威校验 + LLM 批判输出结构化 JSON `{sufficient, unsupported_claims[]}`）→ GenerationStage（仅基于已验证证据+规则输出作答）。同模型同工具，2–3 次 LLM 调用 vs 单 Agent 1–2 次；每阶段审计（`ToolAuditService` 扩展事件类型），SSE 增阶段事件。
- **对比实验（实验二）**：新增 `scripts/compare_agent_pipelines.mjs`，冻结题集双模式跑批，采集延迟/token/忠实度（E7）/医疗安全集（M01–M10）合规率；**未证明更优前生产默认 single**，成本与延迟劣化如实报。
- **用户提供**：无（DeepSeek Key 已有；评测 token 成本预计十几元内）。预估 3–4 天含实验。

### 6.4 长辈模式 / 语音输入（E6）

- **长辈模式（一期，纯前端免费）**：`prefs.js` 增开关（localStorage 持久），CSS 变量字号缩放 + 高对比主题类 + 简化导航大按钮（问药师/我的档案/用药记录/急救卡）+ 答案朗读按钮（浏览器内置 `speechSynthesis` zh-CN，能力检测降级）。
- **语音输入（一期诚实降级）**：Web Speech API（`webkitSpeechRecognition`）能力检测可用才显示麦克风；国内 Chrome 依赖 Google 服务不可靠，不可用时明确提示改文字输入，不假装支持。
- **语音二期（可选，复用 B1 Key）**：`MediaRecorder` 录音 ≤60s → 后端代理 `POST /api/voice/transcribe` → SiliconFlow `SenseVoiceSmall`（OpenAI 兼容 audio 接口，有免费额度）；Key 只在后端 env；独立限额（建议 20 次/日，沿用 `WebSearchQuotaService` 模式）；音频不落库只转写。
- **用户提供**：一期无；二期复用 SiliconFlow Key。工时 1+1 天。

### 6.5 NMPA 等权威数据源对接

并入 E1（见三）：不单独造同步服务，走「公告定向采集 + 博查定位 + 审核管线」，来源留痕可追溯。

### 6.6 RAGAS 类生成忠实度评测（E7，补齐「只评检索不评生成」空白）

- **方案**：新增 `scripts/evaluate_generation.py`（Python 3.11，与 D1 共用环境，仅 requests 轻依赖），自实现 **RAGAS 类轻量口径**（如实标注非原版 ragas 库，避免 langchain 重依赖）：
  - faithfulness：答案 claim 分解 → 逐条对证据上下文做蕴含判定（DeepSeek 作 judge，temperature 0，固定 prompt 版本，结构化 JSON 输出）；
  - answer relevancy：问题-答案相关性 judge 评分；
  - citation completeness：证据 ID 引用完整性（确定性校验，不依赖 judge）；
  - 拒答正确率：对金标「应拒答」题确定性判定。
- **流程**：冻结题集 → 非流式 Agent 采集答案+上下文+工具结果 → judge 评分 → `docs/ai-assistant/test-data/generation_eval_results.json` + 合并报表；对比维度：单/多 Agent、CRAG on/off、hash/语义嵌入；人工抽检 20% 校准 judge 偏差。
- **成本**：约 100 题 × 4 配置 × 3 次 judge 调用 ≈ 1200 次 DeepSeek 调用，费用元级到十几元；Key 已有。
- **用户提供**：无必需（Python 3.11 同意与 D1 共享）。预估 2 天。

## 七、推荐里程碑

1. **M1 主线（Key 到位即跑）**：A1 部署 0.10.8 → A2 向量缓存 → B1 语义接入 → B2 守卫 → v1/v2 复测销 BUG-045/046。
2. **M2 数据与测试**：E1 知识扩充第一批（200 药/180 文档）+ A3 金标 v3 + D6 覆盖缺口 + E2 自动化 E2E。
3. **M3 实验与扩展**：E7 忠实度评测 → E5 多 Agent 对比实验 → E4 相互作用检查（种子审核穿插）。
4. **M4 运营与体验（资源到位穿插）**：C1/C2/C3 + E6 长辈模式/语音 + D1 OCR。
5. **M5 展示材料收尾**：A4 SRS/用例/图 + E3 实验报告整合 + 演示视频与项目介绍材料。

## 八、需要用户准备/提供的清单（汇总）

| # | 事项 | 用途 | 必需性 | 成本/等待 |
| --- | --- | --- | --- | --- |
| 1 | 部署确认（0.10.8 + V009 上生产） | A1 | 建议立即 | 0 |
| 2 | SiliconFlow API Key（注册+实名后创建） | B1/B2 必需；E6 语音二期复用 | **最推荐** | 免费注册，BGE-M3 有免费额度 |
| 3 | 项目介绍材料形式与侧重点确认（演示视频时长/展示对象） | A4/E3 展示材料线 | 展示材料线必需 | 0 |
| 4 | 域名 + ICP 备案 + DNS 控制权 | C1 正式 HTTPS | 可选（展示加分） | 几十元/年 + 备案 1–2 周 |
| 5 | OSS Bucket + RAM 子账号 AK | C2 异地备份 | 可选 | 元级/月 |
| 6 | 新 DeepSeek Key（独立生产，设月限额） | C3 | 可选 | 按量 |
| 7 | 同意本机安装 Python 3.11（+1–2 份扫描/拍照样本） | D1 OCR + E7 评测共用 | 可选 | 约 500MB |
| 8 | 审核决策/授权：10 条 PENDING 规则 + E4 种子 30–50 对 + E1 A 级直通范围 | D5/E4/E1 | 可授权按证据卡建议执行 | 人工工时 |
| 9 | 规模目标确认（200/300 药）+ 前端点单（长辈模式/语音/证据预览等挑选） | E1/E6/D4 | 可选 | 0 |

> Key/AK 交付沿用既有约定：只进环境变量与服务器 `.env`(600)，不入仓库、不入文档、不入日志。

## 九、红线重申（所有扩展项共同遵守）

1. 规则引擎是风险结果唯一权威；LLM（含多 Agent 校验阶段）只解释不判定；相互作用检查同构适用。
2. 「未发现已知匹配/相互作用」不得表述为绝对安全；成分不全必须诚实「不可判定」。
3. 金标冻结，不为通过率改标注；评测数字如实，开发机/生产口径分开标注。
4. PENDING 规则不进风险判定；冲突检测永远提示非裁决。
5. 生产共享服务器（MiShop/TCM 共存）不得破坏；推送/部署/表结构变更需用户确认。
6. 知识扩充不 bulk 抓取商业库，来源与许可留痕；无可靠证据不编造字段与图片。
7. 本轮纯构思，未动代码、未提交 Git；实施逐项按 SKILL §1b 确认后启动，完成后按 §1c 落档。
