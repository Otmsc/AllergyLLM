# 接口说明

## 1. 通用约定

- 基础路径：`/api`（生产环境前端部署在子路径时，由 Nginx 统一转发 `/yaoanjian/api`）。
- 数据格式：JSON（上传接口为 `multipart/form-data`，导出接口返回 CSV 或文件流）。
- 鉴权：除登录、注册、健康检查与法务页面外，均需请求头 `Authorization: Bearer <token>`。
- 角色：`/api/admin/**` 仅 `ADMIN` 角色可访问；其余用户接口需登录，并按档案权限（所有者 / 可编辑照护者 / 只读亲属）校验。
- 交互式文档：开发环境启用 Swagger UI（`/swagger-ui.html`），生产环境关闭。

### 统一响应体

```json
{ "code": 0, "message": "ok", "data": { } }
```

`code = 0` 表示成功；失败时 `code` 为业务错误码，同时返回对应的 HTTP 状态码。

### 错误码

| 错误码 | HTTP | 含义 |
| --- | --- | --- |
| 40001 | 400 | 请求参数不合法 |
| 40101 | 401 | 未登录或登录已失效 |
| 40301 | 403 | 无权访问该资源 |
| 40302 | 403 | 需先完成敏感个人信息处理同意 |
| 40401 | 404 | 资源不存在 |
| 40901 | 409 | 数据冲突 |
| 42901 | 429 | 请求过于频繁（被限流或登录失败锁定） |
| 50001 | 500 | 系统内部错误 |

## 2. 接口分组

### 2.1 账号与同意

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/auth/register` | 注册 |
| POST | `/api/auth/login` | 登录，返回访问令牌与用户信息 |
| GET | `/api/users/me` | 当前用户信息 |
| GET | `/api/users/me/export` | 导出本人数据 |
| DELETE | `/api/users/me` | 注销账号（健康数据删除、账号停用） |
| GET | `/api/users/me/consent` | 查询同意状态与历史 |
| POST | `/api/users/me/consent` | 提交敏感个人信息处理同意 |
| POST | `/api/users/me/consent/withdraw` | 撤回同意 |

健康数据写操作（建档、过敏记录、用药记录等）要求当前有效同意，否则返回 `40302`。

### 2.2 档案与过敏记录

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET / POST | `/api/profiles` | 档案列表 / 新建档案 |
| GET / PUT / DELETE | `/api/profiles/{profileId}` | 档案详情 / 修改 / 删除 |
| GET / POST | `/api/profiles/{profileId}/allergies` | 过敏记录列表 / 新增 |
| PUT / DELETE | `/api/profiles/{profileId}/allergies/{allergyId}` | 修改 / 删除过敏记录 |
| GET / POST | `/api/profiles/{profileId}/reactions` | 反应日志列表 / 新增 |
| PUT / DELETE | `/api/profiles/{profileId}/reactions/{reactionId}` | 修改 / 删除反应日志 |
| GET | `/api/allergens` | 过敏原字典 |

过敏记录状态：`CONFIRMED`（已确认）、`SUSPECTED`（疑似）、`RULED_OUT`（已排除）。

### 2.3 药品、筛查与知识图谱

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/drugs` | 药品搜索（通用名 / 商品名 / 别名） |
| GET | `/api/drugs/registry` | 本地药库目录（有效且带图药品） |
| GET | `/api/drugs/{drugId}` | 药品详情（成分、辅料、说明书要点、来源） |
| POST | `/api/drugs/recognize` | 上传药盒照片识别候选药品 |
| POST | `/api/drugs/recognize/{jobId}/confirm` | 确认候选药品 |
| GET | `/api/drugs/recognize/history` | 最近识别记录 |
| POST | `/api/screenings` | 发起成分级风险筛查 |
| GET | `/api/screenings` / `/{screeningId}` | 筛查列表 / 详情 |
| GET | `/api/screenings/{screeningId}/evidence` | 筛查证据链 |
| GET / POST | `/api/screenings/{screeningId}/advice` | 筛查结果的 AI 解释 |
| POST | `/api/symptom-analysis` | 过敏症状分析（紧急关键词优先提示就医） |
| GET | `/api/knowledge/graph` | 知识图谱子图 |
| GET | `/api/knowledge/drugs/{drugId}` | 药品关联图谱 |
| GET | `/api/knowledge/ingredients/{ingredientId}/allergens` | 成分关联规则与过敏原 |
| GET | `/api/knowledge/relations/{relationId}` | 规则详情与来源证据 |

