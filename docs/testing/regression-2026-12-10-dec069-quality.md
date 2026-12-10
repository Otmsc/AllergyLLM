# DEC-069 质量回归测试记录（四阶段优化·阶段一/二/四统计）

> 日期：2026-12-10
> 被测版本：后端 0.11.0（run1 基线）→ **0.11.1**（run2 修复后）；前端 vitest 82/82
> 环境：隔离测试栈（MySQL 3307 / 后端 8082 / 前端 5174），documents=120、chunks=1245；生产 101.37.241.65 零接触
> runner：`scripts/run_quality_regression.ps1`（强制 :8082 守卫，8 个 -Skip 开关）
> 汇总证据：`docs/ai-assistant/test-data/quality_regression_summary_run1.json`（16:26:02）/ `_run2.json`（16:48:28，= `quality_regression_summary.json`）
> 关联：DEC-069（`DEVELOPMENT_LOG.md`）、`AI_RAG_EVALUATION_V3.md`、BUG-061/062/063

## 1. 范围与总结论

本轮实施四阶段计划的阶段一（RAG 评估补齐）、阶段二（Agent 工程）、阶段四统计部分（token/延迟/成功率/成本估算）。按 TDD 修复 run1 暴露的编排器缺陷与测试基建缺陷，**run2 全量 6/6 PASS，mvn 337/337，P0=0**。rag-v2/v3 阈值失败为冻结已知限制（见 §4），如实列为未通过，不宣称 RAG 全绿。本轮**未提交 git、未部署**。

## 2. run1 → run2 总览

| 步骤 | run1（0.11.0，10 步） | run2（0.11.1，6 步 + 4 跳过） |
| --- | --- | --- |
| backend-unit-tests | PASS 81.6s（327/327） | **PASS 80.6s（337/337）** |
| frontend-vitest | PASS 19.1s（82/82） | 跳过（前端代码 run1 后未改） |
| rag-v1 | PASS 40.3s（20/20 混合） | 跳过（RAG 代码未改） |
| rag-v2 | **FAIL** 45.4s（59/60，V2-23） | 跳过（同上，已知限制冻结） |
| rag-v3 | **FAIL** 20.6s（61/70，九条） | 跳过（同上） |
| faithfulness | **FAIL** 117.2s（33/36，hardFail 3） | **PASS 72.5s（36/36，hardFail 0）** |
| agent-multiturn | **FAIL** 10.7s（14/20） | **PASS 9.9s（20/20）** |
| agent-integration | PASS 18.9s | PASS 16.5s |
| admin-stats-smoke | PASS 0.5s（ai_llm_usage rows=41） | PASS 0.5s（rows=85） |
| agent-faults | **FAIL** 1160.2s（T3 HttpClient 超时） | **PASS 186.5s（18/18）** |
| 合计 | 10 步 5 败 | **6 步 0 败**（skipped=frontend-vitest/rag-v1/v2/v3） |

run2 复现命令：`pwsh -File scripts/run_quality_regression.ps1 -SkipRag -SkipFrontend`。跳过理由：0.11.1 相对 0.11.0 仅改 `AgentOrchestrator.java`、`application.yml`（hikari 超时）与测试脚本，RAG 检索代码与前端零改动，run1 数字沿用。

## 3. 失败项与修复（每项含复现步骤与回归证据）

### 3.1 话题门禁误拒用法用量类提问（faithfulness hardFail F-07/08/12）

- **现象**：run1 中「奥司他韦胶囊的用法用量」「司美格鲁肽怎么用」「玛巴洛沙韦片能治流感吗」被编排器直接拒答「暂不在我的服务范围内」，未调用任何工具；而 RAG 层单独实测这三条 `insufficientEvidence=true`（库外药，本应走 KNOWLEDGE_SEARCH→「未查询到」模板）。
- **复现**：teststack 登录（user/123456）→ POST `/api/ai/agent/chat` 发送上述任一条 → 0.11.0 返回范围拒答且 `tools=[]`。
- **根因**：`isTopicRelevant` 的 `DRUG_NAME_SUFFIX_KW` 词缀表不含「洛韦/沙韦/他韦/韦林/氮平/硫平/曲林/西汀」类新药词缀，且无「用法/用量/适应症」类用法关键词，门禁把合法医药提问拦在工具调用之前。
- **修复**（`AgentOrchestrator.java`，TDD 先红后绿）：词缀表扩充 `|洛韦|沙韦|他韦|韦林|氮平|硫平|曲林|西汀`；新增 `DRUG_USAGE_KW=用法|用量|怎么用|怎么服用|怎么吃|能治|主治|适应症|治什么` 放行。
- **回归证据**：run2 faithfulness 36/36、hardFail=0（F-07/08/12 全过，`regression-faithfulness.log`）；新增编排器单测覆盖门禁放行/仍拒非医药话题（`AgentOrchestratorTest` 44 测试）。

