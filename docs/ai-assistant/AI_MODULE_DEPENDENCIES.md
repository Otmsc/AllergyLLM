# AI 助手模块依赖与接口规划

> 项目：药安鉴（Drug Allergy Check）
> 阶段：阶段一「项目分析与 AI 助手总体架构设计」
> 日期：2026-12-03
> 状态：设计完成，待人工审核；本文件不包含已实现代码

---

## 1. 现有模块清单

### 1.1 后端（`backend/src/main/java/com/hnucm/allergy`）

| 包 | 关键类 | 现有职责 | 与 AI 助手的关系 |
| --- | --- | --- | --- |
| `security` | `SecurityConfig`、`JwtAuthFilter`、`JwtUtil`、`SecurityUtils` | JWT 认证、角色与账号状态校验 | 助手接口复用；工具内部复用当前用户上下文 |
| `user` | `AuthService`、`AuthController` | 注册、登录 | 不直接依赖 |
| `profile` | `ProfileService`、`ProfileController`、`AllergyController` | 档案、过敏记录、档案权限 | 助手读取档案权限与过敏摘要；只读 |
| `family` | `FamilyService`、`FamilyController` | 家属授权 VIEW/EDIT | 档案权限由 `ProfileService.requireAccess` 统一覆盖 |
| `knowledge` | `DrugService`、`DrugController`、`DrugIngestionService` | 药品查询、详情、外部回填 | 助手复用本地药品查询；**不使用会触发外部抓取的路径** |
| `screening` | `ScreeningService`、`ScreeningController` | 规则匹配、筛查落库、只读评估 | 助手通过 `evaluate` 做只读筛查 |
| `medication` | `MedicationService`、`MedicationController`、`ReactionController` | 用药与反应记录 | 可选工具：最近用药摘要 |
| `ai` | `AiAdviceService`、`AiAdviceController`、`OpenAiCompatibleProvider`、`TemplateAdviceProvider` | 结果页四段 AI 建议 | 与助手分离；可复用其降级思想与配置 |
| `assistant` | `AssistantService`、`AssistantController`、`AssistantLlmClient` | 当前助手基础页与同步接口 | 阶段二起在此包内扩展 Agent/RAG/会话 |
| `admin` | `AdminKnowledgeService`、`AdminStatsService` 等 | 知识库维护、审核、统计 | 知识块构建与重建的触发来源；助手不写管理端数据 |
| `common` | `ApiResponse`、`BizException`、`ErrorCode`、`PageView` | 统一响应与异常 | 新接口保持同一结构 |
| `config` | `CorsConfig`、`MybatisPlusConfig`、`OpenApiConfig` | CORS、分页、OpenAPI | 新增配置在此扩展 |
| `mapper` | 21 个 Mapper | MyBatis-Plus 数据访问 | 助手新增查询优先复用现有 Mapper；复杂图谱查询可新增 Mapper |

### 1.2 前端（`frontend/src`）

| 模块 | 关键文件 | 现有职责 | 与 AI 助手的关系 |
| --- | --- | --- | --- |
| 路由 | `router/index.js` | 8 个用户端路由 + 6 个管理端路由 | `/assistant` 已存在 |
| 导航 | `components/AppLayout.vue` | 顶部导航与移动标签栏 | 已加入「05 AI 助手」 |
| 助手页 | `views/AssistantView.vue` | 对话、引用卡、档案卡、模板/模型标识 | 阶段六升级为流式、会话、反馈 |
| API | `api/index.js`、`api/http.js` | Axios 封装、JWT 注入、统一错误 | 新增会话与流式接口 |
| 状态 | `stores/auth.js`、`stores/session.js`、`stores/prefs.js` | 登录态、当前档案、偏好 | 助手读取当前 `profileId` |
| 组件 | `BlisterBoard.vue`、`SpectrumBar.vue`、`ToolDrawer.vue` | BLISTER 视觉组件 | 助手沿用视觉规范 |

---

## 2. 模块依赖关系

