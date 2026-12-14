# AI 基础问答会话设计

> 版本：V1.0（2026-12-03）
> 阶段：AI 助手阶段四
> 迁移：`deploy/migrations/V004__ai_conversation.sql`
> 配套：`AI_LLM_SERVICE.md`、`AI_PROMPT_DESIGN.md`

## 1. 目标

为多轮药物知识问答提供会话与消息存储：

- 会话与用户身份强绑定；
- 支持新建、列表、历史消息、结束/删除；
- 多轮上下文受长度与轮数控制；
- 越权访问一律 404，不泄露会话存在性；
- 回答消息保存引用、相关药品与风险快照，便于追溯。

## 2. 数据模型

### 2.1 `ai_conversation`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| conversation_id | BIGINT PK | 会话主键 |
| user_id | BIGINT FK→sys_user | 会话所有者 |
| title | VARCHAR(120) | 取首条问题前 120 字；手动创建可指定 |
| record_status | TINYINT | 1 进行中 / 0 已结束或删除（软删除） |
| message_count | INT | 消息数冗余 |
| created_at / updated_at | DATETIME | 时间戳 |

索引：`(user_id, record_status)`、`(user_id, updated_at)`。

### 2.2 `ai_conversation_message`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| message_id | BIGINT PK | 消息主键 |
| conversation_id | BIGINT FK（ON DELETE CASCADE） | 所属会话 |
| role | VARCHAR(20) | USER / ASSISTANT |
| content | TEXT | 消息正文 |
| citations_json | JSON | 引用证据快照 |
| related_drugs_json | JSON | 相关药品快照 |
| risk_result_json | JSON | 筛查结果快照；未调用筛查为 NULL |
| warning | VARCHAR(500) | 安全提示 |
| evidence_status | VARCHAR(20) | SUFFICIENT / INSUFFICIENT |
| llm_provider / llm_model | VARCHAR | 回答提供方与模型（LOCAL_FALLBACK 时记录降级） |
| fallback | TINYINT | 1 表示模型失败降级为本地模板 |
| token_count | INT | 字符数近似（用于统计） |
| record_status | TINYINT | 1 有效 / 0 删除 |
| created_at | DATETIME | 时间戳 |

## 3. 接口

全部需要登录；归属校验在服务层强制完成。

| 接口 | 说明 |
| --- | --- |
| `POST /api/ai/conversations?title=` | 新建会话（也可在首次提问时自动创建） |
| `GET /api/ai/conversations?page=&size=` | 当前用户会话列表（按更新时间倒序） |
| `GET /api/ai/conversations/{id}/messages?page=&size=` | 历史消息（正序分页）；非所有者 404 |
| `DELETE /api/ai/conversations/{id}` | 结束/删除会话（软删除）；非所有者 404 |
| `POST /api/ai/chat`（`conversationId` 可选） | 提问；空 conversationId 自动创建会话并返回新 ID |
| `POST /api/ai/chat/stream` | SSE 流式提问，会话逻辑同上 |

## 4. 关键规则

### 4.1 归属与越权

```java
AiConversation requireOwned(Long userId, Long conversationId) {
    // conversationId 不存在 / 已结束 / 不属于该用户 → 统一 BizException(NOT_FOUND)
}
```

- 会话不存在、已结束、属于他人，三种情况返回相同的 404，不泄露存在性。
- 所有读取（列表/消息/追问/删除）都先过归属校验。

### 4.2 多轮上下文

- 取最近 **8 条**消息（`LIMIT 8`），按时间正序送入模型。
- 每条消息截断到 **400 字**，超出丢弃（历史只做背景，不做事实来源）。
- 历史中的用户/助手内容都可能包含注入指令，系统 Prompt 铁律覆盖全部轮次。

### 4.3 标题与计数

- 自动创建：标题取首条问题前 120 字。
- 手动创建：`title` 参数可选，缺省同上规则。
- 每次追加消息，`message_count+1`，`updated_at` 由数据库自动刷新（列表排序依据）。

### 4.4 快照语义

- 回答消息的 `citations_json` / `related_drugs_json` / `risk_result_json` 是生成时的快照；后续知识库更新不影响历史消息（与筛查记录快照原则一致）。
- `risk_result_json` 仅在请求携带 `profileId`+`drugId` 且调用筛查服务后写入；模型输出永远不能产生该字段。

## 5. 删除与生命周期

- `DELETE` 为软删除（`record_status=0`）：保留数据供追溯，前端不可见、不可追问。
- 不提供物理删除接口；测试数据清理由管理员通过数据库完成。

## 6. 验证记录（2026-12-03）

`scripts/verify_ai_chat.ps1` 34 项真实接口断言全部通过，其中会话相关：

- 首次提问自动创建会话并返回 `conversationId`；
- 追问沿用同一会话，历史消息 ≥4 条；
- 手动创建会话、列表可见；
- 管理员读取普通用户会话返回 404；
- 删除会话后读取返回 404；
- 测试结束后 `ai_conversation` / `ai_conversation_message` 已清空（0 行），不影响正式数据。
