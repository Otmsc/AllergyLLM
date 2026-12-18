# 项目学习指南（LEARNING_GUIDE）

> 更新时间：2026-12-18（DEC-076 外部评审整改同步：40 表口径、ER 9 页、确认/同意/限流学习点补述）
> 事实口径：后端 **0.11.1**（本地含 DEC-076 整改未部署，生产为 DEC-070 版本）；文中全部路径、配置与数字均来自仓库真实文件与实测记录（出处见各节「相关记录」）。
> 适用对象：新接手开发者/学习者、新接手的 Agent、想以本项目为样本学习「全栈 + AI 应用开发」的读者。
> 配套文档：`docs/DOCUMENT_INDEX.md`（全仓库文档地图）。文档与代码冲突时，以代码为准。

## 0. 项目一页纸

- **定位**：药安鉴——药物过敏智能筛查平台，**演示环境、仅测试数据**。个人独立开发、已真实云服务器部署的 Vue 3 + Spring Boot 全栈 + AI 应用项目，叠加完整 AI 助手链路（知识图谱 → 混合 RAG → LLM → 单 Agent）。
- **核心闭环**：用户过敏档案 × 药品成分图谱 → **确定性规则引擎筛查（风险唯一权威）** → LLM 只负责解释与整理，不做风险判定。
- **技术栈**：Vue 3.5 + Vite 5.4 + Element Plus 2.8 / Java 17 + Spring Boot 3.2.5 + MyBatis-Plus 3.5.7 / MySQL 8.0.34 / DeepSeek（对话）+ SiliconFlow BAAI/bge-m3（语义向量）/ Docker Compose + Nginx。
- **规模**：40 张表（V011 `user_consent`/`family_invitation` 后，DEC-076）、27 Controller（DEC-076 删 assistant 增 consent 后仍 27）；139 药品、290 成分、220 药-成分关联、78 条 APPROVED 规则（另 10 条 PENDING）；RAG 120 文档 / 1245 分段 / 160 来源。
- **生产形态**：阿里云 ECS（2 vCPU / 1.8GB + 2GB swap），`/opt/yaoanjian` 三容器，经宿主 nginx 接入 `http(s)://101.37.241.65/yaoanjian/`（HTTPS 为自签名 IP 证书，无域名）。
- **五条铁律**（先背下来再读代码）：
  1. 规则引擎输出是风险结果的唯一权威，AI 文本必须与之一致。
  2. 只有 APPROVED 知识能进正式证据；外部网页证据永远标 EXTERNAL/UNVERIFIED，不进规则引擎。
  3. 未命中 ≠ 安全：查不到就说查不到，绝不输出「绝对安全」。
  4. 用户数据写入必须两段式确认（草稿 → 用户确认 → 真实写入）。
  5. Key 只进环境变量/服务器 `.env`(600)，永不入 Git。

## 1. 学习路线总览

| 阶段 | 主题 | 核心目录 | 权威文档 | 关键记录 |
| --- | --- | --- | --- | --- |
| 0 | 环境与启动 | `scripts/`、`backend/.run/`（本地） | CURRENT_CONTEXT、DEPLOYMENT_GUIDE | DEC-032/048/049/061 |
| 1 | 数据库与知识建模 | `deploy/migrations/`、`docs/design/` | AI_KNOWLEDGE_GRAPH_DESIGN、AI_KNOWLEDGE_DATA_DICTIONARY | DEC-004/027/051/058 |
| 2 | 后端骨架与业务闭环 | `backend/.../common、knowledge、screening、medication` | PROJECT_OVERVIEW | DEC-011/015/016/020 |
| 3 | 认证与安全 | `backend/.../security、family、user` | AI_AGENT_SECURITY | DEC-012/055/057 |
| 4 | 前端工程 | `frontend/src/` | design-system、page-design-spec | DEC-031/041/050/054/055/058/061 |
| 5 | AI 全链路 | `backend/.../kg、rag、llm、agent、chat` | docs/ai-assistant/ 全部 | DEC-026~030/036~039/043/047/061 |
| 6 | 测试与质量 | `scripts/verify_*`、`docs/testing/` | AI_TEST_PLAN、AI_TEST_REPORT | DEC-021/033/047 |
| 7 | 部署与运维 | `deploy/` | docs/deployment/ 四份 | DEC-034/052/053/056/061 |
| 8 | 演进方向 | — | AI_GAP_CLOSURE_PLAN、AI_CAPABILITY_ROADMAP | DEC-059/060 |

建议节奏：阶段 0–2 各半天，阶段 3–4 各一天，阶段 5 两到三天（项目精华），阶段 6–7 各一天，阶段 8 选读。

## 2. 阶段 0：环境与启动

**目标**：独立把 MySQL + 后端 8080 + 前端 5173 跑起来，并能解释每个环境变量的作用与缺失后果。