### 3.2 多轮指代承接与筛查追问恢复（multiturn 6 FAIL）

- **现象原文**（run1 `regression-multiturn.log`）：`FAIL T2 代词「它」承接为成分查询`、`FAIL T3 上下文触发风险筛查`、`FAIL T3 引擎结果 MATCHED/HIGH`、`FAIL T3 回答与引擎一致`、`FAIL 补全药名后完成筛查`、`FAIL 补全后引擎 HIGH`。
- **复现**：①先问「阿莫西林胶囊的成分」再问「它有什么过敏原」→ 0.11.0 不承接药名；②会话中说「要进行过敏风险筛查」不带药名 → 0.11.0 不追问；③追问后只回「阿莫西林胶囊」→ 0.11.0 落到通用药品查询而非筛查。
- **根因**：编排器只看当轮实体，无指代消解；筛查追问无统一标记；裸药名回复无法恢复上轮筛查意图。
- **修复**（同文件）：①`ANAPHORA_KW=它|这个|这种|这药|该药|此药|那个药|这款` + 自述过敏能力正则 → `effectiveDrug`：当轮 drugEntity/drugId 均空且会话非空时，`resolveContextDrug` 从 contextTurns 的 user 轮新→旧取第一个 DRUG，用于 SCREENING 分支与 DRUG_INFO；通用 fallback 仍用当轮 drugEntity（避免过度承接）。②`SCREENING_ASK_MARKER=要进行过敏风险筛查，请告诉我药品名称`（文案与判定共用常量）。③通用分支：drugEntity!=null 且上轮助手含追问标记 → 恢复 RISK_SCREENING。
- **回归证据**：run2 multiturn **20/20**（`verify_agent_multiturn.ps1` 六组 20 断言，`regression-multiturn.log`）；引擎结果 MATCHED/HIGH 与回答一致性断言全过，规则引擎唯一权威未动。

### 3.3 BUG-062（P3）：teststack 启动挂起拖垮 faults 步骤

- **现象**：run1 agent-faults 耗时 **1160.2s**（正常应约 3 分钟），runner 会话长时间无输出。
- **复现**：runner 非交互会话内执行 `teststack.ps1 restart-backend`，旧实现用 `Start-Process` 直启 java，子进程继承 stdout 句柄导致管道等待挂起。
- **根因**：`Start-Process` 未分离输出句柄；非交互管道下父进程等待子进程句柄关闭。
- **修复**：`teststack.ps1` 新增 `Start-ServerDetached`（输出重定向到日志文件 + 句柄分离），restart-backend 改用之；默认 `$Jar` 同步 0.11.1。
- **回归证据**：run2 agent-faults **186.5s** 完成（18/18），后端 pid 流转 52316（T1）→88244（T2）→86120 正常。

### 3.4 BUG-063（P3）：断库时 health 拖挂超过客户端超时

- **现象原文**（run1 `regression-faults.log`）：`FAIL T3 异常：The request was canceled due to the configured HttpClient.Timeout of 15 seconds elapsing.`
- **复现**：停 MySQL 3307 → GET `/actuator/health` → HikariCP 默认 connection-timeout=30000ms，健康检查阻塞 30s，超过脚本 HttpClient 15s 超时，得到的是客户端异常而非服务端干净 503。
- **根因**：`spring.datasource.hikari.connection-timeout` 未显式配置（默认 30s）> 客户端 15s。
- **修复**：`application.yml` 增加 `hikari.connection-timeout: ${DB_CONNECTION_TIMEOUT_MS:5000}`。
- **回归证据**（run2 T3 五断言全过）：3307 停机注入 → 断连期间 health **快速 503 DOWN** → 45s 内干净报错（登录 5.1s 返回 HTTP 401，断库查不到用户，无堆栈拖挂）→ 恢复 3307 后 health UP（**后端未重启**）→ 恢复后对话成功（连接池自愈）。faults 合计 **18/18**（T1 工具超时 5 断言 / T2 错误 Key 降级 8 / T3 断库 5）。

