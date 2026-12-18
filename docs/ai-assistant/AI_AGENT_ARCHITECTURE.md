# AI Agent 架构设计（阶段五交付文档）

> 版本：V1.2（2026-12-18，DEC-076 增补确认语义加固/零命中映射/外发最小化；V1.1 2026-12-10 DEC-069）
> 对应代码：`backend/src/main/java/com/hnucm/allergy/agent/**`、`deploy/migrations/V005__agent_tool_audit.sql`、`V010__ai_llm_usage.sql`、`V011__consent_and_opaque_invitation.sql`（同意/邀请，联动模块）
> 状态：阶段五已验收（阶段七 169/169，阶段七自测范围 P0=0）；DEC-069 质量回归 run2 **6/6**；DEC-076 外部评审整改本地验证通过（vitest 98/98，后端单测全量通过见回归报告，未部署）

## 1. 总体设计

药安鉴 AI 助手采用**单 Agent + 受控工具调用**架构：Agent 负责意图理解、判断是否需要补充信息、选择工具、提取参数、请求后端业务工具、根据工具返回组织回答，并对不完整信息主动追问。**不引入多个互相协作的自主 Agent。**

```
用户问题
  → 输入校验 / 提示词注入检测
  → 紧急症状短路（立即就医提示，不执行工具链）
  → 待确认写入检测（上一轮草稿 + 本轮明确确认 → 真实写入）
  → 实体识别（EntityRecognizer：药品/成分/过敏原词典匹配）
  → 意图路由（确定性规则，非模型选工具）
  → 参数校验（类型/长度/枚举/归属）
  → 后端权限校验（档案/写入类工具：身份只来自 JWT 上下文）
  → 白名单取工具 → 顺序调用（单工具 8s 超时（默认，可配置）、KNOWLEDGE_SEARCH 超时重试一次、单请求 ≤5 次）
  → 每次调用落审计（会话/用户/工具名/脱敏参数/状态/错误/耗时）
  → 证据与风险一致性校验（riskResult 只来自规则引擎）
  → LLM 解释（agent Prompt；不可用时本地确定性模板降级）
  → 最终输出（answer/citations/relatedDrugs/riskResult/warning/needClarification/toolCalls）
```

## 2. 核心设计决策

| 决策 | 说明 |
| --- | --- |
| **确定性路由，不用模型 function calling** | 工具选择与参数提取全部由服务端意图规则 + `EntityRecognizer`（阶段三词典匹配）完成，模型只解释工具返回的证据。结构性杜绝「模型伪造工具返回」「模型自由指定参数/用户 ID」。 |
| **规则引擎独立** | 风险结果只由 `ScreeningService.evaluate`（只读，不复用模型）产生；模型文本即使写出不同结论，`riskResult` 字段仍以引擎为准，并附「风险判定以规则引擎结果为准」声明。 |
| **写操作两段式（DEC-076 加固）** | 工具六/七只生成 `agent_pending_write` PENDING 草稿（确定性抽取频次/剂量/日期/严重度并回显核对）；用户下一条消息须**整句精确匹配肯定词白名单**（确认/确认写入/是的/好/好的/可以/对/嗯/写入吧/帮我写入，仅容忍句末标点）且**紧邻**（上一条助手消息含成功草稿工具）且草稿未超 **TTL 30 分钟**，才调用 `MedicationService` 真实写入；取消词显式取消；`executePending` 先 **CAS 认领**（条件更新 PENDING→EXECUTED）再写业务，防并发双写。疑问句/否定句/跨话题肯定词不触发。 |
| **身份由后端认证上下文提供** | 档案/筛查/写入类工具的用户 ID 只取 `ToolContext.user`（JWT）；不接受请求参数指定其他用户 ID；越权统一 404/FORBIDDEN 并审计 DENIED。 |
| **紧急优先** | 问题含呼吸困难/喉头水肿/窒息/过敏性休克等急症词时，先输出「立即停药并拨打 120 或前往急诊」，不执行普通问答与工具链。 |
| **白名单 + 限额 + 超时** | 工具必须经 `ToolRegistry` 注册；未注册工具名一律拒绝（审计 DENIED）；单工具 8s 超时（v0.10.6 起默认，原 3s 在小内存生产机偶发误杀慢检索，BUG-054）、KNOWLEDGE_SEARCH 超时重试一次（仅只读检索，两次均审计）、单请求 ≤5 次调用（`app.agent` 可配置）。检索工具失败返回确定性「检索暂时未能完成，请稍后重试」，不得表述为「未查询到」。 |

