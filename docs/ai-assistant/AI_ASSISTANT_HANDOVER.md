# AI 助手子项目交接文档（Agent 快速接力手册）

> 版本：V1.4（2026-12-18 增量更新：DEC-076 外部评审 P0/P1 整改——V011 同意/不透明邀请（40 表）、确认语义加固、零命中映射、服务端同意/导出/注销、限流、外发最小化、旧 assistant 栈下线；**本地已验证未部署，生产仍 DEC-070 版本**；阶段进度以 `CURRENT_CONTEXT.md` 为准）
> 定位：供接手的 AI Agent/开发人员快速接管「药安鉴 · AI 助手」子项目的唯一入口
> 阅读顺序：第 1 节现状 → 第 5 节代码结构 → 第 7 节红线 → 第 9 节阶段五实施要点（已完成） → 第 12 节运行命令 → 第 13 节检查清单（阶段六入口）
> 权威文档：`docs/project-management/CURRENT_CONTEXT.md`、`PROJECT_PROGRESS.md`、`DEVELOPMENT_LOG.md`（DEC-026~029）、本文档

---

## 1. 项目整体现状（一页摘要）

| 项 | 内容 |
| --- | --- |
| 产品 | 药安鉴（Drug Allergy Check）：药物过敏风险智能筛查与安全用药平台（Web 双端） |
| 技术栈 | Vue 3 + Vite + Element Plus（前端）；Java 17 + Spring Boot 3.2.5 + MyBatis-Plus 3.5.7 + MySQL 8.0.34 + JWT（后端） |
| 前端 | 用户端 **10 视图** + 管理端 **7 页面**（DEC-065 rg 复核），BLISTER v5 设计系统，全部搜索 300ms 防抖（DEC-061）；`frontend/` |
| 后端 | `backend/`，最新 **0.11.1**（本地含 DEC-076 整改：JWT typ=access、确认语义整句+紧邻+TTL+CAS、零命中映射、外发最小化、服务端同意/限流、旧 assistant 包删除；**已本地提交 b9bfeac（仅本地提交），部署已授权因网络暂缓**；生产为 DEC-070 部署的 0.11.1，2026-12-10 验收 21/21+10/10；IDE 8080 需 Rebuild 重启并注入 AI_EMBEDDING_* env） |
| 数据库 | MySQL 8.0.34，库 `allergy_llm`，**40 表**（V011 新增 user_consent/family_invitation，DEC-076；V010 ai_llm_usage，DEC-069/070；存量库升级须手动执行 V011） |
| 课程十阶段 | AI 助手阶段一~八全部完成（2026-12-03 部署验收）；其后 DEC-035~070 持续修复与增强（2026-12-10 生产 0.11.1）；阶段十仅剩答辩材料（课程报告/PPT/演示脚本，BUG-010） |
| 核心业务闭环 | 登录 → 过敏档案 → 查药 → 候选 → 筛查（规则引擎）→ 结果（AI 建议）→ 用药/反应记录 → 家属绑定 → 管理端；全部经真实接口验证 |
| 数据规模 | 139 药品、290 成分、122 过敏原、220 药-成分关联、规则 APPROVED 78 / PENDING 10；120 篇 RAG 文档 / 1245 分段 / 160 来源（2026-12-06 实测） |
| 测试基线 | 后端单测全量通过（DEC-069 基线 337/337；DEC-076 总数见 `docs/testing/regression-2026-12-18-dec076.md`）；前端 vitest **98/98**（16 文件，DEC-076）、`npm run build` 通过；E2E 20 含同意断言（2026-12-18 本地隔离栈复跑 20/20 通过，见回归报告）；一键质量回归 run2 **6/6**（DEC-069）；生产断言 **21/21+10/10**（DEC-070 版本）；真实接口脚本见第 11 节 |

## 2. AI 助手子项目进度总览

按用户重排后的阶段划分：

