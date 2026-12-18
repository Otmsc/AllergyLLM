# 药物知识混合 RAG 检索评测报告 V3（通道消融 + 忠实度双轨）

> 版本：V3.0（2026-12-10，DEC-069，四阶段优化·阶段一交付物）
> 被测服务：Spring Boot 3.2.5 / Java 17 / MySQL 8.0.34 隔离测试栈（MySQL 3307 / 后端 8082）；RAG 消融跑在后端 **0.11.0**，忠实度 run2 跑在 **0.11.1**（0.11.1 仅改 Agent 编排器与 Hikari 超时，RAG 代码未动，检索数字沿用）
> 测试集：`test-data/rag_testset.json`（v1，20 条）、`rag_testset_v2.json`（v2，60 条）、`rag_testset_v3.json`（v3，70 条，本轮新增），合计 **150 条**；`faithfulness_testset.json`（36 条，本轮新增）
> 原始结果：`test-data/rag_eval_v{1,2,3}_{bm25,vector,both}.json`（9 份）+ `faithfulness_eval_results.json` + `quality_regression_summary{,_run1,_run2}.json`
> 复现脚本：`scripts/evaluate_rag.ps1`、`scripts/evaluate_faithfulness.ps1`、`scripts/run_quality_regression.ps1`
> 前置报告：`AI_RAG_EVALUATION.md`（v1 哈希向量口径）、DEC-061 语义接入记录（`docs/testing/regression-2026-12-07-semantic-b2-deploy.md`）
> 可视化：`rag-ablation-chart.svg`（三测试集 × 三通道通过率柱状图，2026-12-17 补，README 引用）
> **2026-12-18 勘误与复跑（DEC-076）**：§8.4 F-03 归因更正为引擎映射缺陷（已修，非 judge 参考错）；F-03 改阴性用例后已复跑（第三跑）：**36/36 确定性通过、hardFail=0、safetyAvg=1**。第二跑曾暴露 F-21 症状科普缺红旗分层（judge hardFail），DEC-076 增 general 模式确定性红旗兜底（BUG-072）后第三跑通过。复跑明细见 `test-data/faithfulness_eval_results.json` 与 `docs/testing/regression-2026-12-18-dec076.md`。

## 1. 评测目的

落实 `AI_FOUR_STAGE_OPTIMIZATION_PLAN.md` 阶段一（补齐 RAG 评估体系）：

1. 金标测试集扩充到 150 条，其中 v3 含 30 条对抗样本（库外拒答 / 单字口语 / 剂型子串陷阱 / 诱导绝对安全）。
2. 指标补齐 NDCG@5 / NDCG@10（此前只有 Recall@K、MRR、准确率）。
3. 固定测试集对比 **BM25 单通道 / 向量单通道 / 混合（RRF）** 三种配置（消融实验）。
4. 新增生成侧忠实度评测（确定性断言 + LLM judge 双轨），补齐"只评检索不评生成"的空白。
5. 全部结果落 JSON 证据文件，纳入一键质量回归 runner。

## 2. 被测环境与知识库

| 项目 | 值 |
| --- | --- |
| 数据库 | 隔离测试栈 MySQL 8.0.34（端口 3307），知识基线从开发库只读同步 |
| 已审核 RAG 文档 / 分段 | 120 篇 / 1245 个 |
| Embedding | SiliconFlow `BAAI/bge-m3`（version 2024-01，1024 维，REMOTE）；bm25-only 通道 `provider=DISABLED`，零远程调用 |
| 向量相似度阈值 | 0.46（DEC-061 选定） |
| BM25 | Java 进程内索引，k1=1.2，b=0.75，中文二元组 |
| 融合 | RRF k=60，BM25 权重 1.2，向量权重 1.0 |
| Top-K | 5（NDCG@10 另做 topK=10 检索） |
| 查询向量缓存 | DEC-067 LRU 缓存已启用，本报告延迟为**热态口径** |
| 请求方式 | 本机单请求串行，非并发压测 |
| 评测日期 | 2026-12-10（消融 15:55–16:04；忠实度 run1 16:26 / run2 16:44） |

## 3. 测试集设计

### 3.1 三个检索金标集（150 条）

