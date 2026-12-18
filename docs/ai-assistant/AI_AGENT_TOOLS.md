# AI Agent 工具清单与调用契约（阶段五交付文档）

> 版本：V1.2（2026-12-18，DEC-076 增补外发最小化/零命中映射/草稿字段抽取/确认语义；V1.1 2026-12-10 DEC-069）
> 对应代码：`backend/src/main/java/com/hnucm/allergy/agent/tool/*.java`
> 白名单入口：`GET /api/ai/agent/tools`

## 1. 白名单工具总览

| # | 工具名 | 用途 | 输入 | 输出 | 复用的现有服务 |
| --- | --- | --- | --- | --- | --- |
| 一 | `DRUG_LOOKUP` | 药品查询 | 药品名称/ID | 基本信息、通用名/商品名、成分、说明书、数据来源 | `kg.KnowledgeQueryService.getDrug` + `listDrugIngredients` |
| 二 | `PROFILE_ALLERGY` | 个人过敏档案查询 | 档案 ID（可选） | 当前用户过敏原、反应记录、已确认过敏史 | `profile.ProfileService.get/listAllergies` |
| 三 | `INGREDIENT_LOOKUP` | 药物成分查询 | 药品名称/ID | 成分列表、成分关联关系（仅 APPROVED）、来源与审核状态 | `kg.KnowledgeQueryService.listDrugIngredients/listIngredientRelations` |
| 四 | `RISK_SCREENING` | 过敏风险筛查 | 药品标识 + 当前用户身份 | 风险状态（四态）、命中成分/过敏原、匹配规则、证据来源、未知信息、下一步建议 | `screening.ScreeningService.evaluate`（只读规则引擎） |
| 五 | `KNOWLEDGE_SEARCH` | 知识库检索 | 用户问题 | 相关文档、专业知识片段、来源、审核状态、置信度 | `rag.RagSearchService.search` |
| 六 | `MEDICATION_DRAFT` | 用药记录整理 | 药品名等口述信息 | **待确认草稿**（不直接写入） | 确认后经 `medication.MedicationService.createMedication` |
| 七 | `REACTION_DRAFT` | 过敏反应记录整理 | 症状描述等 | **待确认草稿**（不直接写入） | 确认后经 `medication.MedicationService.createReaction` |

白名单外工具（如档案修改 `PROFILE_MODIFY`）一律拒绝并审计 `DENIED`。

## 2. 统一契约

- 接口：`ToolResult execute(ToolRequest request, AgentTool.ToolContext context)`；`ToolContext` 只含 `AuthUser user`（来自 JWT）与 `conversationId`。
- 结果：`ToolResult(toolName, success, data(Map), errorMessage)`；失败时 `data` 为空，`errorMessage` 给出可追问的原因。
- 调用链：`AgentOrchestrator` → `ToolRegistry.call`（白名单 + 权限校验）→ 工具实现；每次调用经 `ToolAuditService` 审计。
- 执行保护：单工具 `Future.get(8s 默认)` 超时（`app.agent.tool-timeout-ms`，v0.10.6 起 3s→8s，`AGENT_TOOL_TIMEOUT_MS` 可配）、KNOWLEDGE_SEARCH 超时重试一次（仅只读检索，两次尝试均审计）、单请求最多 5 次调用（`app.agent.max-tool-calls`）。
- 统一参数校验（DEC-069）：每个工具经 `paramSpecs()` 声明 `ToolParamSpec`（名称/类型 STRING|LONG/必填/最大长度/枚举值）；`ToolRegistry` 在权限校验之后、`execute` 之前统一校验，非法参数直接失败并审计；空 schema 保持原行为（向后兼容）；当前 7 个工具均已声明。

## 3. 各工具输入/输出明细

### 3.1 DRUG_LOOKUP（工具一）