| 阶段 | 内容 | 状态 | 关键交付 |
| --- | --- | --- | --- |
| 阶段一 | 项目分析与总体架构设计 | 已完成（未编码） | `AI_ASSISTANT_ARCHITECTURE.md` 等 5 份 + `ai-assistant-architecture.svg` |
| 阶段二 | 药物知识库与知识图谱 | 已完成，待人工验收 | `V002__knowledge_graph.sql`（29 表）、`/api/knowledge/**` 10 接口、CSV/XLSX 导入、16/16 集成验证 |
| 阶段三 | 药物知识混合 RAG 检索 | 已完成，待人工审核 | `V003__rag_documents.sql`（32 表）、BM25+向量+RRF+图谱增强、20/20 评测（Recall@5=1.0、P95=128ms） |
| 阶段四 | 大模型服务与 AI 基础问答 | 已完成，待人工审核 | `V004__ai_conversation.sql`（34 表）、DeepSeek 接入、六类 Prompt、会话、SSE 流式、34/34 集成验证 |
| **阶段五** | **药物过敏 AI Agent（单 Agent + 受控工具调用）** | **已完成（2026-12-03），待人工验收** | 交付：`AI_AGENT_ARCHITECTURE.md`、`AI_AGENT_TOOLS.md`、`AI_AGENT_SECURITY.md`、`V005__agent_tool_audit.sql`、`backend/.../agent/**`、`scripts/verify_agent.ps1`；验证：`mvn test` 173/173、真实接口 48/48 |
| 阶段六 | 前端助手体验（流式/引用/会话） | **已完成（2026-12-03），待人工验收** | `AssistantView.vue` 重写 + `components/assistant/RiskResultCard|EvidencePanel|ConfirmCard.vue` + `api/ai.js`（SSE）+ `utils/markdown.js`；后端 V006 risk_details/evidence 快照列（0.7.0）；vitest 25/25 + 浏览器三组验收 |
| 阶段七 | 评测、安全与性能（金标/红队/压测） | **已完成并验收**（2026-12-03，169/169、P0=0，DEC-033；DEC-069 质量回归 run2 6/6） | `AI_TEST_PLAN/REPORT.md`、安全/医疗评审、金标 **150 条**（v3 70 含对抗 30）+NDCG+九组消融+忠实度 36 条双轨（DEC-069） |
| 阶段八 | 部署与运维（Docker/Nginx/HTTPS/备份） | **已完成并验收**（2026-12-03 初版 0.8.0 上线 16/16，DEC-034；2026-12-10 升级 **0.11.1**，21/21+10/10，DEC-070） | Docker Compose 三容器 + 宿主 nginx、`DEPLOYMENT_GUIDE/ACCEPTANCE.md`、备份/恢复/回滚演练 |

**交接门禁**：阶段一~八已全部完成并验收（阶段七 169/169、阶段七自测范围 P0=0；阶段八初版 16/16，最新 DEC-070 升级 0.11.1 实测 21/21+10/10）。**DEC-076 外部评审整改（2026-12-18）本地完成未部署**：下一任务为 DEC-076 生产部署与验收（ACCEPTANCE §13，生产库须手动执行 V011、.env 补 BACKUP_PASSPHRASE）、课程阶段十答辩材料（课程报告/答辩 PPT/演示脚本/演示视频，BUG-010）与 BUG_TRACKER 残余项（BUG-061 剂型陷阱、BUG-022 PENDING 规则审核、BUG-026 域名/异地备份等），启动前需用户确认；忠实度 F-03 已裁决为引擎映射缺陷（DEC-076 已修），改阴性用例**已复跑**（第三跑 36/36、hardFail=0）。

## 3. AI 相关文档索引（docs/ai-assistant/）