工具链：JDK 17、Maven、Node 18+、MySQL 8、IDEA（后端）+ VSCode（前端）。启动顺序：MySQL → 后端 `AllergyApplication`（8080）→ `npm run dev`（5173，Vite 代理 `/api` → 8080）。

关键环境变量（`backend/src/main/resources/application.yml`，全部有默认值或显式降级）：

| 变量 | 用途 | 缺失时行为 |
| --- | --- | --- |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | MySQL 连接 | 默认本地 root 空密码，不匹配则启动失败 |
| `JWT_SECRET` | JWT 签名 | 无默认密钥（0.8.0 起移除），必须注入 |
| `LLM_API_KEY` | DeepSeek 对话 | 降级本地规则模板，不伪造模型输出 |
| `AI_EMBEDDING_BASE_URL/API_KEY/MODEL/DIM` | 语义向量（bge-m3，1024 维） | 降级本地哈希向量（明确降级，非语义） |
| `RAG_VECTOR_MIN_SCORE` | 向量相似度阈值 | -1 自动：哈希 0.10 / 远程 0.30；**生产显式 0.46** |
| `WEB_SEARCH_API_KEY` | 博查付费搜索 | 仅 Bing 基础源，失效时无付费兜底 |
| `AGENT_TOOL_TIMEOUT_MS` | 单工具超时 | 默认 8000ms（BUG-054 后从 3000 放宽） |

**必踩的坑（前人替你踩过了）**：
- 端口 8080 被旧进程占用 → DEC-032。
- 前端秒起、IDE 冷启动数十秒，窗口内代理拒连报「无法连接服务器」→ DEC-048，`http.js` 已内置就绪探测重试；自检用 `scripts/check_dev_ready.ps1`。
- 局域网 IP（开发机）与公网 IP（云服务器）是两套环境 → DEC-049。
- **IDE 运行配置未注入 `AI_EMBEDDING_*` 时本地走哈希降级**，语义检索效果与生产不同 → DEC-061；升级版本后 IDE 必须 Rebuild + 重启（DEC-037 曾实测到旧进程）。
- `backend/.run/start-8081.ps1` 的 `-Jar` 默认值滞后，需显式传当前版本。

**完成标志**：`check_dev_ready.ps1` 三段全绿；Swagger（`/swagger-ui.html`）可打开；登录 demo 账号走通。

## 3. 阶段 1：数据库与知识建模

**目标**：看懂 40 张表为什么这样拆，理解「别名召回、来源溯源、审核状态机、幂等迁移」四个模式。

40 表 = 基线 20（`docs/design/schema.sql`）+ 迁移新增 20（V002 9 张、V003 3 张、V004 2 张、V005 2 张、V008 1 张、V010 1 张、**V011 2 张**；V006/007/009 仅加列）。按域分组：

| 域 | 表 |
| --- | --- |
| 用户与档案 | sys_user、user_profile、profile_access（V009 加 member_remark）、profile_allergy |
| 过敏原字典 | allergen、allergen_alias、allergen_reaction |
| 药品知识 | drug、drug_alias、drug_source、drug_category、drug_instruction、ingredient、ingredient_alias、ingredient_source、ingredient_category、drug_ingredient、ingredient_allergen、knowledge_source、knowledge_reaction |
| 筛查与建议 | screening_record、screening_detail、ai_advice_record |
| 用药与反应 | medication_record、adverse_reaction |
| 知识治理 | knowledge_audit_log、knowledge_import_batch、knowledge_import_error、knowledge_schema_version |
| AI 会话与 RAG | ai_rag_document、ai_rag_chunk、rag_schema_version、ai_conversation、ai_conversation_message、ai_tool_call_log、agent_pending_write、ai_web_search_usage、ai_llm_usage（V010，token/延迟/成本用量，不记录正文） |
| 同意与邀请（V011，DEC-076） | user_consent（版本 v2.0/purpose/撤回留痕）、family_invitation（不透明邀请 token 的 SHA-256 哈希/一次性 accepted_at/revoked_at/expires_at） |

**学习要点**：
1. **别名表**（drug_alias/ingredient_alias/allergen_alias）：商品名/通用名/英文名多路召回，是检索准确率的地基。
2. **来源表**（drug_source/ingredient_source/knowledge_source）：字段级溯源，每个事实能回答「从哪来」（DEC-009/044/045）。
3. **审核状态机**：规则 APPROVED/PENDING，只有 APPROVED 参与正式筛查与正式证据（DEC-044 批量审核留痕）。
4. **幂等迁移**：`deploy/migrations/V002~V011` 每个都可重复执行；加列用存在性检查 + 版本表登记（V009 是范本，DEC-058）；**存量库升级须手动执行新迁移（当前 V011），`02-migrations.sh` 仅空库首次自动**。
5. **快照同步**：开发库 → 生产库用 18 张知识表快照导入，用户表不动（DEC-052）。
6. **凭证最小化（DEC-076）**：邀请 token 明文只出现一次，库内仅存 SHA-256 哈希——与密码 BCrypt 同理，拖库不等于凭证泄露。

