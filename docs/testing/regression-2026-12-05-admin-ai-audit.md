# 回归测试记录：AI 助手身份净化 + 管理端对话审计与定期清理（v0.10.4，DEC-043）

- 日期：2026-12-05
- 版本：后端 0.10.3 → **0.10.4**（`backend/target/allergy-platform-0.10.4.jar`）；前端同仓修改
- 需求来源：用户实测反馈——① 删除用户端「通用知识 · 未审核」来源徽章与「本题无知识库证据…」提示框及 warning 内部话术，使助手符合面向普通用户的身份定位；② 管理端新增用户与 AI 对话记录页，标注检索了哪些知识，MySQL 存储并定期自动清理。
- 范围约束：无表结构变更、无新迁移（复用 ai_conversation / ai_conversation_message / ai_tool_call_log）；不改规则引擎与风险判定；不部署。

## 一、改动摘要

**用户端身份净化（红线保留）**
- `AgentOrchestrator`：删 webNote / Prepared.webSearchNote / buildWarning 中「未经平台知识库审核」「外部网页检索内容」「额度/限额/外部检索暂不可用」话术拼接。
- `AssistantView.vue`：删来源徽章与 SOURCE_LABELS；warning 经新增 `utils/warningText.js` sanitizeWarning（过滤 6 类历史旧句，含个人限额 `\d+ 次/日` 正则）。
- `EvidencePanel.vue`：删琥珀提示框与 answerSource prop。
- **保留**：基础免责、「本次未调用正式风险筛查服务…」、「知识库证据不足：未命中不等于安全。」、注入/确定性规则提示、RiskResultCard、证据列表与单条来源「未审核」小标；answerSource/evidence/审核状态照常落库供审计。

**管理端对话审计**
- 新增 `AdminConversationController`（`/api/admin/ai/conversations`、`/{id}/messages`、`/{id}/tools`、`/audit-policy`、`POST /cleanup`，安全配置限定 ADMIN）+ `AdminConversationService`（用户名模糊过滤 join、消息回读反序列化 evidence/citations/toolCalls/riskResult、recordStatus）。
- 新增前端 `views/admin/AdminConversationsView.vue`（菜单 07「对话审计」）：分页列表 + 抽屉详情（消息来源/模型/证据「检索到的知识」/工具 chips 含检索词/完整 warning）+ 手动清理（确认弹窗 + 删除计数）；路由与 5 个 API 封装。
- 新增 `AiAuditCleanupService`：`@Scheduled(cron="${app.audit.cleanup-cron:0 30 3 * * ?}")` 每日 03:30 清理三表超期数据；`app.audit.retention-days` 默认 90（clamp≥1）、`cleanup-enabled` 默认 true（环境变量 AI_AUDIT_RETENTION_DAYS / AI_AUDIT_CLEANUP_ENABLED / AI_AUDIT_CLEANUP_CRON）；`AllergyApplication` 加 `@EnableScheduling`。

## 二、真实测试结果

| 项 | 结果 | 说明 |
| --- | --- | --- |
| 后端 `mvn -q test` | **233/233** | 基线 220 + AiAuditCleanupServiceTest 5 + AdminConversationServiceTest 5 + AdminConversationAccessControlTest 3；AgentOrchestratorTest 4 处 warning 断言改 doesNotContain |
| 前端 `npx vitest run` | **48/48**（9 文件） | 基线 43 + warningText.test.js 5；EvidencePanel 两用例改断言不渲染 |
| 前端 `npm run build` | 通过 | 仅既有大包提示与 ConfirmCard 既有 warn |
| 打包 | 通过 | `mvn -q -DskipTests package` → `allergy-platform-0.10.4.jar`（2026-12-05 20:24） |
| 真实接口 `scripts/verify_admin_ai_audit.ps1`（8081） | **33/33 PASS** | 明细见下 |

### 真实接口断言明细（8081，0.10.4 jar，user / admin 真实账号）

1. 管理员与普通用户登录成功（2 项）。
2. `GET /audit-policy`：200，retentionDays=90、cleanupEnabled=true（3 项）。
3. 权限边界：未登录访问 `/api/admin/ai/conversations` **401**；普通用户访问审计 **403**；普通用户 `POST /cleanup` **403**（3 项）。
4. 用户科普提问「芒果有哪些过敏原」：200，answerSource=EXTERNAL_AUGMENTED（会话 392）；warning 不含「未经平台知识库审核/外部网页检索/额度/外部检索暂不可用/过于频繁」，保留「不构成诊断」与「未命中不等于安全」；正文无内部话术且切题（7 项）。
5. 管理端会话列表：username=user 过滤生效、items 携带 username、新会话在列（3 项）。
6. 消息回读：ASSISTANT 消息 answerSource/warning 与实时回答逐字一致、证据条数一致（检索了哪些知识）、工具摘要条数一致、携带 recordStatus（6 项）。
7. 工具审计：KNOWLEDGE_SEARCH 参数 `question`=「芒果有哪些过敏原」留痕；WEB_SEARCH 两条（BING_HTML FAILED 相关性过滤留痕 → BOCHA SUCCESS）（3 项）。
8. 手动清理：200，retentionDays=90、cutoff=2026-09-06T20:28（90 天前）、三表删除 **0 条**；清理后近期消息与会话计数不变（5 项）。
9. 测试会话软删除成功（1 项）。

首轮运行 32/33：唯一 FAIL 为脚本断言取 `params.query`，而 KNOWLEDGE_SEARCH 审计参数字段实为 `question`（DB 记录取证）；同步发现前端 `AdminConversationsView.vue` toolQuery 解析漏 question 会退化显示原始 JSON，两处修正后复跑 **33/33**。后端无缺陷。

## 三、数据与环境清理

- 测试会话 391、392 已通过 `DELETE /api/ai/conversations/{id}` 软删除（用户历史不可见；审计按设计保留至超期清理）。
- 手动清理仅删除 90 天前数据，本次删 0 条，未触碰任何近期真实数据。
- 8081 验证进程核对命令行（`-jar target/allergy-platform-0.10.4.jar --server.port=8081`）后停止；验证时 8080 / 5173 均无监听（IDE 后端与前端 dev 已被用户停止），未触碰 IDE。

## 四、已知限制与未覆盖项

1. 定时清理 cron（每日 03:30）的真实触发未等到时点验证；清理逻辑本身经单测（5 例）与手动清理接口真实覆盖。
2. 管理端「对话审计」页未做浏览器人工实测（接口层 33 项已全量验证；前端经 vitest + build）。
3. 历史旧消息 warning 的净化依赖前端 sanitizeWarning 固定整句过滤，DB 原文按审计要求保留；若未来出现新话术变体需扩充过滤词表。
4. 0.10.4 未提交 Git、未部署（生产仍 0.8.0）；IDE 8080 需 Rebuild 后重启加载 0.10.4。

## 五、复现与验证方式

```powershell
# 后端单测（mvn 不在 PATH，用 IDEA 内置 Maven）
$env:JAVA_HOME="C:\Users\tom\.jdks\ms-17.0.19"; $env:Path="$env:JAVA_HOME\bin;$env:Path"
cd backend
& "D:\java\ide\IntelliJ IDEA 2026.2.1\plugins\maven-plugin\lib\maven3\bin\mvn.cmd" -q test

# 前端
cd frontend; npx vitest run; npm run build

# 真实接口（先启动 8081）
powershell -NoProfile -File backend\.run\start-8081.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\verify_admin_ai_audit.ps1
```