| 文档 | 内容 |
| --- | --- |
| `AI_ASSISTANT_ARCHITECTURE.md` | 目标架构（知识图谱 + 混合 RAG + LLM + 单 Agent + 独立规则引擎）、数据流、模块职责 |
| `AI_TECH_STACK_EVALUATION.md` | Spring AI/BM25/向量/图谱/Agent/SSE/Docker 选型结论（第一版不引入 Neo4j/向量库/Redis/Spring AI） |
| `AI_MODULE_DEPENDENCIES.md` | 模块依赖关系 |
| `AI_DEVELOPMENT_PLAN.md` | 阶段总览（注意：用户已重排阶段，以第 2 节表格为准）+ 阶段五 Agent 原计划（第 6 节） |
| `AI_DEPLOYMENT_DESIGN.md` | 部署设计（阶段八使用） |
| `AI_KNOWLEDGE_GRAPH_DESIGN.md` / `AI_KNOWLEDGE_IMPORT_GUIDE.md` / `AI_KNOWLEDGE_DATA_DICTIONARY.md` | 阶段二知识图谱 |
| `AI_RAG_DESIGN.md` / `AI_RAG_API.md` / `AI_RAG_EVALUATION.md` | 阶段三混合 RAG |
| `AI_LLM_SERVICE.md` / `AI_PROMPT_DESIGN.md` / `AI_CONVERSATION_DESIGN.md` | 阶段四 LLM/会话/SSE |
| 本文档 | 阶段五接手手册 |

## 4. 数据库（40 表）

- **20 业务原有**：sys_user、user_profile、profile_allergy、profile_access、allergen、allergen_alias、ingredient、ingredient_alias、drug、drug_alias、drug_ingredient、ingredient_allergen、knowledge_source、drug_source、screening_record、screening_detail、ai_advice_record、medication_record、adverse_reaction、knowledge_audit_log。
- **阶段二新增（8+1）**：drug_category、ingredient_category、knowledge_reaction、allergen_reaction、drug_instruction、ingredient_source、knowledge_import_batch、knowledge_import_error + `knowledge_schema_version`。
- **阶段三新增（2+1）**：ai_rag_document（文档/来源/版本/审核/原文）、ai_rag_chunk（分段/向量/模型版本）+ `rag_schema_version`。
- **阶段四新增（2）**：ai_conversation（会话归属/软删除）、ai_conversation_message（问答/引用/风险快照）。
- **阶段五已落地**：工具调用审计表 `ai_tool_call_log`（会话 ID、用户 ID、工具名、脱敏参数、调用时间、状态 SUCCESS/FAILED/DENIED、错误、耗时）与待确认写入草稿表 `agent_pending_write`（V005 迁移，2026-12-03 已执行，36 表）；`ai_conversation_message` 增 `tool_calls_json` 快照列。
- **后续迁移（V007~V011）**：V007 drug 说明书 8 字段（BUG-023）；V008 外部搜索限额 `ai_web_search_usage`（CRAG，DEC-036）；V009 家属备注 `profile_access.member_remark`（DEC-058）；V010 LLM 用量 `ai_llm_usage`（token/首字延迟/耗时，**不记录问答正文**，随审计 03:30/90 天清理；DEC-069 建、DEC-070 生产执行）；**V011 同意与不透明邀请 `user_consent`（版本 v2.0/purpose SENSITIVE_HEALTH/撤回留痕）+ `family_invitation`（邀请 token 的 SHA-256 哈希/一次性 accepted_at/revoked_at/expires_at 7–28 天），DEC-076，全库 40 表，存量库须手动执行**。ER 图已重生成：**9 个物理页 / 40 实体 / 410 属性**（DEC-076，第 8 页=同意与邀请）。

关键表语义红线：`ingredient_allergen.review_status=APPROVED` 才是正式规则；`ai_rag_document.review_status=APPROVED` 才是可检索文档；`drug_source.verified_status=VERIFIED` 才是已核验来源。

## 5. AI 相关代码结构（backend/src/main/java/com/hnucm/allergy/）