核心文件：`docs/design/schema.sql`、`deploy/init/01-schema.sql`、`deploy/migrations/`、`docs/design/ER_DIAGRAM.drawio`（**9 个物理页**：逻辑第 1–8 页（3 模块联系图 + 总览第 4 页 + 3 属性页 + 第 8 页同意与邀请）+ 第 8 页属性页（物理索引 9），**40 实体/410 属性**；DEC-076 重生成，避障路由 11 条零穿框）。

相关记录：DEC-004（DDL 用隔离临时 MySQL 验证）、DEC-027（V002 知识图谱）、DEC-051（ER 重绘）、DEC-058（V009）、DEC-076（V011 + ER 9 页）。

## 4. 阶段 2：后端骨架与业务闭环

**目标**：追通一次「用药风险筛查」的完整调用链，理解分层与统一响应。

后端按业务域分 20 个包（`backend/src/main/java/com/hnucm/allergy/`）：admin、agent、ai、allergen、chat、common、config、consent（DEC-076 新增）、conversation、family、kg、knowledge、llm、mapper、medication、profile、rag、screening、security、user（旧 assistant 包已随 DEC-076 删除）。

**骨架四件套**（`common/`）：`ApiResponse` 统一响应、`ErrorCode` 错误码、`BizException` + `GlobalExceptionHandler` 统一异常（缺参 400 而非 500，BUG-020）、`PageView` 分页。

**业务闭环**：药品（knowledge 包 `DrugService`）→ 成分关联（drug_ingredient）→ 成分-过敏原规则（ingredient_allergen + knowledge_reaction/allergen_reaction）→ 用户档案（profile 包）→ **筛查引擎 `screening/ScreeningService`**：成分展开 → APPROVED 规则匹配 → 风险分级 → `screening_detail` 快照落库（结果可复现，不受后续数据变更影响）。

用药/反应记录（medication 包）与档案 CRUD 是标准 MyBatis-Plus 实践；注意删除被外键引用的记录要先处理引用（BUG-058 教训，`MedicationService`/`ProfileService` 均有此模式）。

相关记录：DEC-011（两个真实缺陷）、DEC-015（管理端五组接口）、DEC-016（集中修复）、DEC-020（基础数据）。

**练习**：从 `ScreeningController` 入口画一张序列图，标出每一步读哪张表。

## 5. 阶段 3：认证与安全

**目标**：能解释每个接口「谁能调、凭什么、越权会怎样」。

核心文件（`security/`）：`JwtUtil`（JJWT 0.11.5，有效期 2h）、`JwtAuthFilter`、`SecurityConfig`（BCrypt 密码哈希；放行 ASYNC/ERROR dispatch，BUG-055）、`SecurityUtils`/`AuthUser`（当前用户上下文）。

**学习要点**：
1. **归属校验**：会话、档案、用药记录全部校验 owner；跨用户访问 DENIED（阶段七 S01–S09 实测）。
2. **家属共享（DEC-076 改造）**：邀请为**不透明一次性随机 token**（`family_invitation` 存 SHA-256 哈希，可撤销 revoked_at、过期 expires_at 7–28 天，撤销成员同步作废未使用邀请；旧无状态 JWT 邀请形态已废弃），VIEW/EDIT 两级权限；备注仅所有者可改（DEC-058）；**发起筛查要求 EDIT，VIEW 只读（DEC-076）**。
3. **令牌类型隔离（DEC-076）**：登录 JWT 带 `typ=access`，`JwtUtil.parse` 拒绝其他 typ——不同用途的凭证不可互换（外部评审 P0：邀请 JWT 曾可当登录令牌）。
4. **401 语义分流**：登录接口 401 = 凭据错误要弹提示；其余 401 = 会话过期要清态跳转。前端 `http.js` 按 URL 分流（BUG-053，DEC-055）。
5. **同意与数据主体权利（DEC-076）**：服务端 `user_consent`（v2.0、可撤回）；健康写操作强校验档案所有者有效同意（40302）；`GET /api/users/me/export` 导出、`DELETE /api/users/me` 注销即删+匿名化；法务正文 `/legal/*` 免登录。
6. **限流与锁定（DEC-076）**：`RateLimitFilter`+`RateLimitService`（进程内单实例口径）——登录 20 次/分/IP、注册 5 次/时/IP、AI 60 次/分/IP + 100 次/日/用户 + 2000 次/日全局费用熔断；登录 15 分钟内失败 5 次锁定；错误码 42901；多实例需外置限流（已知限制）。
7. **Agent 安全**：工具白名单、提示词注入防护、确认写入、审计——见阶段 5.4 与 `AI_AGENT_SECURITY.md`。

相关记录：DEC-012/055/057/076；`docs/testing/AI_SECURITY_REVIEW.md`。

**练习**：用 curl 带 A 用户 token 请求 B 用户的 conversationId，验证拒绝路径。