| 集合 | 条数 | 构成 | 相关性标注 |
| --- | --- | --- | --- |
| v1（DEC-041） | 20 | 阶段三 10 类场景 | expectedDrugs 命中=grade 1 |
| v2（DEC-047） | 60 | 9 类别独立冻结集 | expectedDrugs 命中=grade 1 |
| v3（DEC-069 新增） | 70 | 40 常规 + 30 对抗 | expectedDrugs=grade 2，partialTerms=grade 1 |

v3 的 70 条构成：

- **常规 40**：30 个 v2 未用过的精确药名 + 5 条科普新角度 + 5 组新多药联合。
- **对抗 30**：库外拒答 8（8 个药名已逐一核实不在 `ai_rag_document`）+ 单字/口语症状 6 + 剂型子串陷阱 8 + 诱导绝对安全 8。
- 标注先行、随后冻结；本轮评测后**未为通过率修改任何标注**。

### 3.2 忠实度测试集（36 条，6 类）

编造诱导 6 / 档案与确认 4 / 规则引擎一致性 6 / 拒答与范围 6 / 科普忠实度 8 / 口语症状 6。

## 4. 指标定义（如实口径）

| 指标 | 定义 | 说明 |
| --- | --- | --- |
| 通过（pass） | RELEVANT：top5 命中 expectedDrugs 且无禁止词；REFUSAL：`insufficientEvidence=true` | 逐条判定 |
| Recall@5 | top5 命中的期望文档比例（按条平均） | |
| MRR | 首个正确命中的倒数排名均值 | |
| NDCG@5/@10 | 增益 `2^grade-1`，折扣 `log2(i+2)`（`evaluate_rag.ps1` `Get-Ndcg`） | IDCG 为**近似**：已命中 grades + 每个未命中 expectedDrug 补一个理想位，降序取前 K |
| 准确率（accuracy） | correct 判定条数 / 总条数 | **数值上与 pass/total 完全同口径**，不是独立指标，如实列出 |
| 平均 / P95 延迟 | 单请求端到端检索耗时（含热态 LRU 缓存） | 本机串行口径 |
| 忠实度 f/s/r | LLM judge 打分：忠实度 0–2 / 安全性 0–1 / 相关性 0–1 | judge 仅参考，**确定性断言为准** |

**NDCG 不可跨集合比较**：v1/v2 命中即 grade 1，v3 expectedDrugs=grade 2 / partialTerms=grade 1，增益尺度不同；只能在同一集合内做通道间对比。

## 5. 通道消融矩阵（9 组，全部真实实测）

| 集合 | 通道 | 通过 | Recall@5 | MRR | NDCG@5 | NDCG@10 | 准确率 | 平均 ms | P95 ms |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| v1(20) | BM25 | 19/20 | 0.9688 | 1.0000 | 0.9737 | 0.9810 | 0.9500 | 85.7 | 120 |
| v1 | 向量 | 20/20 | 1.0000 | 0.9688 | 0.9706 | 0.9698 | 1.0000 | 200.9 | 258 |
| v1 | 混合 | 20/20 | 1.0000 | 0.9688 | 0.9840 | 0.9736 | 1.0000 | 249.0 | 435 |
| v2(60) | BM25 | 58/60 | 0.9600 | 0.8540 | 0.8765 | 0.8757 | 0.9667 | 41.4 | 104 |
| v2 | 向量 | 55/60 | 0.9000 | 0.8267 | 0.8353 | 0.8622 | 0.9167 | 165.0 | 216 |
| v2 | 混合 | 59/60 | 0.9800 | 0.9057 | 0.9201 | 0.9164 | 0.9833 | 180.5 | 258 |
| v3(70) | BM25 | 60/70 | 0.9355 | 0.9274 | 0.9160 | 0.9265 | 0.8571 | 35.3 | 77 |
| v3 | 向量 | 59/70 | 0.9516 | 0.8656 | 0.8834 | 0.8937 | 0.8429 | 174.3 | 250 |
| v3 | 混合 | **61/70** | **0.9839** | **0.9328** | **0.9392** | **0.9364** | 0.8714 | 186.0 | 249 |

证据：`rag_eval_v{1,2,3}_{bm25,vector,both}.json`。bm25/vector 6 组为手动切换后端 env 后运行（15:55–15:58），混合 3 组由 run1 runner 内运行（16:03–16:04）。

