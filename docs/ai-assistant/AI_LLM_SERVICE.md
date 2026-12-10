# AI 基础问答服务与大模型接入设计

> 版本：V1.1（2026-12-10，DEC-069 增补 usage 采集与成本统计）
> 阶段：AI 助手阶段四「大模型服务与 AI 基础问答」
> 范围：DeepSeek 接入、模型调用封装、基础问答编排、降级策略；不开发完整 Agent
> 关联文档：`AI_PROMPT_DESIGN.md`、`AI_CONVERSATION_DESIGN.md`、`AI_RAG_API.md`

## 1. 目标与边界

本阶段把阶段三的混合 RAG 检索升级为「可对话、可引用、可降级」的基础问答服务：

```text
用户问题
  → 问题校验（空/超长）
  → RAG 检索（阶段三 RagSearchService 复用）
  → 证据上下文组装（文档、图谱关系、矛盾提示）
  → 场景 Prompt 选择（药品知识/过敏风险/证据不足/紧急/非医疗）
  → DeepSeek 模型调用（失败自动降级）
  → 回答 + 引用 + 相关药品 + 风险快照 + 安全提示
  → 会话持久化（用户消息与回答、证据快照）
```

**红线**：

1. 模型只能解释已检索到的可靠证据；证据中没有的成分、禁忌、过敏关系一律不得编造。
2. `riskResult` 只来自正式筛查服务（`ScreeningService.evaluate`），模型输出永远不能填入。
3. 模型不可用（未配置/Key 错误/超时/网络异常）时降级为本地知识模板，并明确标注 `fallback=true`。
4. 会话与消息只与用户身份绑定，越权访问一律 404。

## 2. 技术选型评估

| 方案 | 优点 | 缺点 | 结论 |
| --- | --- | --- | --- |
| Spring AI | 统一抽象、结构化输出、工具调用预留 | 额外大依赖；对 DeepSeek 的支持版本随 Spring AI 迭代变化；与现有轻量代码风格不一致 | **不采用**（阶段四） |
| 自定义 HTTP 客户端（JDK HttpClient + Jackson） | 零新依赖；流式与非流式完全可控；与现有 `AssistantLlmClient` 风格一致；便于单测注入本地 HttpServer | 需自行处理 SSE 解析与错误映射 | **采用** |

选择自定义客户端的原因：

- 现有项目已用 `java.net.http.HttpClient` 封装过 OpenAI 兼容接口（`AssistantLlmClient`），团队无学习成本。
- DeepSeek 的 `chat/completions` 与 OpenAI 完全兼容，封装量小。
- 不引入新框架符合阶段一技术评估「不为了技术数量强制引入框架」的结论。
- 流式解析（SSE `data:` 行 + `[DONE]`）用 JDK 自带能力即可实现。

## 3. 模型接入

### 3.1 配置（全部可配，Key 只走环境变量）

`application.yml` → `app.llm.*`：

| 配置 | 环境变量 | 默认值 | 说明 |
| --- | --- | --- | --- |
| base-url | LLM_BASE_URL | https://api.deepseek.com/v1 | OpenAI 兼容地址 |
| api-key | LLM_API_KEY（回退 AI_API_KEY） | 空 | **不提供配置文件默认值，不得硬编码** |
| model | LLM_MODEL | deepseek-chat | 可切换 deepseek-reasoner 等 |
| provider | LLM_PROVIDER | DEEPSEEK | 仅用于记录与展示 |
| timeout-ms | LLM_TIMEOUT_MS | 15000 | 单次请求总超时 |
| connect-timeout-ms | LLM_CONNECT_TIMEOUT_MS | 5000 | 建连超时 |
| max-retries | LLM_MAX_RETRIES | 2 | 非流式重试次数（网络/超时/5xx） |
| retry-backoff-ms | LLM_RETRY_BACKOFF_MS | 500 | 线性退避基数 |
| temperature | — | 0.3 | 医学问答用低温度 |
| max-tokens | LLM_MAX_TOKENS | 1024 | 0 表示不传 |
| stream-read-timeout-ms | LLM_STREAM_READ_TIMEOUT_MS | 30000 | 流式建立超时 |
| price-prompt-per-m | LLM_PRICE_PROMPT_PER_M | 2.0 | 输入单价估算（元/百万 token，DEC-069，非账单口径） |
| price-completion-per-m | LLM_PRICE_COMPLETION_PER_M | 3.0 | 输出单价估算（元/百万 token，DEC-069，非账单口径） |

### 3.2 统一调用接口（预留更换模型）

```java
public interface LlmProvider {
    String name();                                  // 提供方标识
    String model();                                 // 模型名
    boolean available();                            // Key 是否已配置
    LlmReply chat(List<LlmTurn> messages);          // 非流式
    StreamHandle stream(List<LlmTurn> messages, StreamSink sink); // 流式，可取消
}
```

更换模型只需替换 `LlmProvider` 实现类，业务层（`ChatService`）不感知厂商。

