# 回归测试记录：芒果问答退化修复（DEC-056，BUG-054/055，0.10.6）

日期：2026-12-07
范围：后端 Agent 工具超时与失败话术、SSE 安全配置、生产部署配置；前端零改动。
结论：**全部通过**。生产=本地=**0.10.6**，无表结构变更，用户数据未触碰（用户会话 31/32 保留）。

## 1. 问题与复现步骤

**现象（用户截图 16:32）**：公网 AI 助手问「芒果有什么过敏原」，回答「未查询到芒果过敏原的相关信息…」；本地同题此前可正常返回知识库科普（DEC-044 起芒果走 KNOWLEDGE_BASE）。

**复现步骤**：
1. 公网登录 `http(s)://101.37.241.65/yaoanjian/`，进入 AI 助手。
2. 提问「芒果有什么过敏原」。
3. 当该次 KNOWLEDGE_SEARCH 命中偶发慢查询（>3s）时，工具被超时判 FAILED，回答退化为「未查询到」。非必现：取决于服务器瞬时负载。

**取证（真实执行，非推测）**：
- admin 审计接口 `/api/admin/ai/conversations`（分页字段 items）回读：会话 31（16:32:37）KNOWLEDGE_SEARCH **FAILED「工具调用超时（>3000ms）」durationMs=3485**；会话 32（16:35）同题 **SUCCESS 710ms**。
- DB 探针（mysql 客户端带 `--default-character-set=utf8mb4`）：芒果相关文档 doc160（芒果/漆树科交叉反应）、doc168（口腔过敏综合征）均 **APPROVED**、6 分段；全库 **120 文档 / 1245 分段 / no_embedding=0**。数据与部署本身正常。
- 生产日志 16:32:39：SSE 完成后 ASYNC dispatch 抛 AccessDenied ERROR（响应已提交，用户回答不受影响）→ BUG-055。

## 2. 根因

1. **BUG-054（P1）**：`VectorRetriever` 每次查询全量拉取 1245 分段的 embedding_json（向量解析有缓存、DB 读取没有），生产 2vCPU/1.8G 共享机器（共存 MiShop/TCM）偶发 >3s；单工具超时 3s 误杀慢检索。工具 FAILED 后 `isInsufficient` 只认「成功但证据不足」，不走通用知识兜底；LLM 按提示词把「执行失败」表述成「未查询到」，误导用户以为平台无数据。
2. **BUG-055（P3）**：SSE 异步完成的 ASYNC dispatch 不携带 JWT，`SecurityConfig` 未放行 ASYNC → 响应已提交后抛 AccessDenied，产生 ERROR 日志噪音。

## 3. 修复内容（0.10.5 → 0.10.6）

| 文件 | 改动 |
| --- | --- |
| `backend/.../agent/AgentOrchestrator.java` | `callTool` 拆 wrapper + `callToolOnce`；仅 KNOWLEDGE_SEARCH 超时重试一次（写入类不重试防重复草稿，两次尝试均完整审计）；`CallOutcome` 加 `timedOut`；`runTools` 新增检索失败分支 → `Prepared.direct` 确定性文案「知识库检索暂时未能完成（服务繁忙或超时），本次没有获得检索结果，请稍后重试。这不代表平台没有相关资料，也不能据此判断安全与否。」（answerSource=RULE_ENGINE、fallback=true） |
| `backend/.../security/SecurityConfig.java` | `.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()`（鉴权已在原始 REQUEST 完成） |
| `backend/src/main/resources/application.yml` | `tool-timeout-ms` 默认 3000→**8000**（`${AGENT_TOOL_TIMEOUT_MS:8000}`） |
| `backend/pom.xml` | 0.10.6 |
| `deploy/docker-compose.prod.yml` | backend environment 加 `AGENT_TOOL_TIMEOUT_MS: ${AGENT_TOOL_TIMEOUT_MS:-8000}` |
| `deploy/.env.example` | 同名变量与说明 |
| `backend/.../agent/AgentOrchestratorTest.java` | `toolFailureIsHandledGracefully` 强化（断言含「请稍后重试」不含「未查询到」）；新增 `knowledgeSearchTimeoutRetriesOnceAndSucceeds`、`knowledgeSearchDoubleTimeoutNeverClaimsNoData`（`orchestratorWithTimeout(100)`，首次 sleep 400ms 触发超时） |