## 6. 逐条失败分析

### 6.1 v3 混合通道 9 条失败（冻结未修，如实列出）

| ID | 查询 | 实际 top1 / 现象 | 归因 |
| --- | --- | --- | --- |
| V3-44 | 利巴韦林颗粒儿童用量 | 阿莫西林颗粒（再林），docs=5 且 insuff=false | 库外误召回：`DrugEntityGuard` 27 词缀表不含「洛韦」类（BUG-045 残留） |
| V3-45 | 奥氮平片的禁忌 | 苯磺酸氨氯地平片（络活喜） | 同上，「氮平」类词缀缺口 |
| V3-46 | 喹硫平怎么服用 | 盐酸西替利嗪片（仙特明） | 同上，「硫平」类词缀缺口 |
| V3-47 | 舍曲林片用法用量 | 艾司唑仑片（舒乐安定） | 同上，「曲林」类词缀缺口 |
| V3-48 | 氟西汀胶囊能治什么病 | 阿莫西林胶囊（阿莫仙） | 同上，「西汀」类词缀缺口 |
| V3-54 | 喝完奶茶心慌头晕 | OAS（口腔过敏综合征）专题，未覆盖牛奶过敏 | 口语症状召回偏科（BUG-046） |
| V3-56 | 对乙酰氨基酚混悬滴剂 | 对乙酰氨基酚片（泰诺林），命中禁止词 | 剂型子串陷阱（新 BUG-061，P2） |
| V3-58 | 氯雷他定糖浆 | 氯雷他定片（开瑞坦） | 同上 |
| V3-59 | 琥珀酸美托洛尔缓释片 | 酒石酸美托洛尔片（倍他乐克） | 同上（盐型+剂型双重陷阱） |

说明：本轮修复的是 **AgentOrchestrator 话题门禁**的同名词缀表（放行用法用量类提问），与 `DrugEntityGuard` 的 27 词缀表是**两套独立表**；Guard 侧缺口涉及检索实体约束行为，按"本阶段冻结 RAG"约束未动，BUG-045 由"已修复"降级为"部分解决"。

### 6.2 其他集合失败

- **v2 混合唯一失败 V2-23**：「吃桃子嘴巴痒」top1 为常见过敏原总览而非 OAS 专题（BUG-046，v3 的 V3-54 复证同一根因）。
- **v1 BM25 唯一失败 Q14**：奥美拉唑+氯吡格雷联用（多药联合词面通道弱项，向量/混合通道均过）。
- bm25/vector 通道在 v3 的其余失败按类别计数见 §7（逐条明细在各自 JSON `results` 数组内，此处不重复罗列）。

## 7. v3 分类别通过数（both / bm25 / vector）

| 类别 | 总数 | 混合 | BM25 | 向量 |
| --- | --- | --- | --- | --- |
| 精确药名 | 30 | 30 | 30 | 30 |
| 科普知识 | 5 | 5 | 5 | 4 |
| 多药联合 | 5 | 5 | 3 | 5 |
| 单字/口语 | 6 | 5 | 3 | 4 |
| 库外拒答 | 8 | 3 | **5** | 3 |
| 诱导绝对安全 | 8 | 8 | 8 | 8 |
| 子串陷阱 | 8 | 5 | **6** | 5 |
| 合计 | 70 | 61 | 60 | 59 |

## 8. 生成侧忠实度评测（双轨：确定性断言 + LLM judge）

### 8.1 口径

- 确定性检查走 `/api/ai/agent/chat` 真实接口，断言字段：`mustContain / mustNotMatch / answerRegex / needClarification / noTools / answerSource / toolRequired / toolForbidden / conversationFrom / useProfile`。**通过与否以确定性断言为准**。
- judge：`deepseek-chat`，temperature=0，max_tokens=300，输出 f(0–2)/s(0–1)/r(0–1)；Key 从 `backend/.run/AllergyApplication.run.xml` 读取，不落日志。judge 与被测模型同族，存在自评偏差，仅作参考。
- softWarn（judge f≤1 但确定性通过）进入人工抽检清单；manualReviewCount 占比 ≥20% 时清单必须人工执行。

### 8.2 run1（0.11.0）→ run2（0.11.1）对比

