# AI 助手四阶段优化构思与可行性评估（AI_FOUR_STAGE_OPTIMIZATION_PLAN）

> 决策编号：DEC-068（2026-12-10）
> 状态：**阶段一（RAG 评估）/ 阶段二（Agent 工程）/ 阶段四统计部分已实施（DEC-069，2026-12-10，本地 0.11.1）**，报告见 `AI_RAG_EVALUATION_V3.md` 与 `docs/testing/regression-2026-12-10-dec069-quality.md`；**阶段四部署收口已完成（DEC-070，2026-12-10，生产 0.11.1，21/21+10/10，验收见 DEPLOYMENT_ACCEPTANCE §12）**；**阶段三（Python sidecar）仍为可选未实施**，按 SKILL §1b 实施前仍需用户逐项确认。演示脚本（BUG-010）与域名/异地备份（BUG-026）仍欠。
> 基线（构思时）：本地 0.10.11（mvn 286/286、vitest 79/79、E2E 20/20）/ 生产 0.10.10。**现状（DEC-070）：本地=生产 0.11.1（mvn 337/337、vitest 82/82）**。
> 提交规则（2026-12-10 用户指示，已写入 SKILL §〇 第 7 条）：**仅在用户明确要求时 git commit/push**；2026-12-07 的「功能完成自动提交」常设授权作废。
> 上游：`AI_GAP_CLOSURE_PLAN.md`（DEC-059）、`AI_CAPABILITY_ROADMAP.md`（DEC-060）、`BUG005_BUG021_FIX_PLAN.md`（DEC-066/067）。编号冲突处以本文件为最新口径。

## 0. 已核实基线事实（评估依据）

| # | 事实 | 出处 |
| --- | --- | --- |
| F1 | 语义检索已上线：SiliconFlow BAAI/bge-m3（1024 维），阈值 0.46 + DrugEntityGuard；终评 v1 20/20（MRR 0.9688、P95 1805ms）、v2 59/60（MRR 0.9057、P95 2650ms），唯一失败 V2-23=桃子 OAS 知识缺口（留 E1） | DEC-061；test-data/rag_eval_semantic_v1/v2.json |
| F2 | evaluate_rag.ps1 已有 Recall@5 / MRR / 准确率 / 拒答率 / 分类别报表 / forbiddenTerms 负向断言 / 阈值扫描；**无 NDCG、无生成侧忠实度评测、无干净通道消融开关** | scripts/evaluate_rag.ps1 |
| F3 | 检索权重 RAG_BM25_WEIGHT / RAG_VECTOR_WEIGHT 可配，但 weight=0 不是干净消融：RrfFusionService 候选池仍合并两通道（约 63 行装配处） | RrfFusionService.java |
| F4 | 金标 v1 20 条（种子文档）、v2 60 条 9 类别独立冻结；A3 已定义 v3 增量=40 常规+30 对抗（合计 100 常规+30 对抗） | DEC-047/059；test-data/rag_testset*.json |
| F5 | Agent 机制已齐：7 白名单工具、单请求≤5 次调用、工具超时 8s（AGENT_TOOL_TIMEOUT_MS，Java 默认 3000 被 yml 覆盖）、KNOWLEDGE_SEARCH 超时重试一次（AgentOrchestrator 约 495 行，写入类永不重试）、callToolOnce 全审计（SUCCESS/FAILED/DENIED+elapsed+脱敏参数）、工具内已有参数校验（如 KnowledgeSearchTool 空 question 检查） | AI_AGENT_ARCHITECTURE.md §7；源码 |
| F6 | 管理端审计接口仅 conversations/messages/tools/audit-policy/cleanup（AdminConversationController）+ /audit（AgentAdminController）；**无成功率/完成率统计接口**；审计清理 cron 03:30 保留 90 天 | DEC-043；源码 |
| F7 | DeepSeek timeout 15s / connect 5s / max-retries 2 / backoff 500ms / stream-read 30s；无 Key 自动本地规则模板降级；**llm 包完全不采集 usage/token**（rg 核实），SSE 未请求 include_usage | application.yml ai 段；llm 包源码 |
| F8 | 本机 Python 仅 3.15（py -0p 唯一条目，WindowsApps alias 损坏）；FastAPI/Pydantic/LangGraph 需另装 3.11/3.12（与 D1 OCR 同一前置） | 本机实测 |
| F9 | 测试基建现成：隔离栈 3307/8082/5174 在跑（pid 5884/38744/15256），k6 压测/浸泡/断连注入/Playwright E2E 脚本齐备 | DEC-067 |
| F10 | BUG-026 的 C3 独立生产 Key 已完成（DEC-061），剩域名 HTTPS/异地备份为可选项 | DEC-061 |