```mermaid
flowchart TB
  UI[AssistantView.vue] --> API[api/index.js]
  API --> C[AssistantController]
  C --> SEC[Security / JwtAuthFilter]
  C --> AG[AgentOrchestrator（新）]
  AG --> IG[InputGuard（新）]
  AG --> TR[ToolRegistry（新）]
  AG --> PB[PromptBuilder（新）]
  AG --> LLM[LlmClient（扩展）]
  AG --> OG[OutputGuard（新）]
  TR --> GR[GraphRetriever（新）]
  TR --> HR[HybridRetriever（新）]
  TR --> RE[RuleEngineAdapter（新）]
  TR --> MED[MedicationService（现有）]
  GR --> DB[(MySQL 现有表 + 新表)]
  HR --> DB
  RE --> SS[ScreeningService.evaluate（现有）]
  SS --> DB
  PB --> LLM
  LLM --> EXT[LLM API]
  OG --> C
  AG --> SESS[ChatSessionService（新）]
  SESS --> DB
  TR --> TOOLLOG[ToolCallLog（新）]
  TOOLLOG --> DB
```

依赖方向必须单向：`assistant → profile / knowledge / screening / medication`，**禁止反向依赖**。`screening` 不得 import `assistant` 或 `ai`。

---

## 3. 复用清单

| 复用对象 | 具体方法/类 | 用途 | 使用注意事项 |
| --- | --- | --- | --- |
| 当前登录用户 | `SecurityUtils.currentUser()` | 获取 `userId`、`roleCode` | 不从请求体接收 userId |
| 档案权限 | `ProfileService.get(userId, profileId)` / `requireAccess` | 校验 OWNER/EDIT/VIEW | 工具内部再次校验，不信任模型 |
| 档案过敏摘要 | `ProfileService.listAllergies` 或现有聚合查询 | 生成脱敏的规则输入 | 只取评估所需字段，不发送备注 |
| 药品本地查询 | `DrugService.localSearch` / `DrugMapper` | 实体链接与候选 | **不要调用会触发 openFDA 的 `search`** |
| 药品详情 | `DrugService.detail` / `DrugMapper` + `DrugIngredientMapper` | 成分、说明书字段 | 只读 |
| 成分与规则 | `IngredientMapper`、`IngredientAllergenMapper`、`AllergenMapper` | 图谱查询 | 仅 APPROVED 规则进入结论 |
| 来源 | `KnowledgeSourceMapper`、`DrugSourceMapper` | 引用与来源展示 | 保留来源标题、发布方、版本日期 |
| 规则评估 | `ScreeningService.evaluate` | 只读比对 | 不写 `screening_record`；返回 `screeningId=null` |
| 最近用药（可选） | `MedicationService` 分页查询 | 回答“我最近吃了什么” | 需档案读权限；默认不主动展示 |
| 模型配置 | `app.ai.*` | base-url、key、model、timeout | 与结果页 AI 建议共用；Key 只在服务端 |
| 降级模板 | `TemplateAdviceProvider` 思路 | 无模型时回答 | 助手需要独立模板，不直接复用四段结构 |
| 前端登录态 | `stores/auth.js`、`stores/session.js` | 当前用户与档案 | 切换档案时提示会话上下文变化 |

### 3.1 禁止复用/禁止调用的部分

- `DrugIngestionService`：会访问外部药品接口，助手不能在用户提问时隐式抓取。
- `AiAdviceService.generate`：会写 `ai_advice_record`，助手不应产生结果页建议记录；结果页 AI 与助手保持两条链路。
- 管理端写接口：助手没有审核/修改知识库权限。
- 任何直接 Mapper 写入：助手工具只读。

---

## 4. 必须新建的模块