## 4. rag-v2 / rag-v3：已知限制，本轮冻结未修（如实列为未通过）

- rag-v2：59/60，唯一失败 V2-23「吃桃子嘴巴痒」（BUG-046）。
- rag-v3：61/70，九条失败 = 5 条库外误召回（V3-44..48，`DrugEntityGuard` 27 词缀表缺口，BUG-045 降级部分解决）+ 1 条口语偏科（V3-54，BUG-046）+ 3 条剂型子串陷阱（V3-56/58/59，**新 BUG-061 P2**）。
- 冻结理由：本轮授权范围为编排器与评估体系，RAG 检索行为（实体约束/融合）不动，避免评估基线漂移；逐条分析与消融数据见 `AI_RAG_EVALUATION_V3.md` §6。
- 后续修复入口：`DrugEntityGuard` 词缀表扩充 + 剂型感知约束，修复后须重跑三集合九组消融。

## 5. 新增能力验证（阶段二/四统计）

| 能力 | 验证方式 | 结果 |
| --- | --- | --- |
| ToolParamSpec 统一参数校验（7 工具声明，权限校验后 execute 前） | `ToolRegistryParamValidationTest` + `ToolParamSchemaDeclarationTest` 负向矩阵 | 全过（含类型/必填/长度/枚举拒绝路径） |
| V010 `ai_llm_usage`（token/首字延迟/总耗时，不记录问答正文） | 迁移幂等执行 + `DeepSeekLlmProviderUsageTest`/`LlmServiceUsageTest`/`LlmUsageRecorderTest` | 全过；run2 表内 rows=85 |
| `GET /api/admin/ai/stats?days=7`（成功率/完成率/延迟分位/成本估算） | `AiStatsServiceTest` + admin-stats-smoke 真实接口 | PASS（窗口 clamp 1–90 天；DENIED 单列；成本为配置单价估算非账单） |
| RAG 通道开关消融（RAG_BM25_ENABLED/RAG_VECTOR_ENABLED） | `RagSearchServiceChannelToggleTest` + 九组实测 JSON | 全过；关闭通道不进候选池 |
| 管理端统计卡片（前端） | `AdminConversationsView.test.js`（vitest 82=79+3） | run1 PASS 19.1s |
| 审计清理同步清理 ai_llm_usage（03:30 / 90 天） | `AiAuditCleanupServiceTest` | 全过 |

单测总量 **337/337**（286 基线 + 51 新增：编排器 10 + 统计/参数校验/usage 采集/通道开关等 41），53 个 surefire 报告文件 0 失败。

## 6. 证据与日志位置

- 汇总 JSON：`docs/ai-assistant/test-data/quality_regression_summary_run1.json` / `_run2.json`（run2 同时写 `quality_regression_summary.json`）。
- 当轮日志（run2）：`backend/.run/teststack/regression-{mvn,faithfulness,multiturn,agent,stats,faults}.log`；run1 十份日志归档于 `backend/.run/teststack/run1-logs/`。
- RAG 九组消融 + 忠实度证据：`docs/ai-assistant/test-data/rag_eval_v{1,2,3}_{bm25,vector,both}.json`、`faithfulness_eval_results.json`、`faithfulness_manual_review.md`（10 条抽检**待人工执行**）。
- mvn 复跑命令（workdir=backend）：`$env:JAVA_HOME='C:\Users\tom\.jdks\ms-17.0.19'; $env:Path="C:\Users\tom\.m2\wrapper\dists\apache-maven-3.9.16\56ba1f9f\bin;$env:JAVA_HOME\bin;$env:Path"; mvn -q test`。

## 7. 验收结论

- **已通过**：mvn 337/337；vitest 82/82（run1）；run2 回归 6/6（faithfulness 36/36 hardFail=0、multiturn 20/20、faults 18/18、integration、stats smoke、unit）；rag-v1 20/20；九组消融与 NDCG 证据齐备。
- **未通过（冻结已知限制）**：rag-v2（V2-23）、rag-v3（九条），对应 BUG-045（部分解决）/046/061，不阻塞本轮验收但不得宣称 RAG 全绿。
- **尚未覆盖**：忠实度 10 条人工抽检；更高并发下的 usage 统计精度；生产环境口径复测。
- **P0=0**；规则引擎唯一权威未动；本轮未提交 git、未部署，生产仍 0.10.10。