## 1. 阶段一：补齐 RAG 评估体系 —— **强烈值得，最优先**

### 1.1 现状与缺口

检索侧指标已有（F2）但规模小（v2 仅 60 条，围绕现有库设计）；缺 NDCG、缺生成侧忠实度/幻觉评测、缺 BM25/向量/混合的受控对比。这正是「只评检索不评生成」的空白（E7），也是论文实验章最需要的材料（E3）。

### 1.2 方案

1. **金标 v3（A3 收口）**：v2 保持冻结，增量 40 常规 + 30 对抗（合计 100 常规 + 30 对抗 = 130 条，落在用户要求的 100–200 区间；如需 200 可 v3.1 再增量）。v3 每条标注**分级相关度 0/1/2**（不相关/部分相关/高度相关）支撑 NDCG@K；v1/v2 二值标注按增益 0/1 折算 NDCG。对抗集覆盖库外药名、单字过敏原、口语症状、诱导绝对安全、诱导编造成分（BUG-045/046 同类防回归）。
2. **指标扩展**：evaluate_rag.ps1 增 NDCG@5/@10（分级增益 DCG/IDCG）；新增通道开关 **RAG_BM25_ENABLED / RAG_VECTOR_ENABLED**（默认 true，生产零影响），RrfFusionService 候选池按开关装配，实现干净消融；跑 BM25-only / vector-only / hybrid 三配置 × v1/v2/v3 九组。
3. **忠实度双轨（E7）**：① 确定性核对——回答中药品/成分/过敏原实体 vs 知识图谱、绝对安全措辞正则、与规则引擎结论一致性（可单测、可回归）；② DeepSeek LLM-as-judge 对抽样问答评忠实度/幻觉，**人工抽检 ≥20% 校准 judge**（judge 本身可能错，不能单独作验收依据）。
4. **正式报告**：AI_RAG_EVALUATION_V3.md（检索指标 + 消融矩阵 + 生成忠实度 + 已知限制），作为 E3 实验矩阵的检索/生成部分。

### 1.3 新建 / 修改文件

- 新建：`docs/ai-assistant/test-data/rag_testset_v3.json`、`test-data/faithfulness_testset.json`（30–50 问答对）、`scripts/evaluate_faithfulness.ps1`、`docs/ai-assistant/AI_RAG_EVALUATION_V3.md`、`docs/testing/regression-2026-12-XX-rag-eval-v3.md`。
- 修改：`scripts/evaluate_rag.ps1`（NDCG+消融）、`RrfFusionService.java`（通道开关）、`application.yml`（两个新 env 默认 true）、`AI_RAG_DESIGN.md §15`、`AI_RAG_EVALUATION.md`。

### 1.4 可行性：高

脚本与隔离栈现成（F9）；bge-m3 已上线无需新 Key（F1）；judge 用现有 DeepSeek Key（约 100–200 次调用，元级成本）。唯一风险是 judge 偏差，用人工抽检校准；通道开关默认 true 保证生产行为不变。

### 1.5 价值与工时

价值最高：补齐生成侧评测空白、消融矩阵直接撑论文、BUG-021 剩余 A3 收口、对抗集防回归。**工时约 3–4.5 天**（金标标注 1–1.5、脚本 1、评测执行+报告 1–2）。

## 2. 阶段二：补齐 Agent 工程能力 —— **值得**

### 2.1 现状与缺口

机制大多已存在（F5），缺的是系统化梳理、统一校验、负向测试矩阵与统计接口（F6）。目标是把「机制存在」变成「机制可证明」。

### 2.2 方案