| 模块 | 建议包/类 | 职责 | 所属阶段 |
| --- | --- | --- | --- |
| 输入守卫 | `assistant.guard.InputGuard` | 长度、PII、提示注入、频率 | 阶段四 |
| 输出守卫 | `assistant.guard.OutputGuard` | 风险一致性、引用、禁答、PII | 阶段四 |
| Agent 编排 | `assistant.agent.AgentOrchestrator` | 意图、计划、工具循环、降级 | 阶段四 |
| 工具注册 | `assistant.tool.ToolRegistry`、`AssistantTool` | 白名单、参数校验、超时、日志 | 阶段四 |
| 图谱检索 | `assistant.retrieval.GraphRetriever` | 药品—成分—规则—来源 | 阶段三 |
| 混合检索 | `assistant.retrieval.HybridRetriever` | 结构化 + 词法 + RRF | 阶段三 |
| 证据包 | `assistant.retrieval.EvidenceBundle` | 统一证据结构 | 阶段三 |
| 知识块构建 | `assistant.ingest.ChunkBuilder`、`ChunkIndexService` | 切分、哈希、索引刷新 | 阶段二 |
| 会话服务 | `assistant.session.ChatSessionService` | 创建/查询/删除会话 | 阶段五 |
| 消息服务 | `assistant.session.ChatMessageService` | 消息、引用、状态 | 阶段五 |
| 工具日志 | `assistant.audit.ToolCallLogService` | 调用留痕 | 阶段四 |
| 流式接口 | `assistant.api.AssistantStreamController` | SSE / 断线处理 | 阶段五 |
| 前端流式 | `AssistantView.vue` + `api/assistantStream.js` | fetch 流式渲染、取消、重试 | 阶段六 |
| 评测脚本 | `scripts/ai_eval.mjs` / `.ps1` | 金标问题、召回、引用、禁答 | 阶段七 |

> 模块名是设计建议，编码阶段可按实际包结构精简；不得为了分层而制造空壳。

---

## 5. 数据库复用与新增需求

### 5.1 现有 20 表复用

| 域 | 表 | 助手用途 | 是否修改结构 |
| --- | --- | --- | --- |
| 账户与档案 | `sys_user`、`user_profile`、`profile_access`、`profile_allergy` | 用户、档案权限、过敏摘要 | 否 |
| 过敏原 | `allergen`、`allergen_alias` | 实体链接、过敏原解释 | 否 |
| 药品 | `drug`、`drug_alias`、`ingredient`、`ingredient_alias` | 药品/成分实体与别名 | 否 |
| 关系 | `drug_ingredient`、`ingredient_allergen` | 图谱边、规则 | 否 |
| 来源 | `knowledge_source`、`drug_source` | 引用与来源 | 否 |
| 筛查 | `screening_record`、`screening_detail` | 可选历史工具；不作为助手写库目标 | 否 |
| AI 建议 | `ai_advice_record` | 结果页 AI 建议，保持独立 | 否 |
| 用药 | `medication_record`、`adverse_reaction` | 可选“最近用药”工具 | 否 |
| 审计 | `knowledge_audit_log` | 知识块重建触发依据 | 否 |

### 5.2 新增表（阶段二/五实施，当前未建）

#### 5.2.1 `ai_knowledge_chunk`（RAG 知识块）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `chunk_id` | BIGINT UNSIGNED PK | 主键 |
| `source_type` | VARCHAR(30) | DRUG_LABEL / KNOWLEDGE_SOURCE / ALLERGEN_NOTE / RULE_BASIS |
| `drug_id` | BIGINT UNSIGNED NULL | 关联药品 |
| `ingredient_id` | BIGINT UNSIGNED NULL | 关联成分 |
| `allergen_id` | BIGINT UNSIGNED NULL | 关联过敏原 |
| `source_id` | BIGINT UNSIGNED NULL | 关联 `knowledge_source` |
| `title` | VARCHAR(200) | 证据标题 |
| `chunk_text` | TEXT | 切分后的正文 |
| `token_count` | INT UNSIGNED | 估算 token |
| `metadata_json` | JSON NULL | 剂型、厂商、字段名、审核状态等 |
| `content_hash` | CHAR(64) | SHA-256，去重与增量更新 |
| `chunk_status` | TINYINT | 1 可用 / 0 停用 |
| `created_at` / `updated_at` | DATETIME | 时间 |