## 6. 阶段 4：前端工程

**目标**：理解「无 Pinia 的轻量状态管理 + 手写 SSE 客户端 + 医疗场景的可信 UI」。

结构：10 个用户业务视图（Login/Consent/Search/CommonDrugs/DrugDetail/Candidates/Result/Records/Profile/Assistant）+ LegalView（法务页 `/legal/*` 免登录，DEC-076）+ 7 个管理视图（Overview/Users/Drugs/Reference/Rules/Medications/Conversations）；`router/index.js` 路由守卫（含健康页同意守卫，DEC-076）；`stores/`（auth/prefs/session/consent）用自定义 reactive，未引 Pinia。

**值得精读的四个文件**：
1. `api/http.js`：axios 封装；401 按 URL 分流（DEC-055）；连接级失败自动探测后端就绪后重试一次（DEC-048）。
2. `api/ai.js`：不用 EventSource，用 **fetch + ReadableStream 手写 SSE 解析**（可带 Authorization 头），AbortController 停止，settled 标记防止 done 之后误报中断（BUG-027）。
3. `utils/markdown.js`：marked 渲染 + **DOMPurify 消毒**，LLM 输出按不可信文本处理。
4. `utils/debounce.js`：300ms 防抖（flush/cancel/pending），全站 10 处搜索接入（DEC-061）。

其他要点：`components/assistant/` 三卡片（RiskResultCard 四态风险 / EvidencePanel 证据展开 / ConfirmCard 确认写入）；`utils/assets.js` 子路径前缀（BUG-050）；HTTP 非安全上下文 clipboard 不可用需 execCommand 降级（BUG-059）；BLISTER 设计体系 `styles/tokens.css`；ECharts 6 用于管理端饼图与成分关系图（DEC-018/041）。

诚实口径：`frontend/package.json` 版本号 0.3.0 与后端不同步，**系统版本以后端 `pom.xml` 为准**。

相关记录：DEC-031/041/050/054/055/058/061；`docs/design/design-system.md`。

## 7. 阶段 5：AI 全链路（项目精华）

阅读顺序：知识图谱 → RAG → LLM → Agent → 会话体验。对应 AI 八阶段的二~六。

### 7.1 知识图谱与数据管线（kg / knowledge 包）

- `kg/KnowledgeGraphController` + `KnowledgeQueryService`：10 个 `/api/knowledge/**` 查询接口；CSV/XLSX 导入（POI 5.2.5）+ 错误导出（knowledge_import_batch/error 留痕）。
- `knowledge/DrugIngestionService`：药品入库与字段级溯源。
- 数据丰富实战：DEC-044（成分 +87、规则 3→78、DailyMed 图片）与 DEC-045（博查付费图搜 + openFDA 补字段，11 药判错保留占位——**宁缺毋假**）。
- 文档：`AI_KNOWLEDGE_GRAPH_DESIGN.md`、`AI_KNOWLEDGE_IMPORT_GUIDE.md`。

### 7.2 混合 RAG（rag 包，五个子包）

**入库管线**（`rag/document/`）：`DocumentParser`（PDFBox 3.0.3 / POI / TXT）→ `TextCleaner` → `DocumentChunker`（450 字/80 重叠）→ `DocumentMetadataExtractor` → 审核 → `EmbeddingService` 向量化。扫描版 PDF 走外部 OCR 命令分支（默认关闭，`scripts/ocr_pdf.py` 储备）。

**检索管线**（`rag/retrieval/` + `rag/query/`）：
1. `ChineseTokenizer` 中文分词 → `Bm25Index`/`Bm25Retriever`（k1=1.2、b=0.75，药名/成分/过敏原精确命中加权 6.0/2.5/2.0）。
2. `VectorRetriever`：**不可变向量快照**（启动预热 + 原子替换，查询零 DB 读取，DEC-061）；bge-m3 1024 维，生产阈值 0.46。
3. `RrfFusionService`：RRF 融合（k=60，BM25 权重 1.2 / 向量 1.0），TopK 5。
4. `RagGraphEnhancer` 图谱增强 + `ConflictDetector` 矛盾提示（来源权威分级+日期，提示非裁决）。
5. `DrugEntityGuard` 库外药名守卫（27 词缀确定性词典，治 BM25 子串误召回，DEC-061）。

**降级链**：远程 Embedding 失败 → 查询路径降级哈希（BM25 仍工作）；但 **reindex 路径 strict 失败 + 3 次重试**，禁止静默降级（BUG-060）。

**评测**：`scripts/evaluate_rag.ps1` + 金标 v1/v2/v3（`docs/ai-assistant/test-data/`，合计 150 条）。语义终评 v1 20/20（MRR 0.9688）、v2 59/60（MRR 0.9057，唯一失败 V2-23 桃子专题缺失=知识缺口）、v3 61/70（MRR 0.9328，九条失败冻结=BUG-045/046/061）。DEC-069 补齐 NDCG@5/@10、BM25/向量/混合九组通道消融（三个集合混合通道均最优）与忠实度 36 条双轨评测（确定性断言为准 + LLM judge 参考，run2 36/36 hardFail=0）。BM25 预热把首查 P95 从 793ms 降到 286ms（哈希时代，DEC-047）。