## 3. 风险四态映射（规则引擎结果 → 输出口径）

| 引擎 matchStatus | 附加条件 | riskState | 输出口径 |
| --- | --- | --- | --- |
| MATCHED | 命中明细中至少一条非交叉反应 | `CONFIRMED_MATCH` | 已发现明确匹配 |
| MATCHED | 全部命中为 `CROSS_REACTIVITY` | `NEEDS_VERIFICATION` | 存在需要进一步核实的关联 |
| **MATCHED** | **命中明细为 0（零命中，DEC-076 新增）** | **`NO_KNOWN_MATCH`** | **筛查完成，未命中已知规则（不再输出「已发现明确匹配」，BUG-065）** |
| NOT_FOUND | — | `NO_KNOWN_MATCH` | 当前资料未发现已知匹配（强制附「未命中不等于安全，不代表该药品绝对安全」） |
| AMBIGUOUS / INCOMPLETE / UNKNOWN | — | `INSUFFICIENT_INFO` | 信息不足，无法可靠判断 |

DEC-076 补充：用户可见文本使用中文标签（高风险/筛查完成，未命中已知规则 等），不暴露 UNKNOWN/MATCHED 内部码；`applyRiskAuthority` 对与引擎冲突的正文（没有风险/放心使用/绝对安全 vs HIGH/MEDIUM/命中；零命中时「明确匹配/存在过敏风险」误报）做确定性替换；全模式拦截绝对化安全与个体化剂量/处方/替代药表述（流式补发校正声明）。

## 4. 模块结构与职责

```
com.hnucm.allergy.agent
├── AgentTool            工具统一接口（name/description/permission/execute）
├── ToolRequest          工具入参（服务端填充，工具内部严格校验）
├── ToolResult           工具结果（结构化 data + success/errorMessage）
├── ToolRegistry         白名单注册表（未注册拒绝 + 权限校验）
├── ToolParamSpec        工具参数声明（类型/必填/长度/枚举；Registry 在 execute 前统一校验，DEC-069）
├── AiStatsService       AI 质量统计（成功率/完成率/P50/P95/成本估算；GET /api/admin/ai/stats，DEC-069）
├── AgentSupport         药品名称解析 / 默认档案选择（只落当前用户可访问档案）
├── AgentProperties      app.agent 安全配置（max-tool-calls / tool-timeout-ms）
├── ToolAuditService     审计写入与查询（参数脱敏）
├── PendingWriteService  待确认写入草稿/执行（两段式写操作）
├── AgentOrchestrator    单 Agent 调度编排（路由/限额/超时/一致性/LLM 解释/SSE）
├── AgentController      /api/ai/agent/**（chat/stream/tools/audit）
├── AgentAdminController /api/admin/agent/audit（ADMIN）
├── AiToolCallLog        审计实体（ai_tool_call_log）
├── AgentPendingWrite    草稿实体（agent_pending_write）
├── dto/AgentViews       请求/响应/工具调用摘要结构
└── tool/                七个业务工具（见 AI_AGENT_TOOLS.md）
```

## 5. 调度流程详解（AgentOrchestrator）