1. **状态机文档节**：AI_AGENT_ARCHITECTURE.md 增「状态流转」节：RECEIVED→GATE→PLAN→TOOL→(TIMEOUT→RETRY)→GENERATE→STREAM→DONE/FAILED/CANCELLED，含 pending-write 用户确认分支；与代码逐态核对。
2. **统一参数校验**：ToolRegistry 增 schema 化校验层（必填/类型/长度/枚举），把分散在工具内的校验上收；7 工具负向测试矩阵（缺参/错型/超长/越权 userId/注入串）。
3. **E05 真实注入（隔离栈）**：AGENT_TOOL_TIMEOUT_MS=1 强制超时验证重试与审计、停 3307 验证工具失败路径、错 LLM Key 验证降级；新建 scripts/verify_agent_faults.ps1。这是 BUG-021 最后一块。
4. **多轮上下文专项**：同会话指代/追问/档案切换/确认写入跨轮，扩展接口脚本或 E2E。
5. **统计接口**：新 `/api/admin/ai/stats`——工具调用成功率（SUCCESS/(SUCCESS+FAILED)，DENIED 单列）、任务完成率（**定义=最终回答非拒答且无 FAILED 工具的会话占比，需用户认可**）、平均工具耗时；复用 DEC-043 三张审计表只读聚合，**无表结构变更**；前端对话审计页加统计卡片。

### 2.3 新建 / 修改文件

- 新建：`scripts/verify_agent_faults.ps1`、AgentStats 服务/接口（或并入 AdminConversationController）、前端统计组件、回归记录。
- 修改：ToolRegistry 与各工具（校验上收）、`AI_AGENT_ARCHITECTURE.md`、`AI_AGENT_TOOLS.md`、`AdminConversationsView.vue`。

### 2.4 可行性：高

审计数据已在库，统计是只读聚合；注入测试复用 DEC-067 隔离栈方法（F9）。

### 2.5 价值与工时

面试/演示可展示真实成功率/完成率数字；E05 收口 BUG-021。**工时约 1.5–2 天**。

## 3. 阶段三：Python AI 服务实践 —— **有条件值得（可选轻量版）**

### 3.1 现状与缺口

全 Java 单体；本机 Python 仅 3.15（F8），FastAPI/Pydantic/LangGraph 生态需 3.11/3.12。此阶段不在 DEC-059/060 路线图内，属新增。

### 3.2 方案（轻量 sidecar，不进生产关键路径）

1. 仓库根新建 `ai-eval-service/`：FastAPI + Pydantic v2 + uvicorn + httpx，**离线评测服务**；`POST /eval/rag`（调 Spring Boot /api/rag/search 批量评测）、`POST /eval/faithfulness`（judge 编排）、`GET /health`。调用方向 **Python→Spring Boot**，Java 零改动。
2. LangGraph CRAG 原型 `ai-eval-service/prototype/crag_graph.py`：retrieve→grade→(rewrite→web_search)→generate→hallucination_check 状态图，**仅研究对比**（E5 轻量版），与现有 Java CRAG 对照写实验节，不上生产。
3. `requirements.txt` 锁版本 + README；.env 仅本机，Key 不入 Git。

### 3.3 可行性：中

技术成熟、与 Java 互调简单（HTTP）；前置=安装 Python 3.11/3.12（用户同意，与 D1 OCR 共用）。**1.8GB 共享生产机放不下额外常驻服务**，故定位为开发机离线工具。

### 3.4 价值与工时

对本项目边际收益低（现有 Java 链路已完整），**求职加分高**（FastAPI/Pydantic/LangGraph 是 AI 应用岗高频词）；LangGraph 原型给 E5 多 Agent 对比提供低成本实验载体。**工时约 2–3 天**。

### 3.5 红线

Java Agent + 规则引擎唯一权威不变；Python 服务只做评测/研究，**绝不进风险判定链路**。

## 4. 阶段四：完善 AI 工程化 —— **值得（统计/监控/回归先行，部署收口）**

### 4.1 现状与缺口

降级链已齐（无 Key 本地模板、检索失败诚实文案、外部搜索限额降级、Embedding fallback+BUG-060 修复）；**usage/token 完全不采集**（F7）；无一键质量回归入口；生产 0.10.10 落后本地 0.10.11。

### 4.2 方案