```
assistant/       ~~旧版 AI 助手~~（**DEC-076 已删除**：/api/assistant/status|chat 下线，前端死定义同步删除，UI 统一 /api/ai/*）
ai/              结果页四段 AI 建议（AiAdviceService + OpenAiCompatibleProvider + 模板降级）
consent/         服务端同意（DEC-076）：ConsentController(/api/users/me/consent GET/POST/withdraw)
                 ConsentService（v2.0/撤回留痕/健康写操作数据主体校验 40302）UserConsent
security/        JwtUtil（typ=access 强校验）+ RateLimitFilter/RateLimitService（DEC-076 限流/登录锁定 42901）
kg/              阶段二知识图谱：KnowledgeQueryService（含 listDrugRelations /
                 listIngredientRelations / listAllergenRelations 三个供 RAG 复用的方法）、
                 KnowledgeGraphController、importer/（CSV/XLSX 导入）
rag/             阶段三混合 RAG：
  document/      解析(TXT/MD/CSV/DOCX/PDF)、清洗、分段、元数据、种子、文档服务
  query/         KnowledgeDictionary(名称/别名词典) EntityRecognizer QueryUnderstandingService
                 RagGraphEnhancer(图谱增强) ConflictDetector(矛盾证据)
  retrieval/     ChineseTokenizer(二元组) Bm25Index Bm25Retriever VectorRetriever RrfFusionService
  embedding/     EmbeddingProvider 抽象 + LocalHashEmbeddingProvider(离线兜底) +
                 OpenAiCompatibleEmbeddingProvider + EmbeddingService
  RagSearchService(统一入口) RagSearchController(/api/rag/search) RagAdminController RagStatusService
llm/             阶段四大模型：LlmProvider(换模型接口) DeepSeekLlmProvider(JDK HttpClient + SSE)
                 LlmService(重试) LlmException StreamHandle(可取消流) LlmProperties PromptRegistry
chat/            阶段四问答编排：ChatService(意图→RAG→Prompt→模型→组装) ChatController
conversation/    会话：AiConversation AiConversationMessage ConversationService ConversationController
screening/       ★规则引擎（阶段五工具四必须复用）：ScreeningService.evaluate(userId, profileId,
                 drugId, drugName) 只读评估，返回 matchStatus/riskLevel/matchedCount/resultSummary
profile/         ★档案（阶段五工具二复用）：ProfileService（get 按 userId+profileId 校验归属）
knowledge/       药品知识库：Drug DrugService DrugController Ingredient 等（阶段五工具一/三复用）
medication/      用药/反应记录（阶段五工具六/七的最终写入接口，需用户确认后调用）
mapper/          全部 MyBatis-Plus Mapper（含 Ai*、Rag*）
```

阶段五 Agent 代码已落地在 `com.hnucm.allergy.agent`：`ToolRegistry`（白名单）、`AgentTool` 接口（name/description/permission/execute）、`tool/` 下 7 个工具实现、`AgentOrchestrator`（确定性调度）、`ToolAuditService`（审计）、`PendingWriteService`（待确认写入）、`AgentController`（`/api/ai/agent/**`）+ `AgentAdminController`（`/api/admin/agent/audit`）。

## 6. AI 相关接口清单（现网可调用）

| 分组 | 接口 |
| --- | --- |
| 知识图谱（阶段二） | `/api/knowledge/drugs`、`/drugs/{id}`、`/drugs/{id}/ingredients`、`/ingredients/{id}`、`/ingredients/{id}/allergens`、`/allergens/{id}`、`/allergens/{id}/evidence`、`/drugs/{drugId}/allergens/{allergenId}/path`、`/relations/{id}`、`/categories` |
| RAG（阶段三） | `POST /api/rag/search`、`GET /api/rag/status`；管理端 `GET /api/admin/rag/sources`、`POST/GET /api/admin/rag/documents`、`GET/DELETE /api/admin/rag/documents/{id}`、`PUT /api/admin/rag/documents/{id}/review`、`POST /api/admin/rag/seed`、`POST /api/admin/rag/reindex` |
| 基础问答（阶段四） | `GET /api/ai/status`、`POST /api/ai/chat`（非流式）、`POST /api/ai/chat/stream`（SSE：meta→delta*→done/error）、`POST/GET /api/ai/conversations`、`GET /api/ai/conversations/{id}/messages`、`DELETE /api/ai/conversations/{id}` |
| Agent（阶段五） | `POST /api/ai/agent/chat`（非流式）、`POST /api/ai/agent/chat/stream`（SSE）、`GET /api/ai/agent/tools`（白名单）、`GET /api/ai/agent/audit?conversationId=`（本人会话审计）、`GET /api/admin/agent/audit`（ADMIN 全量审计） |
| 业务（Agent 工具要复用） | `/api/drugs`、`/api/drugs/{id}`、`/api/profiles`、`/api/profiles/{id}/allergies`、`/api/screenings`（发起要求 EDIT，DEC-076）、`/api/profiles/{profileId}/medications`、`/api/profiles/{profileId}/reactions` |
| 同意与数据主体权利（DEC-076） | `GET/POST /api/users/me/consent`、`POST /api/users/me/consent/withdraw`、`GET /api/users/me/export`（导出本人数据）、`DELETE /api/users/me`（注销即删+匿名化停用）；~~`/api/assistant/status|chat`~~ 已删除（404） |
| 家属邀请（DEC-076 改造） | `/api/family/invite`（不透明一次性 token）、`/api/family/accept`（拒绝重放/撤销/过期）、members 撤销同步作废未使用邀请 |