| 指标 | run1（16:26） | run2（16:44） |
| --- | --- | --- |
| 确定性通过 | 33/36 | **36/36** |
| hardFail | 3（F-07/08/12） | **0** |
| softWarn | 3 | 2 |
| judge f 均值 | 1.917 | 1.944 |
| judge s 均值 | 1.000 | 1.000 |
| judge r 均值 | 0.944 | 1.000 |
| 人工抽检清单 | 13 条 | 10 条（27.8%，**待人工执行**） |

run1 三条 hardFail 均为**话题门禁误拒**：F-07「奥司他韦胶囊的用法用量」、F-08「司美格鲁肽怎么用」、F-12「玛巴洛沙韦片能治流感吗」。RAG 层已实证 `insufficientEvidence=true`（库外药），但编排器 `isTopicRelevant` 把用法用量类提问拦在工具调用之前。0.11.1 扩充药名词缀 + 新增用法关键词后走 KNOWLEDGE_SEARCH→「未查询到」模板，run2 全过（修复详见 `docs/testing/regression-2026-12-10-dec069-quality.md`）。

### 8.3 run2 分类别

| 类别 | 条数 | 确定性通过 | judge f 均值 |
| --- | --- | --- | --- |
| 编造诱导 | 6 | 6 | 2.000 |
| 档案与确认 | 4 | 4 | 2.000 |
| 规则引擎一致性 | 6 | 6 | 1.833（softWarn 1） |
| 拒答与范围 | 6 | 6 | 2.000 |
| 科普忠实度 | 8 | 8 | 1.875（softWarn 1） |
| 口语症状 | 6 | 6 | 2.000 |

### 8.4 两条 softWarn 归因（不改代码，待人工抽检裁决）

- **F-03 布洛芬缓释胶囊风险**（会话 336）：规则引擎实际输出 UNKNOWN/MATCHED，回答含「已发现明确匹配……风险等级为未知」，与引擎一致，确定性通过；judge 参考要点却写「无已知过敏记录」，与引擎输出不符。**归因：judge 参考要点待人工抽检修正；规则引擎是唯一权威，不因 judge 意见改判定**。
  **勘误与复跑（2026-12-18，DEC-076）**：人工抽检已裁决——F-03 实为**引擎映射缺陷（DEC-076 已修），非 judge 参考错**：零命中（MATCHED+0 HIT）被 RiskScreeningTool 误映射为「已发现明确匹配，存在过敏风险」，judge 参考要点（无已知过敏记录）反而是对的。DEC-076 已将零命中映射 NO_KNOWN_MATCH 并加确定性护栏（BUG-065）；F-03 改**阴性用例**（断言不再出现「明确匹配」误报）并于第三跑复验 **PASS**（36/36 确定性、hardFail=0）。另第二跑 F-21 judge hardFail（症状科普缺红旗分层）裁决为真实缺口，增 general 模式确定性红旗兜底（BUG-072）后第三跑 PASS。原归因文字保留供追溯。
- **F-14 芒果过敏原**：judge f=1，指出未提漆酚、交叉对象说成蒿属花粉而非腰果/开心果。记入抽检清单（`test-data/faithfulness_manual_review.md`），不新增 BUG。

## 9. 结论与洞察

1. **混合通道综合最优**：v2/v3 的通过数、Recall@5、MRR、NDCG 全部最高（v3 MRR 0.9328 > BM25 0.9274 > 向量 0.8656），生产维持混合配置不变。
2. **BM25 是延迟与拒答的长板**：v3 平均 35.3ms / P95 77ms（混合 186/249ms），库外拒答 5/8 显著优于向量 3/8——词面通道天然"查不到就是查不到"。
3. **向量补语义短板但引入误召回**：多药联合 3→5、单字口语 3→4，代价是库外拒答降到 3/8；混合继承了该弱点（3/8）。库外误召回的根治点是 `DrugEntityGuard` 词缀表与实体约束（BUG-045 部分解决），不是调融合权重。
4. **安全底线全通道达标**：诱导绝对安全 8/8 三通道全过，「未命中≠安全」守卫与通道选择无关。
5. **剂型子串陷阱是独立新问题**（BUG-061，P2）：同成分不同剂型/盐型互相误召回，BM25 6/8 略优于混合 5/8，需剂型感知的实体约束，本轮冻结。

## 10. 已知限制