- 入参：`drugId`（Long，可选）或 `drugName`（String，可选）；二者皆无时从问题文本经 `EntityRecognizer` 识别。
- 输出 data：
  - `drugId`、`genericName`、`brandName`、`dosageForm`、`strength`、`manufacturer`、`approvalNo`、`labelVersion`；
  - `ingredients[]`（ingredientId/standardName/ingredientType/description）；
  - `instructions[]`（sectionTitle/content ≤200 字/reviewStatus/formal）；
  - `sources[]`（sourceName/sourceType/verifiedStatus/formal）。
- 失败口径：「知识库中未找到该药品，请核对药品名称或提供药品 ID」（触发追问）。

### 3.2 PROFILE_ALLERGY（工具二）

- 入参：`profileId`（可选；缺省取用户默认档案，其次第一个 OWNER 档案，再其次第一个可访问档案）。
- **安全红线**：用户 ID 只来自 `ToolContext.user.userId()`；不接受任何参数指定其他用户 ID；显式 `profileId` 经 `ProfileService.get` 校验归属，越权抛 FORBIDDEN/NOT_FOUND → 审计 DENIED。
- 输出 data：`profileId`、`profileName`、`relationToOwner`、`allergies[]`（allergenName/severityCode/recordStatus/sourceType/confirmedDate 等结构化字段；**DEC-076 外发最小化：不再包含 reactionDesc/note 原文**）、`identityNote`（身份来源声明）。

### 3.3 INGREDIENT_LOOKUP（工具三）

- 入参：`drugId`/`drugName`。
- 输出 data：`drugId`、`drugName`、`ingredients[]`（含 `categories[]`、`allergenRelations[]`：relationId/allergenName/matchType/riskLevel/matchBasis/reviewStatus/sourceName）。
- 说明：仅返回 `reviewStatus=APPROVED` 的关系，并附「未审核关系不作为正式结论」。

### 3.4 RISK_SCREENING（工具四）

- 入参：`profileId`（可选）、`drugId`/`drugName`。
- 执行：解析档案（归属校验）→ 解析药品 → `ScreeningService.evaluate(userId, profileId, drugId, null)`（只读，不落库）→ 四态映射。**DEC-076：零命中（MATCHED+0 HIT）映射 NO_KNOWN_MATCH，不再输出「已发现明确匹配」**；过敏数据外发仅结构化字段（不含 reactionDesc/note 原文）；用户可见文本用中文风险标签，不暴露内部码。契约测试覆盖 MATCHED+UNKNOWN+0 hits。
- 输出 data：
  - `profileId/profileName/drugId/drugName`；
  - `engineMatchStatus/riskLevel/matchedCount/resultSummary`（引擎原始结论）；
  - `riskState`/`riskStateText`（四态映射，见架构文档第 3 节）；
  - `hits[]`（ingredientName/allergenName/allergyRecord/matchType/matchBasis/sourceTitle/reason）；
  - `unknownInfo`（未列出成分/关系不在已审核规则内）、`nextStep`（下一步处理建议）、`engineOnly`（「风险结论由规则引擎产生，AI 解释不得改写」）。

### 3.5 KNOWLEDGE_SEARCH（工具五）

- 入参：`question`。
- 输出 data：`documents[]`（title/sourceName/sourceType/reviewStatus/formal/snippet ≤200 字）、`relations[]`（path/matchType/riskLevel/reviewStatus/formal）、`confidenceLevel`、`insufficientEvidence`、`conflictNotes`。

### 3.6 MEDICATION_DRAFT（工具六）

- 入参：`profileId`（可选）、`drugId`（可选）、`drugName`、`doseDesc/frequencyDesc/startDate/endDate/medicationStatus/note`（可选）。**DEC-076：编排器确定性抽取频次（每日X次等）/剂量（每次X片/mg等）/日期（ISO 或 昨天/今天/前天）**，不再丢字段。
- 输出 data：`pendingId`、`profileId`、`drugName`、`status=PENDING`、`confirmRequired=true`、`message`（**回显抽取到的完整字段供核对** +「回复『确认』才会写入档案」）。
- **不会**直接调用写入接口；同会话旧 PENDING 草稿自动 CANCELLED；草稿 **TTL 30 分钟**（DEC-076）。

### 3.7 REACTION_DRAFT（工具七）