文档：`AI_RAG_DESIGN.md`、`AI_RAG_OPTIMIZATION_PLAN.md`（§9/§10 实施记录）、`AI_RAG_EVALUATION_V3.md`。相关记录：DEC-028/047/061/069。

### 7.3 LLM 服务（llm 包）

- `LlmProvider` 接口 + `DeepSeekLlmProvider`：可换提供方；超时 15s/连接 5s/重试 2 次/退避 500ms/temperature 0.3/maxTokens 1024/流读 30s。
- `PromptRegistry` + `resources/prompts.yml`：六类场景 Prompt 独立管理；**输出纪律**（只答所问、禁叙述内部工具/审核机制、查不到统一「未查询到相关信息」，DEC-037/039）。
- 降级链：LLM 不可用 → 本地规则模板，回答来源五态（RULE_ENGINE/KNOWLEDGE_BASE/LLM_GENERAL/LOCAL_TEMPLATE/EXTERNAL_AUGMENTED）全链路持久化（V008）。
- 文档：`AI_LLM_SERVICE.md`、`AI_PROMPT_DESIGN.md`。相关记录：DEC-029/036/037/039。

### 7.4 单 Agent 与工具（agent 包）

- `AgentTool` 统一接口 + `ToolRegistry` 白名单，**7 个业务工具**（`agent/tool/`）：DrugLookup、ProfileAllergy、IngredientLookup、RiskScreening、KnowledgeSearch、MedicationDraft、ReactionDraft。
- `ToolParamSpec` 统一参数校验（DEC-069）：7 工具声明式 schema（类型/必填/长度/枚举），权限校验后、execute 前拦截，负向矩阵单测覆盖。
- `AgentOrchestrator` **确定性调度**（不是自由 ReAct）：紧急症状 120 短路 → 话题门禁（宽词表覆盖口语）→ 意图路由 → 工具调用（单次 ≤5 个、单工具 8s 超时、KNOWLEDGE_SEARCH 超时重试一次）→ 风险一致性校验 → 审计。
- **多轮上下文（DEC-069）**：指代消解 `effectiveDrug` 承接上轮药名、筛查追问标记 + 裸药名恢复筛查意图、话题门禁扩充新药词缀与用法关键词（multiturn 专项 20/20）。
- **两段式确认写入（DEC-076 加固）**：Draft 工具只产草稿（agent_pending_write）→ 前端 ConfirmCard → 用户确认 → 真实写入（PendingWriteService）。确认判定为**整句精确匹配肯定词白名单**（确认/确认写入/是的/好/好的/可以/对/嗯/写入吧/帮我写入，仅容忍句末标点）+ **紧邻性**（上一条助手消息含成功草稿工具）+ **草稿 TTL 30 分钟** + 取消词显式取消；`executePending` 先 **CAS 认领**（条件更新 PENDING→EXECUTED）再写业务，防并发双写。疑问句/否定句/跨话题肯定词不再触发写入。草稿确定性抽取频次/剂量/日期/严重度并回显供核对（DEC-076）。
- **CRAG 外部增强**（`agent/websearch/`）：检索不足时 Bing 网页抓取 → 失效切博查 API；限额 50 次/人/日 + 全局 200 次/日 + 30s 间隔（MySQL 原子扣减）；外部证据 EXTERNAL/UNVERIFIED 永不进规则引擎。
- **审计与清理**：ai_tool_call_log 全量留痕；管理端对话审计页（DEC-043）；保留 90 天，每日 03:30 cron 清理（AiAuditCleanupService）。
- 文档：`AI_AGENT_ARCHITECTURE.md`、`AI_AGENT_TOOLS.md`、`AI_AGENT_SECURITY.md`、`AI_CRAG_FEASIBILITY_REVIEW.md`。相关记录：DEC-030/036/037/038/043/056/069。

### 7.5 会话与助手体验（chat / conversation / assistant 包）

- `chat/ChatService` + `ChatController`：`/api/ai/chat` 与 `/chat/stream`（SseEmitter 180s）；回答统一结构 answer/citations/relatedDrugs/riskResult/warning/conversationId。
- `conversation/ConversationService`：会话 CRUD + 归属校验 + answer_source 持久化。
- ~~`assistant/` 是早期 P5「AI 辅助建议」~~（**DEC-076 已删除**：旧 `/api/assistant/status|chat` 栈下线，前端死定义同步删除，当前 UI 统一 `/api/ai/*`；结果页四段建议在 `ai/` 包）。
- 前端：`AssistantView.vue` + 三卡片 + `api/ai.js`（见阶段 4）。
- 相关记录：DEC-029/031/035/043。