## 7. 关键设计决策与红线（接手 Agent 必须遵守）

1. **规则引擎独立**：风险结果只能由 `ScreeningService.evaluate`（只读）产生，LLM 只解释不判定；模型输出永远不能填入风险等级。
2. **证据不编造**：模型只能解释已检索到的 APPROVED 证据；`insufficientEvidence=true` 不得被解释为"安全"；PENDING/REJECTED 与 `formal=false` 不得作为正式结论。
3. **身份由后端上下文提供**：档案类工具的用户 ID 只能来自 JWT（`SecurityUtils.currentUser()`），Agent 不得自行指定他人 ID；越权统一 404 不泄露存在性。
4. **写操作必须用户确认（DEC-076 语义）**：用药/反应记录整理先产出"待确认草稿"（字段回显核对），用户下一条消息**整句命中肯定词白名单 + 紧邻成功草稿消息 + 未超 TTL 30 分钟**才真实写入（executePending 先 CAS 认领防并发双写）；取消词显式取消；疑问/否定/跨话题肯定词不触发；禁止 Agent 直接执行 SQL/直连数据库/任意网络访问。
5. **密钥安全**：LLM Key 只经环境变量 `LLM_API_KEY` 注入（本地已有用户提供的 DeepSeek Key，未写入任何文件）；日志不打印 Key；`/api/ai/status` 不返回 Key。
6. **Embedding 现状**：生产与隔离栈已配 SiliconFlow `BAAI/bge-m3`（1024 维 REMOTE，DEC-061，阈值 0.46 + DrugEntityGuard 库外药名守卫）；未注入 `AI_EMBEDDING_API_KEY` 时降级 `local-hash-ngram-v1` 512 维（词面哈希，非语义）；切换模型/阈值/扩库后必须重跑评测。
7. **紧急优先**：问题含呼吸困难/喉头水肿/晕厥/过敏性休克等急症词时，必须先输出「立即停药并拨打 120/急诊」，不得继续普通问答。
8. **Prompt 体系**：六类场景模板在 `backend/src/main/resources/prompts.yml`（`spring.config.import` 引入），新增场景加模板+常量+选择分支+单测。
9. **SSE 约定**：流式只发文本增量，结构化字段（引用/风险）只在 `done` 事件一次性给；响应头必须 `Connection: close`（否则终止分块缺失，curl 会报 18）。
10. **兼容约束**：不破坏既有 `/api/**` 契约与 20 业务表；新表用新迁移（V005+）；`mvn test` 全量通过后才算完成。（DEC-076 例外经外部评审授权：旧 /api/assistant 栈下线、邀请 JWT 形态废弃。）
11. **外发最小化与同意（DEC-076）**：ProfileAllergyTool/RiskScreeningTool 不向模型发送 reactionDesc/note 原文（仅过敏原标准名/severityCode/recordStatus 等结构化字段）；健康写操作强校验数据主体有效服务端同意（40302，删除不受限）；零命中一律 NO_KNOWN_MATCH 口径，用户可见文本用中文标签不暴露内部码。

## 8. 阶段五工具与现有能力映射（已全部落地，2026-12-03）