- `LlmService`：门面。非流式调用按策略重试——`TIMEOUT`/`NETWORK`/`HTTP_5xx` 可重试；`UNAUTHORIZED`/`NOT_CONFIGURED`/参数类错误不重试。
- `DeepSeekLlmProvider`：JDK HttpClient 实现；错误映射为 `LlmException(TIMEOUT/UNAUTHORIZED/HTTP_xxx/NETWORK/EMPTY_RESPONSE)`。
- `StreamHandle`：流式请求句柄，调用方可 `close()` 主动中断（用户取消、连接断开）。

### 3.3 降级

`ChatService` 捕获 `LlmException` 或 Key 未配置时，使用 `LocalFallbackAnswer` 模板（从 RAG 结果确定性拼装）：

- 有证据：复述 Top-1 文档摘要 + 已审核图谱关系，标注来源与审核状态；
- 无证据：明确「知识库未收录」，提醒未收录不等于安全；
- 紧急：先输出「立即停药并拨打 120 或前往急诊」；
- 回答标注 `provider=LOCAL_FALLBACK`、`fallback=true`，警告附「模型服务不可用」。

## 4. 问答编排（ChatService）

流程：

1. `validate`：非空、≤500 字，否则 400。
2. `ragSearchService.search(...)`：普通用户只能检索 APPROVED 文档与关系（沿用阶段三语义）。
3. 组装上下文（预算控制）：
   - 文档：最多 4 篇，每篇摘要 ≤350 字，含标题/来源/类型/审核状态；
   - 图谱关系：最多 8 条，含路径、matchType、riskLevel、reviewStatus；
   - 矛盾提示：附 `conflictNotes`。
4. 场景选择：`emergency`（呼吸困难/喉头水肿/晕厥等）＞ `nonMedical`（无证据且属天气/闲聊等）＞ `insufficient`（无证据）＞ `allergyRisk`（含过敏原实体或图谱关系）＞ `drugQa`（默认）。
5. 调用模型：`[system, 历史轮次≤8, 场景指令+问题+证据上下文]`。
6. 组装返回：
   - `citations`：文档引用 + 图谱关系来源（去重，最多 6 条）；
   - `relatedDrugs`：实体中的药品 + 文档适用药品（最多 6 条）；
   - `riskResult`：仅当请求显式携带 `profileId`+`drugId` 时调用 `ScreeningService.evaluate`（只读、不落库）；否则为 `null`；
   - `warning`：免责声明 + 紧急提示 + 降级提示 + 未调用筛查提示；
   - `conversationId`：自动创建或沿用会话。
7. 持久化：USER/ASSISTANT 两条消息，回答消息保存 citations/relatedDrugs/riskResult 快照。

## 5. 流式（SSE）

`POST /api/ai/chat/stream`（`Content-Type: text/event-stream`，响应头 `Connection: close`）。

事件序列：

```text
event: meta   data: {conversationId, insufficientEvidence, provider, model}
event: delta  data: {"text":"知识"}   ← 模型增量，可能多条
...
event: done   data: {answer, citations, relatedDrugs, riskResult, warning, conversationId, provider, model, fallback, insufficientEvidence}
```

或出错时：`event: error data: {"message": "..."}`，随后以本地模板补发 `delta*` + `done`。

处理约定：

| 场景 | 处理 |
| --- | --- |
| 正常结束 | 模型流 EOF/`[DONE]` → 发送 `done`（完整结构化结果）→ 延迟 800ms 后关闭连接，避免终止分块丢失 |
| 请求中断/用户取消 | `StreamHandle.close()` 关闭模型输入流 → 读取线程收到异常 → 回调被 `finished` 标志忽略，连接由客户端断开触发 `onCompletion/onError` 清理 |
| 模型超时 | 建立流超时（30s）或整响应超时 → `error` 事件 → 本地模板补发 `done` |
| 网络异常 | 同上，`error` + 降级 `done` |
| 连接关闭后资源释放 | `emitter.onCompletion/onTimeout/onError` 统一执行 `handle.close()` 并移除句柄 |

约束：**流式过程中只发送文本增量；引用、风险等级等结构化字段只在 `done` 事件一次性给出**（检索与筛查在流开始前已完成校验），不会把未校验内容当作最终结果提前展示。

## 6. 回答格式

`ChatReplyView`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| answer | string | 回答正文 |
| citations | CitationView[] | 引用证据（type/title/sourceName/sourceType/reviewStatus/formal/url） |
| relatedDrugs | RelatedDrugView[] | 相关药品（drugId/name） |
| riskResult | RiskResultView/null | 正式筛查结果；未调用筛查时为 null |
| warning | string | 安全提示（免责声明/紧急/降级/未筛查） |
| conversationId | long | 会话 ID |
| provider | string | DEEPSEEK / LOCAL_FALLBACK |
| model | string | 模型名 |
| fallback | boolean | 是否降级 |
| insufficientEvidence | boolean | 是否证据不足 |

## 7. 安全与合规