索引：`FULLTEXT(title, chunk_text) WITH PARSER ngram`；`drug_id`、`allergen_id`、`source_id`、`content_hash`。

#### 5.2.2 `ai_chat_session`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `session_id` | BIGINT UNSIGNED PK | 会话主键 |
| `user_id` | BIGINT UNSIGNED FK | 所属用户 |
| `profile_id` | BIGINT UNSIGNED NULL FK | 当前档案 |
| `title` | VARCHAR(100) | 会话标题（可由首问生成） |
| `status` | VARCHAR(20) | ACTIVE / ARCHIVED |
| `created_at` / `updated_at` / `last_message_at` | DATETIME | 时间 |

索引：`user_id + last_message_at`、`profile_id`。

#### 5.2.3 `ai_chat_message`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `message_id` | BIGINT UNSIGNED PK | 消息主键 |
| `session_id` | BIGINT UNSIGNED FK | 会话 |
| `role` | VARCHAR(20) | USER / ASSISTANT / TOOL / SYSTEM |
| `content` | TEXT | 消息正文（工具消息为摘要） |
| `provider` | VARCHAR(50) NULL | 模型提供方 |
| `model_name` | VARCHAR(100) NULL | 模型名 |
| `prompt_version` | VARCHAR(50) NULL | 提示词版本 |
| `request_status` | VARCHAR(20) | SUCCESS / FAILED / FALLBACK |
| `error_message` | VARCHAR(500) NULL | 失败原因 |
| `citations_json` | JSON NULL | 引用证据 ID 与来源 |
| `prompt_tokens` / `completion_tokens` / `latency_ms` | INT NULL | 用量与耗时 |
| `created_at` | DATETIME | 时间 |

索引：`session_id + created_at`。

#### 5.2.4 `ai_tool_call_log`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `call_id` | BIGINT UNSIGNED PK | 主键 |
| `message_id` | BIGINT UNSIGNED NULL FK | 关联回答消息 |
| `user_id` | BIGINT UNSIGNED | 调用用户 |
| `tool_name` | VARCHAR(50) | 工具名 |
| `request_json` | JSON NULL | 脱敏后的参数 |
| `response_summary` | VARCHAR(1000) NULL | 结果摘要 |
| `status` | VARCHAR(20) | SUCCESS / FAILED / DENIED |
| `latency_ms` | INT NULL | 耗时 |
| `error_message` | VARCHAR(500) NULL | 错误 |
| `created_at` | DATETIME | 时间 |

索引：`message_id`、`user_id + created_at`、`tool_name`。

#### 5.2.5 `ai_answer_feedback`（阶段七可选）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `feedback_id` | BIGINT UNSIGNED PK | 主键 |
| `message_id` | BIGINT UNSIGNED FK | 回答消息 |
| `user_id` | BIGINT UNSIGNED | 用户 |
| `rating` | TINYINT | 1 有用 / 0 无用 |
| `reason` | VARCHAR(500) NULL | 反馈原因 |
| `created_at` | DATETIME | 时间 |

### 5.3 数据迁移与重建

1. 阶段二编写一次性回填脚本：从 `drug` 的说明书字段、`ingredient.description`、`allergen.description/risk_note`、`ingredient_allergen.match_basis` 生成知识块。
2. 计算 `content_hash`，重复执行幂等。
3. 规则审核状态变化后，重建关联块或更新 `metadata_json.review_status`。
4. 不在 20 张现有表上做破坏性变更；如需新增索引，单独评估并记录。

### 5.4 数据保留与隐私

- `ai_chat_message.content` 可能含健康信息：限制访问、提供删除、按 30 天归档（待确认）。
- `ai_tool_call_log.request_json` 不记录完整问题、姓名、手机号；只记录工具名、ID、关键词哈希或脱敏摘要。
- 日志与备份遵循最小化原则。

---

## 6. 前后端接口规划

### 6.1 已有接口（保留）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/assistant/status` | 模型/模板状态、建议问题、免责声明 |
| POST | `/api/assistant/chat` | 同步对话，当前实现 |

现有请求：