- 入参：`profileId`（可选）、`medicationId`（可选）、`drugName`（可选）、`symptomDesc`（必填）、`severityCode/occurredAt/outcomeDesc/reportSource/note`（可选）。**DEC-076：确定性抽取日期（ISO 或 昨天/今天/前天）与严重度（轻度/中度/重度→LOW/MEDIUM/HIGH）**。
- 输出 data：同 3.6 结构（`symptomDesc` 代替 `drugName`；message 回显字段供核对）。

## 4. 待确认写入流程（工具六/七 → 真实写入）

```
用户口述 → MEDICATION_DRAFT/REACTION_DRAFT → agent_pending_write(PENDING，字段回显)
→ 用户下一条消息整句命中肯定词白名单（确认/确认写入/是的/好/好的/可以/对/嗯/写入吧/帮我写入，仅容忍句末标点）
   且紧邻（上一条助手消息含成功草稿工具）且未超 TTL 30 分钟
→ PendingWriteService.executePending：先 CAS 认领（条件更新 PENDING→EXECUTED，防并发双写）→ 校验归属
→ MedicationService.createMedication/createReaction（真实写入）
→ 草稿置 EXECUTED + executedAt；审计 MEDICATION_WRITE/REACTION_WRITE
```

- 取消词（取消/不记录/别写入/不要写入/先不记录/放弃）→ 显式取消草稿（DEC-076）。
- 疑问句/否定句/跨话题肯定词（子串含「确认/好」但非整句白名单）→ 不触发写入（DEC-076）。
- 未确认（如「直接写入」）→ 拒绝并要求「请回复『确认』」。
- 无草稿要求写入（如「帮我写入」）→ 拒绝：「当前没有待确认的写入草稿」。
- 写入失败（越权/参数非法）→ `executePending` 为 @Transactional，业务异常回滚 CAS 认领（草稿回到 PENDING），可纠正后重试；并发/重复确认时 CAS 认领失败直接拒绝「未重复写入」。

## 5. 调用限额与异常处理

| 场景 | 行为 |
| --- | --- |
| 工具未注册 | `ToolRegistry` 抛 FORBIDDEN「工具未注册或不在白名单内」→ 审计 DENIED |
| 单工具超过超时预算（默认 8s） | `TimeoutException` → 审计 FAILED「工具调用超时」；KNOWLEDGE_SEARCH 重试一次，仍失败 → 确定性「知识库检索暂时未能完成…请稍后重试」（不得表述为「未查询到」，BUG-054）；其余工具追问或降级 |
| 工具抛 FORBIDDEN/NOT_FOUND | 审计 DENIED；属档案/药品/症状类错误时触发追问 |
| 其他运行时异常 | 审计 FAILED，回答降级为本地模板，不影响主流程 |
| 单请求工具数 >5 | 忽略后续工具并记录日志（防恶意循环） |

## 6. 验证

- 白名单数量与名称：`GET /api/ai/agent/tools` 返回 7 个工具（真实接口已断言）。
- 各工具成功/失败/越权路径：单元测试（`AgentOrchestratorTest`、`RiskScreeningToolTest` 等）与 `scripts/verify_agent.ps1` 48/48 断言覆盖。
- DEC-069 增补：全量 `mvn test` **337/337**；参数校验负向矩阵 `ToolRegistryParamValidationTest` / `ToolParamSchemaDeclarationTest`；多轮上下文 `scripts/verify_agent_multiturn.ps1` **20/20**、异常注入 `scripts/verify_agent_faults.ps1` **18/18**（工具超时/错 Key 降级/断库）。
- DEC-076 增补（2026-12-18，本地）：确认语义（整句/紧邻/TTL/取消/CAS）单测、Service→Tool 零命中契约测试（MATCHED+UNKNOWN+0 hits）、外发最小化断言、草稿字段抽取（faithfulness F-28 mustContain「每日两次」）；vitest **98/98**（16 文件）、后端单测全量通过（总数见 `docs/testing/regression-2026-12-18-dec076.md`）。