### 7.6 质量评估与 AI 工程化（DEC-069/070）

- **一键质量回归**：`scripts/run_quality_regression.ps1`（强制 :8082 隔离栈守卫 + 8 个 -Skip 开关）串起 mvn / vitest / RAG 三集合 / 忠实度 / multiturn / faults / stats，汇总 JSON 落 `test-data/quality_regression_summary*.json`；run1 10 步 5 败 → TDD 修复 → run2 6/6 PASS。
- **Usage 采集与统计**：V010 `ai_llm_usage` 记录 model/tokens/首 token 延迟/总耗时（不记录问答正文），随审计 03:30/90 天清理；`GET /api/admin/ai/stats?days=7` 输出工具成功率/任务完成率/P50/P95/成本估算（配置单价估算，非账单），管理端统计卡片展示。
- **生产专项断言**：`scripts/verify_prod_0111.mjs` 10/10（stats 结构与窗口 clamp、llmCalls≥1 证明 V010 生产生效、越权 401/40301、新旧 bundle 404/200）。
- 相关记录：DEC-069/070；`AI_FOUR_STAGE_OPTIMIZATION_PLAN.md`、`AI_RAG_EVALUATION_V3.md`。

## 8. 阶段 6：测试与质量保障

**目标**：理解本项目的五层测试体系，学会「真实断言 + 留痕」的回归文化。

| 层 | 工具 | 当前基线 |
| --- | --- | --- |
| 单元测试 | mvn test / vitest | 后端全量通过（DEC-069 基线 337/337；DEC-076 总数见回归报告）、vitest **98/98**（16 文件，DEC-076） |
| 真实接口探针 | `scripts/verify_*.ps1/.mjs` | 阶段七合计 **169/169**（医疗 M01–M10、安全 S01–S09、异常注入 16/16）；DEC-067/069 增断连注入 18/18、multiturn 20/20、faults 18/18 |
| RAG 评测 | `evaluate_rag.ps1` + 冻结金标 | v1 20/20、v2 59/60、v3 61/70（Recall@K/MRR/NDCG/耗时，九组消融）；忠实度 36/36 hardFail=0（DEC-069 run2；F-03 改阴性用例待复跑，DEC-076） |
| 性能压测 | k6（`scripts/loadtest/`） | 3m20.7s、1940 请求 0 失败；drug p95 16.06ms、rag p95 118.67ms、SSE p95 3.37s、7108 事件 0 错；RSS 峰值 913.3MB、MySQL 连接恒 11；DEC-067 增 100 VU 压测 23539 请求 0 失败、60min 浸泡 1551 请求 0 失败 |
| 真实浏览器 + 生产断言 | Playwright E2E + `verify_prod_0105/0111.mjs` | E2E **20/20**（DEC-067；DEC-076 增同意断言，本轮未本地复跑，见 CI/回归报告）；0.11.1 升级断言 **21/21 + 10/10**（DEC-070；DEC-076 起探针 https 化） |

**回归记录规范**：每轮改动一份 `docs/testing/regression-*.md`，必含复现步骤、根因、修复、真实测试数字、已知限制；映射表见 `DOCUMENT_INDEX.md` §3.2。测试数据必须清理（带守卫 SQL + 先备份）。

相关记录：DEC-021/033/047；`AI_TEST_PLAN.md`、`AI_TEST_REPORT.md`。

## 9. 阶段 7：部署与运维

**目标**：看懂「小内存共享服务器上的安全发布链」，能独立执行一次升级与回滚。

**编排**（`deploy/docker-compose.prod.yml`）：mysql 8.0.34（mem 512m、buffer 128M、max-conn 80，**仅 internal data 网络，不暴露公网**）/ backend（768m）/ nginx（64m，绑 127.0.0.1:8090，由宿主 nginx 增量接入 `/yaoanjian/`，与既有项目共存）；4 命名卷、日志 10m×3 轮转、健康检查、自动重启。

**发布链**：`local/upload.ps1`（**清理旧产物**，BUG-048 教训）→ 存量库**手动执行新迁移**（`02-migrations.sh` 仅空库首次初始化自动执行，V009/V010/V011 均此模式）→ `scripts/deploy.sh up`（自动预备份 → 重建 → 健康检查）→ `verify_prod_0105.mjs` 21 断言（含静态资源实拉、双登录、筛查 HIGH/MATCHED、SSE done、越权 401/403）+ 版本专项脚本（0.11.1 轮 `verify_prod_0111.mjs` 10/10）→ 失败 `deploy.sh rollback <版本>`。DEC-076 起探针走 https（自签名证书仅探针跳过校验）；宿主 nginx 对 /yaoanjian/ HTTP 入口 301 强跳 HTTPS，安全头经 security-headers.conf snippet 显式 include。