| 阶段五工具 | 落地实现（`agent/tool/`） | 直接复用 | 说明 |
| --- | --- | --- | --- |
| 工具一 药品查询 | `DrugLookupTool` | `kg/KnowledgeQueryService.getDrug` + `listDrugIngredients` | 已含通用名/商品名/成分/说明书段落/来源 |
| 工具二 个人过敏档案查询 | `ProfileAllergyTool` | `profile/ProfileService.get/listAllergies` | 身份只取 `ToolContext.user`（JWT），不接受参数指定他人 ID |
| 工具三 药物成分查询 | `IngredientLookupTool` | `kg/KnowledgeQueryService.listIngredientRelations` | 仅 APPROVED 关系 + 审核状态与来源 |
| 工具四 过敏风险筛查 | `RiskScreeningTool` | `screening/ScreeningService.evaluate`（只读） | 四态映射：明确匹配/需核实（全交叉）/未发现已知匹配≠安全/信息不足 |
| 工具五 知识库检索 | `KnowledgeSearchTool` | `rag/RagSearchService.search` | 文档/关系/置信度/insufficientEvidence |
| 工具六 用药记录整理 | `MedicationDraftTool` | 草稿 `agent_pending_write`；确认后 `MedicationService.createMedication` | 两段式：草稿→用户确认→写入 |
| 工具七 过敏反应记录 | `ReactionDraftTool` | 草稿同上；确认后 `MedicationService.createReaction` | 两段式 |
| 工具选择 | **确定性路由（无 function calling）** | `EntityRecognizer` + 意图正则（`AgentOrchestrator`） | 模型不选工具不填风险 |
| 会话/上下文 | `conversation/ConversationService` | 工具结果渲染为模型上下文 | 消息含 `tool_calls_json` 快照 |
| 审计 | `agent/ToolAuditService` | V005 `ai_tool_call_log` | 会话/用户/工具名/脱敏参数/耗时/状态/错误 |

## 9. 阶段五（AI Agent）实施要点（用户规范摘要 · 已全部实现）

1. **单 Agent**：意图理解 → 补充信息判断 → 工具选择 → 参数校验 → 后端权限校验 → 调用 → 结果一致性校验 → LLM 解释 → 输出；不引入多 Agent。
2. **七个工具**：见第 8 节映射；工具四必须走规则引擎（明确筛查请求不得仅凭模型回答）；工具六/七必须用户确认后写入。
3. **调度**：明确风险筛查请求必须调工具四；缺药品/过敏史信息主动追问（多轮）。
4. **安全**：白名单注册；参数严格校验（类型/长度/枚举/越权）；每个工具独立权限；禁止 SQL/直连 DB/任意网络；超时（默认 8s/工具，v0.10.6 起；KNOWLEDGE_SEARCH 超时重试一次）+单次会话最大调用次数（5 次）+异常处理；输入与检索内容做注入防护；全部调用落审计日志。
5. **风险四态**：已发现明确匹配 / 存在需进一步核实的关联 / 当前资料未发现已知匹配（≠安全，必须加提示）/ 信息不足无法判断。
6. **测试（12 类）**：单工具、多工具顺序、多轮追问、参数错误、工具失败、无权限读档案、要求改他人档案、模型伪造工具返回、提示词注入、风险引擎与模型解释不一致（以引擎为准）、未确认就写记录（必须被拒绝）、紧急过敏场景。
7. **交付**：`AI_AGENT_ARCHITECTURE.md`、`AI_AGENT_TOOLS.md`、`AI_AGENT_SECURITY.md`、Agent 调度、工具注册、7 个工具、权限校验、审计模块、测试报告；更新项目管理文档；**完成后停止等待人工验收**。

> **实现状态（2026-12-03）**：以上要点已全部落地并验证——`mvn test` 173/173、`scripts/verify_agent.ps1` 48/48；接口 `/api/ai/agent/chat`、`/chat/stream`、`/tools`、`/audit`、`/api/admin/agent/audit`；后端 0.6.0；数据库 36 表（**历史时点口径；现行 38 表、后端 0.11.1**）。

## 10. 环境与运行命令（本机）