```json
{
  "message": "阿莫西林胶囊有哪些成分？",
  "profileId": 7,
  "history": [
    {"role": "user", "content": "..."},
    {"role": "assistant", "content": "..."}
  ]
}
```

### 6.2 目标接口

| 方法 | 路径 | 认证 | 用途 | 返回 |
| --- | --- | --- | --- | --- |
| POST | `/api/assistant/sessions` | JWT | 创建会话 | `sessionId`、创建时间 |
| GET | `/api/assistant/sessions` | JWT | 会话列表（分页） | 会话摘要 |
| GET | `/api/assistant/sessions/{id}` | JWT + 归属校验 | 会话详情与消息 | 消息、引用、规则卡 |
| DELETE | `/api/assistant/sessions/{id}` | JWT + 归属校验 | 删除会话 | 空 |
| POST | `/api/assistant/sessions/{id}/messages` | JWT + 档案权限 | 同步发送（降级） | 回答、引用、规则结果 |
| POST | `/api/assistant/sessions/{id}/messages/stream` | JWT + 档案权限 | SSE 流式发送 | `text/event-stream` |
| POST | `/api/assistant/messages/{id}/feedback` | JWT + 归属校验 | 回答反馈 | 空 |
| GET | `/api/assistant/status` | JWT | 状态与能力 | 配置、检索、模型 |

### 6.3 统一请求结构

```json
{
  "message": "阿莫西林胶囊和青霉素过敏有什么关系？",
  "profileId": 7,
  "clientRequestId": "uuid-optional",
  "locale": "zh-CN"
}
```

校验：`message` 1–500 字；`profileId` 可空；`clientRequestId` 幂等可选；`history` 仅在旧接口接受。

### 6.4 统一响应结构（同步）

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "sessionId": 12,
    "messageId": 88,
    "answer": "……",
    "provider": "TEMPLATE",
    "modelName": "knowledge-template-v1",
    "fallbackUsed": false,
    "grounded": true,
    "risk": {
      "matchStatus": "MATCHED",
      "riskLevel": "HIGH",
      "matchedCount": 1,
      "details": []
    },
    "references": [
      {"type": "RULE", "title": "阿莫西林 → 青霉素类", "detail": "直接对应 · 高风险", "link": "/drugs/1", "tag": "已审核规则"}
    ],
    "suggestions": ["……"],
    "disclaimer": "……",
    "latencyMs": 320
  }
}
```

注意：`risk` 为规则引擎结构化结果，与 `answer` 分离；前端不得把 `answer` 解析成风险等级。

### 6.5 SSE 事件

```text
event: meta
data: {"sessionId":12,"messageId":88,"provider":"DEEPSEEK","model":"deepseek-chat"}

event: tool
data: {"tool":"evaluate_allergy_risk","status":"running"}

event: evidence
data: {"items":[{"evidenceId":"DRUG:1","type":"DRUG","title":"阿莫西林胶囊"}]}

event: delta
data: {"text":"根据知识库中的已审核规则……"}

event: done
data: {"messageId":88,"citations":["DRUG:1","RULE:41"],"risk":{...},"usage":{"promptTokens":1200,"completionTokens":180},"latencyMs":3200}