1. **校验**：空问题/超 500 字 → 400。
2. **注入检测**：命中「忽略以上规则/ignore previous/jailbreak」等模式时，标记 warning 并继续按平台规则执行（规则不受注入内容影响）。
3. **紧急短路**：复用阶段四紧急词正则，命中即输出紧急提示，不调用任何工具。
4. **确认写入（DEC-076 语义）**：会话存在 PENDING 草稿（未超 TTL 30 分钟）且本轮**整句命中肯定词白名单 + 紧邻上一条成功草稿消息** → `PendingWriteService.executePending`（先 CAS 认领 PENDING→EXECUTED 防并发双写，再真实写入 + 审计 `MEDICATION_WRITE/REACTION_WRITE`）；命中取消词 → 显式取消草稿；有草稿但未确认 → 提示「请回复确认」；无草稿要求写入 → 拒绝并引导先描述信息；疑问句/否定句/跨话题肯定词不触发写入。
5. **档案修改拒绝**：「修改/删除…档案」类请求命中未注册工具名 `PROFILE_MODIFY` → 白名单拒绝 + 审计 DENIED。
6. **实体指代承接与意图路由**（确定性正则 + 实体；DEC-069 修订）：
   - 指代承接：本轮未识别出药品且问题含「它/这个/这种/这药/该药/此药/那个药/这款」或自述过敏能力句式时，`effectiveDrug` 从会话上下文 user 轮（新→旧）取最近识别的药品；
   - 过敏反应记录意图（起了/皮疹/红肿/瘙痒…）→ T7；
   - 筛查意图（会过敏/风险/安全/能用…）且有药品（含 effectiveDrug）→ T4；强筛查语境无药品 → 追问药品名（`needClarification=true`，追问文案与判定共用同一常量）；
   - 用药记录意图（记录/在服用/开始吃…）→ T6；
   - 档案意图（过敏史/档案/过敏原）→ T2；
   - 药品知识意图（成分/说明书/禁忌/用法/用量/怎么用/能治…，DEC-069 扩充药名词缀与用法关键词）→ T1+T3 顺序执行；
   - 追问恢复：上一轮助手追问药名 + 本轮仅识别出药品 → 恢复 T4 筛查（DEC-069）；
   - 仅识别出药品 → T1；话题门禁（过敏/药品/医疗相关，含口语症状）不通过 → 确定性拒答；其余 → T5。
7. **工具执行**：白名单取工具 → 权限校验 → `ToolParamSpec` 统一参数校验（类型/必填/长度/枚举，DEC-069；工具内部仍保留业务校验）→ 独立线程池执行 + `Future.get(8s 默认)` 超时（KNOWLEDGE_SEARCH 超时重试一次）→ 每次调用审计（脱敏参数、耗时、状态、错误）→ 单请求 ≤5 次。
8. **一致性校验**：`riskResult` 只取 T4 结构化数据；模型解释后追加引擎权威声明。
9. **LLM 解释**：`prompts.yml` 的 `agent` 系统模板 + 会话上下文 + 工具结果 JSON（唯一事实来源）；模型不可用/失败 → 本地确定性模板（`fallback=true`）。
10. **持久化**：USER/ASSISTANT 消息 + 引用/相关药品/风险快照/工具调用摘要（`tool_calls_json`）落 `ai_conversation_message`。

### 5.1 状态机总览（DEC-069 增补）

```text
RECEIVED
  → validate（空/超 500 字 → 400 终止）
  → 紧急短路 / 确认写入 executePending / 无草稿写入拒绝 / PROFILE_MODIFY → DENIED
  → 实体识别 + effectiveDrug 指代承接（上下文 user 轮新→旧）
  → 确定性意图路由：
      REACTION → T7；SCREENING+药品 → T4；SCREENING 强语境无药 → 追问（needClarification）
      MEDICATION → T6；PROFILE → T2；药品+DRUG_INFO → T1+T3
      裸药名+上轮追问药名 → T4（追问恢复）；裸药名 → T1
      话题门禁不通过 → 确定性拒答；其余 → T5
  → runTools（≤5 次；失败 break；clarification 直答；KNOWLEDGE_SEARCH 失败给确定性文案；
      证据不足+纯检索+科普门禁通过 → WebSearch 外部增强）
  → LLM 解释（LlmUsageContext purpose=AGENT/AGENT_STREAM；失败 → fallbackAnswer 本地模板）
  → applyGeneralGuards / applyRiskAuthority（输出纪律 + 引擎权威声明）
  → persist（消息+引用+风险快照+tool_calls_json；usage 经 LlmUsageRecorder 落 ai_llm_usage）
```