| 项 | 值 |
| --- | --- |
| JDK | `C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe`（系统默认 java 异常，必须用此路径） |
| Maven | `C:\Users\tom\.m2\wrapper\dists\apache-maven-3.9.16\56ba1f9f\bin\mvn.cmd` |
| MySQL | 本机 3306，`root`，库 `allergy_llm`；本地口令经 `DB_PASSWORD` 注入 |
| 前端 | `frontend/`，Vite 开发服务，IDE 配套实例 `http://localhost:5173/`；隔离测试栈实例 5174（teststack，DEC-067） |
| 后端 | `http://127.0.0.1:8080`（IDE 运行配置）；最新构建 **0.11.1**（本地=生产，DEC-069/070）；IDE 需 Rebuild 重启加载 0.11.1 并注入 AI_EMBEDDING_* env，否则向量走本地哈希降级；隔离测试栈 8082（jar 0.11.1） |
| 验证账号 | `admin/123456`、`user/123456`（档案 profileId=7 属 user） |

启动后端（Key 不写入文件、不入库）：

```powershell
$env:DB_PASSWORD="<本地密码>"
$env:JWT_SECRET="yaoanjian-local-dev-secret-key-2026-1234567890"
$env:LLM_API_KEY="<DeepSeek Key（用户已提供，勿写入文件）>"
# 可选：$env:AI_EMBEDDING_API_KEY="<Embedding Key>"（未配置则本地哈希兜底）
C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe -jar backend\target\allergy-platform-0.11.1.jar
```

启动前端：

```powershell
cd frontend
npm run dev -- --host 127.0.0.1 --port 5173
```

执行迁移：`mysql -uroot -p allergy_llm < deploy/migrations/V00X_*.sql`（全部幂等，可重复执行）。

## 11. 测试与验证基线

| 验证 | 命令 | 当前结果 |
| --- | --- | --- |
| 后端全量单测 | `mvn -q test`（JAVA_HOME 指到上述 JDK） | 全量通过（DEC-069 基线 **337/337**；DEC-076 总数见 `docs/testing/regression-2026-12-18-dec076.md`） |
| 前端构建 | `npm run build` | 通过 |
| 知识图谱集成 | `scripts/verify_knowledge_graph.ps1`（需 DB_PASSWORD） | 16/16 |
| RAG 评测 v1 | `scripts/evaluate_rag.ps1`（可 `-VectorMinScore` 扫描） | **20/20**（语义 bge-m3 口径 MRR 0.9688、P95=1805ms，DEC-061；早期本地哈希口径 P95=286ms） |
| RAG 评测 v2 | 同上 `-TestSet docs/ai-assistant/test-data/rag_testset_v2.json` | **59/60**（语义 bge-m3+阈值 0.46+B2 守卫，DEC-061；唯一失败 V2-23 桃子 OAS 专题缺失=BUG-046 知识缺口留 E1，金标冻结不改） |
| RAG 评测 v3 | 同上 `-TestSet docs/ai-assistant/test-data/rag_testset_v3.json` | **61/70**（70 条含对抗 30；Recall@5=0.9839、MRR=0.9328、NDCG@5=0.9392，三通道最优；九条失败冻结为已知限制 BUG-045/046/061，DEC-069） |
| 忠实度双轨 | `scripts/evaluate_faithfulness.ps1`（36 条 6 类，确定性断言为准 + DeepSeek judge 仅参考） | run2 **36/36 hardFail=0**（softWarn 2；10 条人工抽检清单 27.8% 待用户执行，DEC-069） |
| 一键质量回归 | `scripts/run_quality_regression.ps1`（强制 :8082 隔离栈 + 8 个 -Skip） | run2 **6/6 PASS**（multiturn 20/20、faults 18/18、忠实度 36/36、stats smoke，DEC-069） |
| 生产升级断言 | `node scripts/verify_prod_0105.mjs` + `node scripts/verify_prod_0111.mjs`（凭证 backend/.run/，git 忽略） | **21/21 + 10/10**（DEC-070，0.11.1，V010 采集链路生产生效） |
| 并发压测 | `scripts/loadtest/run_loadtest.ps1`（k6，开发机 8081） | 见 `docs/testing/regression-2026-12-06-rag-optimization.md` §7（实测数据） |
| 基础问答集成 | `scripts/verify_ai_chat.ps1`（后端需配 LLM_API_KEY；未配则走降级分支） | 34/34 |
| 阶段五 Agent 集成 | `scripts/verify_agent.ps1`（白名单/筛查/草稿确认写入/越权/紧急/审计/SSE） | **48/48** |
| 阶段六前端测试 | `npx vitest run`（frontend/） | **98/98**（16 文件，2026-12-18 DEC-076 基线）；`npm run build` 通过；E2E 20 含同意断言（2026-12-18 本地隔离栈复跑 20/20 通过，见回归报告） |