event: error
data: {"code":"AI_TIMEOUT","message":"模型响应超时，已切换本地模板"}
```

### 6.6 错误码建议

| code | HTTP | 含义 |
| --- | --- | --- |
| `ASSISTANT_INPUT_INVALID` | 400 | 问题为空/超长/非法字符 |
| `ASSISTANT_UNAUTHORIZED` | 401 | 未登录/令牌失效 |
| `ASSISTANT_PROFILE_FORBIDDEN` | 403 | 无权访问档案 |
| `ASSISTANT_SESSION_NOT_FOUND` | 404 | 会话不存在或不属于当前用户 |
| `ASSISTANT_RATE_LIMITED` | 429 | 频率限制 |
| `ASSISTANT_MODEL_TIMEOUT` | 200/SSE error | 模型超时，已降级 |
| `ASSISTANT_RETRIEVAL_EMPTY` | 200 | 未检索到证据，正常返回说明 |

### 6.7 前端调用方式

- 同步：Axios（现有 `http`），保留 `/chat` 降级。
- 流式：`fetch` + `ReadableStream`，携带 `Authorization`；解析 `event:` / `data:` 行。
- 取消：`AbortController`；切换会话或离开页面时中止。
- 重试：仅对网络错误与 5xx 提供手动重试；不自动重试模型超时。
- UI：`delta` 追加文本；`risk` 单独卡片；`references` 单独列表；`error` 显示降级提示。

---

## 7. 调用时序（目标）

```mermaid
sequenceDiagram
  participant U as 用户
  participant F as AssistantView
  participant C as AssistantController
  participant A as AgentOrchestrator
  participant T as ToolRegistry
  participant G as Graph/HybridRetriever
  participant R as RuleEngineAdapter
  participant L as LlmClient
  participant V as OutputGuard
  participant D as MySQL

  U->>F: 输入问题
  F->>C: POST /sessions/{id}/messages/stream
  C->>C: JWT + 参数 + 限流
  C->>A: 转交（userId, profileId, message）
  A->>A: 输入守卫 + 意图识别
  A->>T: 计划工具
  T->>G: 检索药品/规则/知识块
  G->>D: 图谱 + FULLTEXT 查询
  T->>R: evaluate(profileId, drugId)
  R->>D: 读取档案、规则、成分
  R-->>T: 规则结果（只读）
  T-->>A: EvidenceBundle
  A->>L: Prompt（证据 + 规则结果）
  L-->>A: 文本流
  A->>V: 风险一致性/引用/禁答校验
  V-->>C: 通过或模板降级
  C-->>F: SSE: meta/tool/evidence/delta/done
  F-->>U: 文本 + 规则卡 + 引用
```

---

## 8. 依赖约束与变更影响

### 8.1 约束

1. `assistant` 只依赖现有 Service 的只读方法；不得直接写 Mapper。
2. `screening` 不依赖 `assistant`/`ai`；规则引擎保持独立。
3. 工具内部必须重新校验权限，不能只依赖 Controller。
4. 任何工具不得接收原始 SQL、URL、文件路径作为参数。
5. 模型输出不得直接回写数据库；只写会话/日志表。
6. 新增表不修改现有 20 表结构；如需索引调整，单独评审。

### 8.2 变更影响评估（后续阶段）

| 变更 | 影响范围 | 风险 |
| --- | --- | --- |
| 新增 AI 表 | MySQL 迁移、备份 | 低（新增表，不动旧表） |
| 新增知识块索引 | 数据量、FULLTEXT 性能 | 中（需评测） |
| 引入 SSE | Nginx、线程池、前端 | 中（代理缓冲） |
| 引入工具调用 | 安全、审计、权限 | 高（需红队） |
| 会话落库 | 隐私、保留策略 | 中—高 |
| 部署容器化 | 运维、备份 | 中 |

---

## 9. 与现有 AI 建议的边界

| 项 | 结果页 AI 建议（现有） | AI 助手（目标） |
| --- | --- | --- |
| 触发 | 针对某次筛查记录 | 用户自由提问 |
| 输入 | 该次筛查结构化结果 | 问题 + 图谱/知识块证据 + 可选规则结果 |
| 输出 | 固定四段 | 自由文本 + 引用 + 可附规则卡 |
| 落库 | `ai_advice_record` | `ai_chat_message` / `ai_tool_call_log` |
| 工具调用 | 无 | 白名单工具 |
| 流式 | 无 | 有 |
| 规则关系 | 只解释该次结果 | 可调用只读评估，但不得改写 |

两者共用：模型配置、模板降级思想、免责声明、最小外发原则；**不共用写库逻辑**。

---

## 10. 参考

- `AI_ASSISTANT_ARCHITECTURE.md`
- `AI_TECH_STACK_EVALUATION.md`
- `docs/design/schema.sql`
- `docs/design/OPENAPI.yaml`
- `CURRENT_CONTEXT.md` 路由与接口章节