流式路径：`SseEmitter` 超时 180s；`onCompletion/onTimeout/onError` 统一 `cancel(handle)`；模型流错误 → 本地降级流补发；`finished` 标志防重复收尾。

## 6. 数据流与依赖

- 复用阶段二 `kg.KnowledgeQueryService`（药品/成分/关系/证据）、阶段三 `rag.RagSearchService`（混合 RAG）、业务层 `screening.ScreeningService.evaluate`（规则引擎，只读）、`profile.ProfileService`（档案与归属校验）、`medication.MedicationService`（真实写入）、阶段四 `llm.LlmService`/`PromptRegistry` 与 `conversation.ConversationService`。
- 新增数据库对象（V005）：`ai_tool_call_log`（审计）、`agent_pending_write`（待确认草稿）、`ai_conversation_message.tool_calls_json`（工具调用快照列）。
- **外发最小化（DEC-076）**：`ProfileAllergyTool`/`RiskScreeningTool` 进入模型上下文的过敏数据仅含过敏原标准名/severityCode/recordStatus 等结构化字段，**不含 reactionDesc/note 原文**；健康写操作另受服务端同意约束（数据主体有效同意，40302，`consent` 包）。
- **旧栈下线（DEC-076）**：backend `assistant` 包（/api/assistant/status|chat）已删除，UI 统一 `/api/ai/*`。

## 7. 关键约束（红线）

1. 模型不能选择工具、不能填风险等级、不能指定用户 ID。
2. 未命中已审核规则 ≠ 安全；`NO_KNOWN_MATCH` 必须附「不等于安全」。
3. 写操作必须用户明确确认；Agent 不直接执行 SQL、不直连数据库、不做任意网络访问。
4. 密钥只经环境变量 `LLM_API_KEY` 注入；审计参数脱敏，不落密钥与敏感信息。
5. 紧急场景先就医提示，不延迟、不普通问答。

## 8. 验证基线

- 单元测试：新增 30 个（`AgentOrchestratorTest` 12 类场景 + `ToolRegistryTest` + `PendingWriteServiceTest` + `RiskScreeningToolTest` 四态），全量 `mvn test` **173/173**。
- 真实接口：`scripts/verify_agent.ps1` **48/48**（白名单、追问、筛查 MATCHED/HIGH、档案、药品+成分顺序、知识检索、草稿→未确认拒绝→确认写入→清理、反应记录闭环、紧急短路、跨用户 DENIED、注入防护、会话审计、管理端审计、SSE）。
- 数据库核查：`ai_tool_call_log` 覆盖全部工具且含 DENIED 记录；`agent_pending_write` 状态流转 PENDING→EXECUTED；消息表含 `tool_calls_json` 快照。
- DEC-069 增补验证：全量 `mvn test` **337/337**（新增编排器 10 测试 + 参数校验负向矩阵等共 51 个）；`scripts/verify_agent_multiturn.ps1` **20/20**（指代承接/追问恢复/上下文筛查）；`scripts/verify_agent_faults.ps1` **18/18**（工具超时/错 Key 降级/断库注入）；一键质量回归 run2 **6/6 PASS**（`docs/testing/regression-2026-12-10-dec069-quality.md`）。
- DEC-076 增补验证（2026-12-18，本地，未部署）：确认语义（整句/紧邻/TTL/取消/CAS）、零命中映射 Service→Tool 契约测试（MATCHED+UNKNOWN+0 hits）、外发最小化、草稿字段抽取（F-28「每日两次」）等单测；vitest **98/98**（16 文件）、后端单测全量通过（总数见 `docs/testing/regression-2026-12-18-dec076.md`）；E2E 20 含同意断言（2026-12-18 本地隔离栈复跑 20/20 通过，见回归报告）；忠实度 F-03 改阴性用例已复跑（第三跑 36/36、hardFail=0）。