测试数据清理约定：`TEST-*` 前缀数据用完即清；`ai_conversation*` 测试行清理后再交付。

## 12. 已知限制与风险（阶段七需注意）

1. 语义 Embedding 已接入（SiliconFlow BAAI/bge-m3 1024 维，DEC-061，阈值 0.46+DrugEntityGuard）；IDE 8080 未注入 AI_EMBEDDING_* env 时仍降级本地哈希，对比检索质量前须先注入。
2. 历史上下文按字符截断（8 轮 × 400 字），非 token 计量。
3. SSE 流式行级空闲超时依赖总超时兜底；前端流式已接入（阶段六），断线采用手动重试而非自动重连。
4. 生成侧忠实度双轨评测已补（DEC-069，36 条 hardFail=0）；10 条人工抽检清单（27.8%）待用户执行；引用编号强校验仍未做。
5. 阶段七/八已验收（169/169、P0=0，DEC-033；部署初版 16/16，DEC-034，最新 DEC-070 升级 21/21+10/10）；阶段一~六的人工审核结论未单独出具，以阶段七全链路验收为准。
6. ~~知识库 70 条规则中仅 3 条 APPROVED~~（2026-12-05 DEC-044 起 APPROVED **78** / PENDING 10；PENDING 不进风险判定）。
7. 语义 Embedding 已启用（DEC-061，生产+隔离栈）；0.46 为 120 文档库经验值，扩库需重扫阈值；远程嵌入 P95、查询降级与口语排序限制见 `AI_RAG_DESIGN.md` §15。
8. BUG-045 **部分解决**（B2 守卫拦截多数库外药名，Guard 词缀缺口 V3-44..48 仍误召回）；BUG-046 V2-23 桃子 OAS 专题缺失留 E1；新增 BUG-061 剂型子串陷阱（DEC-069）待处理；Agent 层药品事实证据唯一 + 规则引擎权威不受影响。
9. 扫描 PDF OCR 分支已实现（默认关闭，`RAG_OCR_ENABLED`），真实 PaddleOCR 引擎待 Python 3.10–3.12 环境验证；OCR 产物人工审核不放松。
10. **DEC-076 待办（2026-12-18）**：整改未部署（生产验收 ACCEPTANCE §13 待执行，生产库须手动 V011、.env 补 BACKUP_PASSPHRASE）；忠实度 F-03 阴性用例已复跑（第三跑 36/36、hardFail=0，见回归报告）；限流进程内单实例口径（多实例需外置）；不做 HSTS（自签名约束）；异地备份仍欠；Git 提交待用户授权。

## 13. 接手检查清单（阶段七开工前）

- [x] 阅读本文档 + `CURRENT_CONTEXT.md` + `AI_DEVELOPMENT_PLAN.md` 第 8 节（阶段六已完成）
- [x] 确认后端 8080（0.7.0）/ 前端 5199 在线，`GET /api/ai/status` 返回 modelConfigured=true
- [x] 确认 36 表 + `ai_conversation_message` 四类 JSON 快照列（risk_result/risk_details/evidence/tool_calls）（**36 表为阶段六时点口径；现行 40 表，DEC-076 V011 后**）
- [x] `mvn -q test` 173/173、前端 `npx vitest run` 25/25 基线通过
- [x] 阶段六范围完成：对话首页/流式/Markdown/复制/重新生成/停止/重试/历史切换/风险卡片/证据/确认写入
- [x] 风险卡片与证据数据只来自后端结构化结果（riskDetails/evidence），前端不拼接规则结论
- [x] 交付：前端页面与三组件 + API/SSE 封装 + vitest 测试 + 浏览器验收 + 更新项目管理文档 + 停止等待人工验收