**备份**：每日 7 份 + 每周 4 份保留；DEC-076 起 gzip 后 **AES-256-CBC 加密**（openssl -pbkdf2 -iter 200000，口令 BACKUP_PASSPHRASE 仅服务器 .env，未配置拒绝备份），仅存 `.sql.gz.enc`（600）；restore.sh 支持解密并兼容旧 .gz，演练期望表数 40。**恢复能力靠真实演练验证**（DEC-034 独立库恢复 + 行数比对），不是「备份命令成功」就算数。

**四个生产逃逸教训**（详见阶段 12）：BUG-048 双 jar 覆盖、BUG-049 权限白屏、BUG-052 index 缓存、BUG-054 超时误杀。

文档：`DEPLOYMENT_GUIDE.md`、`SERVER_OPERATIONS.md`、`DEPLOYMENT_CHECKLIST.md`、`DEPLOYMENT_ACCEPTANCE.md`。相关记录：DEC-034/052/053/056/061/069/070。

## 10. 阶段 8：演进方向（选读）

- `AI_GAP_CLOSURE_PLAN.md`（DEC-059）：15 项短板四组 A/B/C/D；**A1 生产升级、A2 向量快照、B1 语义 Embedding、B2 实体守卫、C3 独立生产 Key 已实施**（DEC-061）；A3 金标 v3 已实施（DEC-069）；生产版本漂移已由 DEC-070 消除（生产=本地 0.11.1）。
- `AI_CAPABILITY_ROADMAP.md`（DEC-060）：**E2 Playwright 自动化 E2E 已实施（DEC-067，20/20）、E7 生成忠实度评测已实施（DEC-069，双轨 36 条）**；E1 知识扩充与数据溯源（NMPA 定向采集）/ E3 学术实验矩阵（检索消融部分已由 DEC-069 覆盖）/ E4 药物相互作用检查 / E5 多 Agent 对比 / E6 长辈模式+语音仍未实施，启动前按 SKILL §1b 确认。
- `AI_FOUR_STAGE_OPTIMIZATION_PLAN.md`（DEC-068）：阶段一/二/四统计已实施（DEC-069）、阶段四部署收口已完成（DEC-070）；阶段三 Python sidecar 可选未实施。
- 当前已知限制（诚实清单）：V2-23 桃子专题缺失、口语变体排序不稳、BUG-061 剂型/盐型子串陷阱（v3 九条失败冻结）、自签名 IP 证书无域名（301 强跳但不做 HSTS，待域名+可信 CA）、备份同盘无异地（已 AES-256 加密）、限流进程内单实例口径（多实例需外置）、10 条 PENDING 规则待审核、远程嵌入 P95 高于哈希、忠实度 F-03 阴性用例待复跑（DEC-076）、DEC-076 整改待生产部署验收。

## 11. 值得学习的十大设计决策

1. **规则引擎唯一权威**：LLM 解释不判定，风险一致性校验兜底——医疗场景「确定性优先」的范本。
2. **APPROVED-only 正式证据**：知识先审核后可用，审核留痕可追溯。
3. **未命中 ≠ 安全**：诚实拒答话术 + 证据不足分级，绝不绝对安全结论。
4. **筛查快照落库**：screening_detail 保存当时证据，结果可复现可审计。
5. **两段式确认写入**：AI 只产草稿，写入权在用户。
6. **审计数据最小化 + 定期清理**：90 天保留、cron 清理、日志不落敏感信息。
7. **白名单 + 确定性调度**：工具可枚举、调用可预算（≤5 次/8s），不用自由 ReAct 赌运气。
8. **显式降级链**：语义→哈希→BM25；LLM→模板；Bing→博查。每一级降级都明确可观测，reindex 禁止静默降级。
9. **证据溯源到字段**：来源表 + 引用面板 + 外部证据 UNVERIFIED 标记。
10. **开发/生产严格分离**：Key 只进 env、服务器 .env 600、独立生产 Key、上传清旧产物、发布自动预备份。

## 12. TOP 10 踩坑复盘（按复盘价值排序）

| # | 问题 | 根因一句话 | 教训 |
| --- | --- | --- | --- |
| 1 | BUG-048 镜像 tag 0.10.5 实跑 0.8.0 | target 残留双 jar + Dockerfile 通配 COPY 按字母序后者覆盖 | 构建产物精确 COPY；上传前清旧产物；上线断言要验真实版本 |
| 2 | BUG-049 公网白屏（index 200 但 JS/CSS 403） | scp 保留本地 700 权限，容器 nginx uid 101 读不到 | 跨机器传文件必查权限；验证要实拉静态资源不能只看 index |
| 3 | BUG-053 登录 401 静默无提示 | 前端把所有 401 当会话过期，登录页既不跳也不提示 | 状态码语义按场景分流；「没反应」优先查被吞掉的错误 |
| 4 | BUG-054 「芒果」被答未查询到 | 3s 工具超时在小机器误杀慢检索，失败又被说成未命中 | 超时要按生产机器实测；失败文案与未命中严格区分 |
| 5 | BUG-060 Embedding 静默降级 | 远程失败悄悄回退哈希，整库向量失效无告警 | 写路径 strict 失败+重试；降级必须显式可观测 |
| 6 | BUG-058 删除过敏记录 500 | screening_detail 外键引用未处理 | 删除前查引用；快照表引用置空再删 |
| 7 | BUG-059 一键复制点击无反应 | 生产纯 HTTP 非安全上下文 clipboard API 整体不可用 | Web API 可用性依赖上下文；复制必带 execCommand 降级 |
| 8 | BUG-027 SSE 正常结束误报中断 | done 之后 reader 关闭仍走错误分支 | 流式协议要有 settled 终态标记 |
| 9 | BUG-047 登录「无法连接服务器」反复发作 | 前端秒起、后端冷启动数十秒的时序竞态 | 就绪探测+重试；自检脚本三段验证 |
| 10 | DEC-032/049、ISSUE-007 环境与感知类 | 端口占用 / 局域网与公网地址混淆 / 移动端截图误判 | 先确认「连的是哪个环境、跑的是哪个进程」再查代码 |