- API Key 只从环境变量读取；`GET /api/ai/status` 不返回 Key；日志不打印 Key。
- 检索证据来自已审核文档与已审核关系；模型不能自填风险等级。
- 会话归属服务端强制校验；越权返回 404，不泄露会话存在性。
- 历史上下文每轮截断 400 字、最多 8 轮，控制上下文长度。
- 模型输出仅作为信息整理；所有回答强制携带「不构成诊断或处方」声明。
- 过敏史不外发：本阶段上下文只包含检索到的公开药品知识，不读取用户过敏档案（除非用户显式传入 `profileId`+`drugId` 触发只读筛查，筛查结果仅由规则引擎计算）。

## 8. 模块与文件

| 模块 | 文件 |
| --- | --- |
| 配置 | `application.yml` `app.llm.*`；`llm/LlmProperties.java` |
| 接口与实现 | `llm/LlmProvider.java`、`llm/DeepSeekLlmProvider.java`、`llm/LlmService.java`、`llm/LlmException.java`、`llm/StreamHandle.java` |
| Prompt 管理 | `resources/prompts.yml`、`llm/PromptRegistry.java` |
| 会话 | `conversation/AiConversation.java`、`AiConversationMessage.java`、`ConversationService.java`、`ConversationController.java` |
| 问答编排 | `chat/ChatService.java`、`chat/ChatController.java`、`chat/dto/ChatViews.java` |
| 迁移 | `deploy/migrations/V004__ai_conversation.sql`、`V010__ai_llm_usage.sql`（DEC-069） |
| 测试 | `backend/src/test/java/com/hnucm/allergy/llm|conversation|chat/`、`scripts/verify_ai_chat.ps1` |

## 9. 测试与验证

- 单元测试（27 个新增，全量 143/143）：
  - `DeepSeekLlmProviderTest`：成功/401/超时/重试/流式解析/流式 429/未配置不发起网络调用。
  - `PromptRegistryTest`：模板渲染、缺失模板快速失败、六个场景齐全。
  - `ConversationServiceTest`：归属校验 404、已结束会话拒绝、上下文截断与轮数限制、消息计数。
  - `ChatServiceTest`：无证据不编造、有证据引用、模型失败降级、紧急优先、riskResult 仅由筛查填充、注入约束、空/超长 400、多轮历史进入上下文、流式持久化与流式降级。
- 真实接口（`scripts/verify_ai_chat.ps1`，**34/34**）：
  - 真实 DeepSeek 多轮问答、引用证据、无证据、紧急、非医疗、注入、400 校验、筛查集成、会话 CRUD、跨用户 404、SSE 完整事件流（curl 退出码 0）。
  - 另实测：无效 Key → `fallback=true` + 本地知识模板 + 明确警告（约 3.9s，含一次 401 无重试）。

## 10. 已知限制

1. 流式行级空闲超时未实现（当前依赖总超时与读循环退出），半开连接由 `stream-read-timeout-ms` 的建立超时与 `SseEmitter` 超时兜底。
2. 上下文窗口按字符截断而非 token 精确计量；`max-tokens` 控制输出长度。usage 已按 API 返回的真实 token 采集（V010，DEC-069），但上下文预算仍按字符截断。
3. 模型输出未做引用编号强校验（如“引用[1]”是否存在）；阶段五/七引入引用校验与幻觉评测。
4. 本机未接入前端 SSE 消费；前端流式接入在阶段六实施，接口已按浏览器 EventSource 语义设计（`done` 事件后前端主动关闭连接）。

## 11. usage 采集与成本统计（DEC-069 增补）

- 新表 `ai_llm_usage`（`deploy/migrations/V010__ai_llm_usage.sql`，幂等）：usage_id 主键、conversation_id/user_id（可空）、purpose（AGENT/AGENT_STREAM/CHAT/CHAT_STREAM/ASSISTANT，默认 UNKNOWN）、provider/model、prompt_tokens/completion_tokens/total_tokens（可空，API 未返回时不编造）、first_token_ms（首字延迟）、elapsed_ms、created_at；3 个索引。**不记录问答正文**。
- 采集链路：`DeepSeekLlmProvider` 流式请求携带 `stream_options.include_usage=true`；`LlmUsage`/`LlmUsageContext` 携带 purpose 与会话/用户标识；`LlmUsageRecorder` 统一落库（实体 `AiLlmUsage` + `AiLlmUsageMapper`）；`AssistantLlmClient/AssistantService`（ASSISTANT）、`ChatService`（CHAT/CHAT_STREAM）、Agent（AGENT/AGENT_STREAM）已接入。
- 统计接口：`GET /api/admin/ai/stats?days=7`（ADMIN；窗口 clamp 1–90 天）→ 调用量/成功率（SUCCESS/(SUCCESS+FAILED)，DENIED 单列）/任务完成率（窗口内每会话最后一条 ASSISTANT 非拒答且无 FAILED 工具）/延迟 P50/P95（最近秩法）/token 与成本估算（配置单价 × 真实 token，**估算非账单**）。管理端对话审计页新增统计卡片（vitest 82/82）。
- 清理：`AiAuditCleanupService` 每日 03:30 同步清理 90 天前的 `ai_llm_usage`（与对话审计同策略）。