### 2.4 用药记录、计划与家庭照护

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET / POST | `/api/profiles/{profileId}/medications` | 用药记录列表 / 新增 |
| PUT / DELETE | `/api/profiles/{profileId}/medications/{medicationId}` | 修改 / 删除 |
| GET / POST | `/api/profiles/{profileId}/medication-plans` | 用药计划列表 / 新建 |
| PUT / DELETE | `/api/profiles/{profileId}/medication-plans/{planId}` | 修改 / 删除计划 |
| PUT | `/api/profiles/{profileId}/medication-plans/{planId}/status` | 启用 / 停用计划 |
| GET | `/api/profiles/{profileId}/medication-plans/today` | 今日待办 |
| POST / DELETE | `/api/profiles/{profileId}/medication-plans/{planId}/logs` | 打卡 / 撤销打卡 |
| GET | `/api/profiles/{profileId}/medication-plans/adherence` | 依从性统计 |
| GET | `/api/profiles/{profileId}/medication-plans/reminder-schedule` | 未来 7 天提醒排期 |
| PUT | `/api/profiles/{profileId}/medication-plans/{planId}/reminder-preference` | 提醒偏好 |
| GET | `/api/profiles/{profileId}/medication-plans/reminders.ics` | 导出日历提醒 |
| GET | `/api/profiles/{profileId}/follow-up-summary` | 复诊摘要 |
| POST | `/api/family/invite` | 生成家属邀请令牌 |
| POST | `/api/family/accept` | 接受邀请 |
| GET | `/api/family/members` | 共享成员与权限列表 |
| PUT | `/api/family/members/{accessId}/permission` | 调整权限 |
| PUT | `/api/family/members/{accessId}/remark` | 设置备注 |
| PUT | `/api/family/members/{accessId}/expiry` | 调整授权有效期 |
| DELETE | `/api/family/members/{accessId}` | 撤销授权 |
| GET | `/api/family/activity` | 照护动态（分页） |