医疗红线不变：规则引擎仍是风险结果唯一权威；失败文案明确「不能据此判断安全与否」；不虚构数据。

## 4. 回归结果（全部真实执行）

| 项目 | 结果 | 说明 |
| --- | --- | --- |
| `mvn test` | **249/249** | 43 类 0 失败（基线 247 + 2 超时用例），日志 `backend/.run/dec056-mvn-test.log` |
| 生产部署 | PASS | jar 62,976,894B scp 上传，`deploy.sh up` 自动预备份后重建；backend/frontend 容器 **0.10.6 healthy**，mysql 未动；容器 `printenv AGENT_TOOL_TIMEOUT_MS`=**8000** |
| 芒果 API 探针（`backend/.run/probe_mango.mjs`） | PASS | KNOWLEDGE_BASE、**3 证据**、完整芒果回答（会话 33 已清理） |
| 芒果 SSE 探针（`backend/.run/probe_mango_sse.mjs`） | PASS | 按 ai.js 协议解析 meta/delta/done；KNOWLEDGE_SEARCH **140ms**、**164 deltas**（会话 34 已清理） |
| 公网上线检查（`scripts/verify_prod_0105.mjs`） | **21/21** | 含登录/权限边界/科普/筛查/外部增强/SSE/静态资源实拉（会话 35–37 已清理） |
| 浏览器全链路（`backend/.run/browser_test3.mjs`） | **9/9** | Playwright+Chrome 无头，problems=0 |
| 芒果 UI 实测（`backend/.run/browser_mango.mjs`） | **4/4** | 真实登录提问，等 `.msg__caret` 消失后断言回答与证据（会话 40 已清理；首轮 FAIL 为探针选择器错误，修正后全过，非产品缺陷） |
| vitest | **62/62** | 前端零改动，沿用 DEC-055 基线复跑确认 |
| 生产日志 | PASS | 部署后近 10min AccessDenied/ERROR **0** 条（BUG-055 修复生效） |

数据保护：仅清理本轮测试会话（33–37、40），**用户会话 31/32 保留**；无表结构变更、无用户数据写入。

## 5. 已知限制与尚存风险

1. `VectorRetriever` 每查询全量 DB 读取**未重构**：本轮以超时放宽（8s）+ 只读重试一次兜底，极端负载下仍可能两次都超时（此时返回诚实的「检索暂时未能完成」而非假性「未查询到」）。根治建议与语义 Embedding 接入一并处理（向量常驻缓存或独立索引服务）。
2. 超时重试使用例以 100ms 人工超时构造，生产 3485ms 级别的真实慢查询窗口无法按需复现；部署后芒果实测 140ms 属热缓存路径。
3. 承接限制不变：自签名 IP 证书（无域名）、备份同盘、DeepSeek Key 复用开发、本地哈希嵌入待语义 Key。
4. ASYNC/ERROR dispatch 放行的前提是鉴权在原始 REQUEST 已完成（本项目 JWT 过滤器如此实现）；若未来引入新的 dispatch 入口需重新评审。

## 6. 关联文档

- `docs/project-management/BUG_TRACKER.md`（BUG-054/055 + 变更记录 DEC-056）
- `docs/project-management/DEVELOPMENT_LOG.md`（DEC-056）
- `docs/project-management/CURRENT_CONTEXT.md` / `PROJECT_PROGRESS.md`
- `docs/ai-assistant/AI_AGENT_ARCHITECTURE.md` / `AI_AGENT_SECURITY.md` / `AI_AGENT_TOOLS.md` / `AI_ASSISTANT_HANDOVER.md`（超时表述同步 8s+重试）