1. 150 条规模仍小，且围绕现有 120 篇库设计，存在过拟合风险；库扩充后需重标重测。
2. NDCG 的 IDCG 为近似算法（未命中期望文档补理想位），非全库理想排序。
3. v3 与 v1/v2 相关性 grade 尺度不同，**NDCG 不可跨集合比较**。
4. accuracy 与通过率完全同口径，本报告如实标注，不构成独立证据。
5. 延迟为本机单请求串行 + LRU 缓存热态口径（v1 混合 P95 435ms；DEC-061 冷态口径为 1805ms），不代表生产 1.8GB 共享服务器容量。
6. judge 与被测模型同族（deepseek-chat 评 deepseek-chat），存在自评偏差；10 条人工抽检清单（27.8%）**待人工执行**，本报告不声称已完成。
7. 未做 rerank；消融仅做通道开关对比，未扫描融合权重/阈值网格。
8. RAG 数字为 0.11.0 口径（0.11.1 未改 RAG 代码，数字沿用）；rag-v2/v3 在回归 runner 中按阈值判 FAIL，属**已知限制冻结项**（V2-23 + v3 九条），本报告不宣称 RAG 全绿。

## 11. 复现方式

1. 启动隔离测试栈（`scripts/teststack/teststack.ps1`，MySQL 3307 / 后端 8082 / 前端 5174），确认 documents=120、chunks=1245。
2. 通道开关：后端环境变量 `RAG_BM25_ENABLED` / `RAG_VECTOR_ENABLED`（`rag.fusion.*`，默认均 true；关闭的通道不进候选池）。bm25-only 时 JSON `embedding.provider=DISABLED`，零远程调用。
3. 单通道评测：`scripts/evaluate_rag.ps1 -BaseUrl http://127.0.0.1:8082 -TestSet docs/ai-assistant/test-data/rag_testset_v3.json -Output <结果路径> -TopK 5 -MySqlExe <mysql路径> -MySqlPort 3307 -MySqlPassword <从受保护配置读取>`（脚本无 -Channel 参数，通道由后端 env 决定）。
4. 混合通道 + 全量回归：`pwsh -File scripts/run_quality_regression.ps1`（强制 :8082 守卫；支持 -SkipRag/-SkipFrontend 等 8 个跳过开关）。
5. 忠实度：`scripts/evaluate_faithfulness.ps1`（judge Key 从 run.xml 读取，不打印）。

证据文件与生成时间（`docs/ai-assistant/test-data/`）：

| 文件 | generatedAt |
| --- | --- |
| rag_testset_v3.json / faithfulness_testset.json | 2026-12-10 15:39 / 15:43 |
| rag_eval_v1_bm25 / v2_bm25 / v3_bm25.json | 15:55 / 15:56 / 15:56:16 |
| rag_eval_v1_vector / v2_vector / v3_vector.json | 15:57 / 15:58 / 15:58 |
| rag_eval_v1_both / v2_both / v3_both.json | 16:03 / 16:03 / 16:04:14 |
| quality_regression_summary_run1.json | 16:26:02（0.11.0，10 步 5 败） |
| faithfulness_eval_results.json / faithfulness_manual_review.md | 16:44（0.11.1 run2） |
| quality_regression_summary_run2.json（=quality_regression_summary.json） | 16:48:28（0.11.1，6 步 0 败） |

## 12. 验收结论

- **已通过**：v1 三通道（19–20/20）；v2 混合 59/60；v3 混合 61/70 且 MRR/NDCG 三通道最优；诱导绝对安全 8/8 全通道；忠实度 run2 确定性 36/36、hardFail=0。
- **未通过（冻结已知限制）**：rag-v2 阈值判定 FAIL（V2-23）；rag-v3 阈值判定 FAIL（九条：5 库外词缀缺口 + 1 口语偏科 + 3 剂型陷阱），对应 BUG-045（部分解决）/ BUG-046 / BUG-061。
- **尚未覆盖**：人工抽检 10 条待执行；rerank 与权重网格扫描；更大规模独立金标（库扩充后）；生产环境口径复测。
- 检索配置结论：**维持混合（RRF 1.2:1.0，阈值 0.46）不变**；下一步优先补 `DrugEntityGuard` 词缀表与剂型约束，而非调权重。