### 2.5 AI 助手

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/ai/status` | AI 能力状态（模型、检索、联网是否可用） |
| POST | `/api/ai/chat` | 同步问答 |
| POST | `/api/ai/chat/stream` | 流式问答（SSE） |
| POST | `/api/ai/agent/chat` | Agent 同步问答 |
| POST | `/api/ai/agent/chat/stream` | Agent 流式问答（SSE，默认入口） |
| GET | `/api/ai/agent/tools` | 可用工具列表 |
| GET | `/api/ai/agent/audit` | 工具调用审计 |
| POST / GET | `/api/ai/conversations` | 新建 / 列出会话 |
| GET / DELETE | `/api/ai/conversations/{conversationId}/messages` | 会话消息 / 删除会话 |
| POST | `/api/rag/search` | 知识库检索（调试用） |
| GET | `/api/rag/status` | 检索状态 |

#### 流式接口（SSE）

`POST /api/ai/agent/chat/stream` 返回 `text/event-stream`，事件名如下：

| 事件 | 数据 | 说明 |
| --- | --- | --- |
| `meta` | 会话 ID、模型状态、检索来源等 | 首个事件 |
| `reasoning` | `{ "text": "..." }` | 模型思考过程（服务端启用思考模式且模型支持时推送） |
| `delta` | `{ "text": "..." }` | 正文增量 |
| `error` | `{ "message": "..." }` | 流式调用异常提示（已降级时仍可能继续输出） |
| `done` | 最终消息视图 | 结束事件，含消息 ID、风险卡片、来源与会话信息 |

需要高风险写操作确认时，`done` 中返回待确认操作与确认令牌；用户回复整句确认后由 Agent 执行并落库。

### 2.6 管理端

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/admin/stats` | 总览统计 |
| GET | `/api/admin/users` | 用户列表 |
| PUT | `/api/admin/users/{userId}/status` | 启用 / 停用用户 |
| PUT | `/api/admin/users/{userId}/password` | 重置用户密码 |
| GET | `/api/admin/medications` | 用药记录查询（可按用户过滤） |
| GET / POST / PUT | `/api/admin/drugs` | 药品列表（`scope=LOCAL/ALL`）/ 新增 / 修改 |
| GET / POST / DELETE | `/api/admin/drugs/{drugId}/ingredients` | 药品成分关联 |
| GET / POST / PUT / DELETE | `/api/admin/drugs/{drugId}/sources` | 药品来源关联 |
| GET | `/api/admin/knowledge/external/preview` | 外部候选药品预览 |
| POST | `/api/admin/knowledge/external/import` | 导入外部候选药品 |
| GET / POST / PUT | `/api/admin/ingredients`、`/api/admin/allergens` | 成分、过敏原维护 |
| GET / POST / PUT / DELETE | `/api/admin/ingredients/{id}/sources` | 成分来源关联 |
| GET / POST | `/api/admin/rules` | 规则列表 / 新建 |
| PUT | `/api/admin/rules/{relationId}/review` | 审核规则 |
| PUT | `/api/admin/rules/{relationId}/evidence` | 补充规则原文摘录 |
| GET / POST | `/api/admin/rules/{relationId}/ai-pre-review` | AI 预审结果 / 重试 |
| POST | `/api/admin/rules/ai-pre-review/batch` | 批量预审 |
| GET / POST | `/api/admin/rules/{relationId}/history`、`/revert` | 规则历史 / 回滚（重置为待审核） |
| GET / POST / PUT / DELETE | `/api/admin/sources` | 知识来源维护 |
| GET | `/api/admin/governance/overview` | 知识治理总览 |
| GET | `/api/admin/governance/uncovered-ingredients` | 未覆盖成分 |
| GET | `/api/admin/governance/source-links` | 来源核验看板 |
| GET | `/api/admin/governance/image-issues` | 药品图片完整性 |
| GET | `/api/admin/governance/audit-logs` | 审计日志检索 / CSV 导出 |
| GET | `/api/admin/ai/conversations`、`/{id}/messages`、`/{id}/tools` | 对话审计 |
| GET | `/api/admin/ai/stats`、`/audit-policy` | AI 质量统计 / 保留策略 |
| POST | `/api/admin/ai/cleanup` | 清理过期审计数据 |
| GET | `/api/admin/agent/audit` | Agent 工具审计 |
| POST / GET / PUT / DELETE | `/api/admin/rag/documents`、`/sources`、`/review`、`/seed`、`/reindex` | 知识库文档管理与重建索引 |
| POST / GET | `/api/admin/knowledge/import`、`/batches`、`/{id}/retry`、`/{id}/errors.csv` | 批量导入与错误明细 |

### 2.7 健康检查与运维

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/health` | 轻量健康探测（无需鉴权，供部署与前端启动等待使用） |
| GET | `/actuator/health` | Actuator 健康检查（默认仅暴露 health） |

## 3. 限流与安全头

- 登录 20 次/分/IP、注册 5 次/时/IP、AI 调用 60 次/分/IP 且 100 次/日/用户；登录失败 5 次锁定 15 分钟，超限返回 `42901`。
- 生产环境由 Nginx 统一附加安全响应头（内容安全策略、点击劫持防护、引用来源策略等），`/api` 不缓存。