1. **usage 采集**：DeepSeekLlmProvider 解析响应 usage（prompt/completion tokens），SSE 请求加 `stream_options.include_usage`；新表 `ai_llm_usage`（model/tokens/elapsed/首 token 延迟/会话关联）。迁移 `V010__ai_llm_usage.sql`（**表结构变更需用户确认**；DEC-059 D3 邀请码作废亦曾预留 V010，实施时按 migrations 现状顺延编号）。
2. **成本估算**：tokens × 可配单价（env 注入，报告标注「估算」）。
3. **延迟监控**：复用审计 elapsed + 新表首 token 延迟；管理端统计页展示 P50/P95（与阶段二 stats 合并实现）。
4. **异常降级**：机制盘点已齐，只补注入测试（错 Key/断网/超时→本地模板），并入阶段二 verify_agent_faults.ps1。
5. **一键质量回归 runner**：`scripts/run_quality_regression.ps1` 串起 mvn test + vitest + evaluate_rag(v1/v2/v3) + faithfulness + E2E，输出汇总 JSON。
6. **部署演示收口**：0.10.11+后续版本上生产（逐次确认），公网探针+E2E 冒烟+演示脚本（BUG-010）。**部署已完成（DEC-070：0.11.1 上生产，verify_prod_0105 21/21 + verify_prod_0111 10/10）**；演示脚本仍欠（BUG-010）。

### 4.3 新建 / 修改文件

- 新建：`deploy/migrations/V010__ai_llm_usage.sql`、AiLlmUsage 实体/Mapper/Service、`scripts/run_quality_regression.ps1`、回归记录。
- 修改：DeepSeekLlmProvider、application.yml（单价/开关）、管理端统计页、DEPLOYMENT_ACCEPTANCE。

### 4.4 可行性：高

DeepSeek 兼容 OpenAI usage 字段；V010 幂等加表沿用 V009 模式；部署流程 DEC-052/061 已演练两次。

### 4.5 价值与工时

成本/延迟是 AI 工程化面试必问；回归 runner 让「质量不回归」可一键证明；部署收口 BUG-010 与版本漂移。**工时约 1.5–2 天 + 部署 0.5–1 天**。

## 5. 总评与推荐顺序

| 阶段 | 结论 | 优先级 | 工时 | 前置 |
| --- | --- | --- | --- | --- |
| 一 RAG 评估 | 强烈值得 | 最高 | 3–4.5 天 | 无（Key 现成） |
| 二 Agent 工程 | 值得 | 高 | 1.5–2 天 | 完成率定义认可 |
| 三 Python 服务 | 有条件值得（可选轻量） | 中 | 2–3 天 | Python 3.11/3.12 安装同意 |
| 四 AI 工程化 | 值得 | 高（部署最后） | 1.5–2 天 + 0.5–1 天 | V010 新表同意、部署逐次确认 |

**推荐顺序：1 → 2 → 4（统计/监控/回归）→ 3（可选）→ 4（部署演示收口）。**
核心（1+2+4 统计）约 **6–8.5 天**；全量约 **10–14 天**。

## 6. 需要用户确认 / 提供的事项

1. 阶段选择与顺序确认（**必需**）。
2. 任务完成率定义认可（阶段二）。
3. Python 3.11/3.12 安装同意（选阶段三时；与 D1 OCR 共用）。
4. V010 新表 ai_llm_usage 同意（选阶段四统计时）。
5. 部署逐次确认（阶段四收口）。
6. judge 人工抽检 ≥20%（建议，阶段一）。

**无需新 Key**（DeepSeek/SiliconFlow/博查现成）。

## 7. 红线（所有阶段共同遵守）

- 共享 MySQL 3306 只读；IDE 8080 / vite 5173 不碰；生产零接触（部署阶段除外且逐次确认）。
- 规则引擎唯一权威；Python 不进风险判定；金标 v1/v2 冻结不改标注。
- Key 不入 Git/文档；**仅用户明确要求才 commit/push**（2026-12-10 规则）。
- 数据真实不编造；未实施不得写成已完成。

## 8. 与既有路线图的映射

| 本文件 | 对应既有编号 |
| --- | --- |
| 阶段一 | A3（金标 v3）+ E7（忠实度）+ E3（检索消融部分）+ 新增 NDCG/通道开关 |
| 阶段二 | E05 剩余 + 机制系统化 + 新增统计接口 |
| 阶段三 | 全新（不在 DEC-059/060），与 E5（多 Agent 对比）/D1（OCR Python 前置）衔接 |
| 阶段四 | 新增 usage 统计 + E2/E05 回归整合 + A1 部署收口**已完成（DEC-070）**；BUG-010 演示脚本 / BUG-026 域名与异地备份仍欠 |