每条的完整取证与回归见 `DEVELOPMENT_LOG.md` 对应条目与 `docs/testing/` 回归记录。

## 13. 动手练习（10 题，由浅入深）

1. 跑通 `check_dev_ready.ps1`，逐个解释环境变量缺失时的降级行为。
2. 仿照 V009 写一个幂等加列迁移，本地连续执行两遍验证。
3. 从 `ScreeningController` 追一次筛查全链路，画序列图并标出每步读写的表。
4. 用 curl 验证越权：A token 读 B 的会话/档案，记录返回码与错误码。
5. 给任一列表页加 300ms 防抖搜索，复用 `utils/debounce.js` 并补 vitest 单测。
6. 写一篇过敏科普文档走 RAG 入库审核，reindex 后观察 BM25/向量得分与排名。
7. 跑 `evaluate_rag.ps1` 对比 v1/v2 金标，解释 Recall@5 与 MRR 的差异来源。
8. 注入错误 `LLM_API_KEY`，观察降级链、answerSource 与审计记录。
9. 新增一个只读 Agent 工具：实现 `AgentTool`、进白名单、写单测与接口断言。
10. 本地用 compose 构建三容器，跑 `smoke-test.ps1`，解释 mysql 为什么不暴露端口。

## 14. 术语表

| 术语 | 含义 |
| --- | --- |
| RAG | 检索增强生成：先检索证据再让模型基于证据回答 |
| BM25 | 经典词频检索算法（k1/b 控制词频饱和与长度归一） |
| RRF | 倒数排名融合：多路检索按排名倒数加权合并（本项目 k=60） |
| Embedding | 文本向量化；本项目生产用 bge-m3（1024 维），降级用本地哈希 n-gram |
| 余弦阈值 | 向量相似度门槛，生产 0.46，低于即过滤 |
| CRAG | Corrective RAG：检索质量不足时改写查询并外部搜索补充证据 |
| SSE | Server-Sent Events 流式推送；本项目 SseEmitter 180s + fetch 流式客户端 |
| JWT / BCrypt | 无状态令牌认证（2h）/ 密码加盐哈希 |
| 幂等迁移 | 可重复执行不出错的数据库变更脚本 |
| 金标测试集 | 人工标注标准答案的冻结评测集（v1 20 条 / v2 60 条） |
| Recall@K / MRR | 前 K 条命中率 / 首个正确答案排名倒数的均值 |
| P95 | 95 分位耗时 |
| APPROVED / PENDING | 知识规则审核状态；仅 APPROVED 进正式证据与筛查 |
| 证据不足 | 检索未达可信门槛的显式状态，触发拒答或 CRAG，绝不等于安全 |
| 降级 | 依赖失效时切换到能力更弱但可用的路径，且必须显式 |
| 快照 | 把当时数据固化落库（筛查明细/向量快照），保证可复现 |
| 两段式确认 | 草稿 → 用户确认 → 真实写入 |
| 白名单工具 | Agent 只能调用注册过的有限工具集 |
| actuator | Spring Boot 健康检查端点（容器 healthcheck 用） |
| HikariCP | Spring Boot 默认数据库连接池（压测中连接数恒 11） |

## 15. 延伸阅读

- 深入设计：`AI_RAG_DESIGN.md`、`AI_AGENT_ARCHITECTURE.md`、`AI_LLM_SERVICE.md`、`AI_PROMPT_DESIGN.md`。
- 技术面试/求职：`docs/career/AI_PROJECT_INTERVIEW.md`（24 问）、`docs/career/SE_FULLSTACK_DEFENSE_100.md`（100 问）。
- 运维：`docs/deployment/` 四份。
- 全部文档地图与阅读顺序：`docs/DOCUMENT_INDEX.md`。
- 每次开发前必读：`.trae/skills/project-handover/SKILL.md`（§〇 固定事实、§1b 构思、§1c 落档、§〇.7 提交授权）。
