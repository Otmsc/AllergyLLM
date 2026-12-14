# 回归测试记录：RAG 六项优化实施（DEC-047，2026-12-06）

> 版本：后端 **0.10.4 → 0.10.5**（本地构建，未提交 Git、未部署，生产仍 0.8.0）。
> 环境：Windows 开发机，`backend/target/allergy-platform-0.10.5.jar` 于 8081 运行（`backend/.run/start-8081.ps1`），
> 本机 MySQL 8.0.34 `allergy_llm`；RAG 状态实测 `LOCAL_HASH / local-hash-ngram-v1 / 512 维`，
> APPROVED 文档 **120** 篇 / 分段 **1245** / 知识来源 160 / 词典 1216 词条。
> 依据：`docs/ai-assistant/AI_RAG_OPTIMIZATION_PLAN.md`（DEC-046 构思）六项限制的最优方案实施。

## 1. 单元测试（mvn test）

- 结果：**247/247 通过**（surefire XML 汇总：43 个测试类，failures=0 / errors=0 / skipped=0；基线 233 + 新增 14）。
- 新增用例：
  - `Bm25RetrieverWarmupTest`（3 条）：预热构建、重建期间旧索引可服务、构建完成原子替换。
  - `RagIndexWarmupListenerTest`（3 条）：ApplicationReadyEvent 触发、开关禁用不预热、异常不影响启动。
  - `PdfDocumentParserTest`（5 条）：无 OCR 配置时扫描件明确报错；外部 OCR 命令 stub 走通（Windows `cmd /c type`）；
    OCR 输出低于每页 50 字符阈值报错；命令超时 destroyForcibly；文本型 PDF 不触发 OCR。
  - `ConflictDetectorTest`（+3 条）：来源权威分级与日期标注、同药多 DRUG_LABEL 版本提示、未检出冲突不追加提示。
- 日志：`backend/.run/dec047-mvn-test.log`（.run 目录不入 Git）。

## 2. 固定测试集 v1 回归（20 条，预热效果验证）

- 命令：`scripts/evaluate_rag.ps1 -BaseUrl http://127.0.0.1:8081`；报告 `docs/ai-assistant/test-data/rag_eval_results.json`。
- 结果：**20/20 通过**，Recall@5=1.0、MRR=1.0、准确率=1.0。
- 延迟：**Avg=189.8ms / P95=286ms / Max=327ms**（DEC-045 同集同机 P95=793ms）。
  改善来自 BM25 启动预热（方案 3A）：首查不再承担 0.4–0.7s 全量索引重建。
- 分类别全部 1.0（精确药名/商品名/同义词/口语化/多药混合/成分/专业术语/矛盾证据/拒答）。

## 3. 独立金标测试集 v2（60 条，本轮新建，方案 2）

- 测试集：`docs/ai-assistant/test-data/rag_testset_v2.json`（V2-01~60，9 类别，先标注后冻结，不为通过率改金标）。
- 评测脚本增强：`evaluate_rag.ps1` 新增 forbiddenTerms（top1 文档文本负向断言）与 byCategory 分类别报表。
- 命令：`scripts/evaluate_rag.ps1 -TestSet docs/ai-assistant/test-data/rag_testset_v2.json -Output docs/ai-assistant/test-data/rag_eval_results_v2.json`。
- 总体：**55/60 通过（91.67%）**，Recall@5=**0.96**、MRR=**0.8807**；Avg=121.3ms / **P95=156ms** / Max=225ms。

| 类别 | 通过 | Recall@5 | MRR / 拒答正确率 |
| --- | --- | --- | --- |
| 精确药名（10） | 10/10 | 1.0 | MRR 1.0 |
| 品牌别名（8） | 8/8 | 1.0 | MRR 1.0 |
| 科普知识（13） | 13/13 | 1.0 | MRR 0.9103 |
| 多药联合（4） | 4/4 | 1.0 | MRR 1.0 |
| 子串陷阱（5） | 5/5 | 1.0 | MRR 1.0 |
| 新版说明书（4） | 4/4 | 1.0 | MRR 0.55 |
| 矛盾证据（2） | 2/2 | - | 冲突检出 2/2 |
| 口语化症状（6） | **4/6** | 0.6667 | MRR 0.5 |
| 应拒答（8） | **5/8** | - | 拒答正确率 0.625 |

### 3.1 五个失败用例根因（DB 取证，均为真实检索缺陷，如实登记不掩盖）

| 用例 | 问题 | 现象 | 根因 |
| --- | --- | --- | --- |
| V2-21 | 吃完虾身上起疹子怎么办 | docs=0，insufficient=true | allergen 表有单字「虾」(id=10)，但 KnowledgeDictionary 刻意过滤 matchKey<2 词条（防单字误命中守卫）；BM25 二元组「虾身」不匹配「虾蟹」。哈希向量无泛化能力 |
| V2-23 | 吃桃子嘴巴痒是为什么 | top1=常见过敏原总览（doc159），未命中 OAS 专题（doc168） | DB 核实 doc168 正文无「桃子」二元组（只有单字「桃」），doc159 含「桃子」；词面检索按证据命中排序属预期行为，语义缺口待 Embedding |
| V2-51 | 司美格鲁肽的用法用量 | insufficient=false，误召回 5 篇（top1 吲哚美辛） | 库外药名无实体命中时，「用法用量」等通用词 BM25 仍高分召回；insufficient() 要求 topScore<0.30 不满足 |
| V2-53 | 帕博利珠单抗有什么不良反应 | insufficient=false，误召回 1 篇（药物过敏 vs 不良反应科普） | 同上，「不良反应」通用词命中 |
| V2-54 | 利妥昔单抗注射液怎么用 | insufficient=false，误召回 1 篇（胰岛素注射液说明书） | 同上，「注射液」通用词命中 |

- 曾考虑「无实体命中→一律 insufficient」守卫，但会误伤「常见过敏原有哪些」类科普提问（DEC-037 已修复的行为），**放弃该 hack**。
- 处置：登记 **BUG-045（P2，库外药名精度缺口）**、**BUG-046（P3，单字过敏原/口语症状召回缺口）**；
  根治路径为语义 Embedding（方案 1A，待 Key）+ 库外药名守卫的精细化设计。
- 医疗安全边界说明：RAG 接口误召回不直接产生风险结论；Agent 层药品事实仍证据唯一 + M09 拒答护栏，
  风险判定只出自规则引擎，本缺口不构成 P0/P1 医疗安全事件。

## 4. 冲突检测保守增强（方案 4 第一步）

- ConflictDetector 冲突提示新增：来源权威分级（REGULATORY_LABEL→监管来源 / OFFICIAL_DATABASE→官方数据库 /
  PUBLIC_DATABASE→公开资料 / MANUAL_REVIEW→人工整理）+ 发布/修订日期 + 版本号；
  同药多 DRUG_LABEL 版本差异提示仅在 detected=true 时追加。**仍提示非裁决**，不自动判断哪份说明书正确。
- 验证：ConflictDetectorTest 新增 3 条单测通过；v2 矛盾证据类 V2-59/60 真实接口冲突检出 2/2。
- 剂量/规格/禁忌人群维度本轮**不做**：多规格合法差异误报风险高，需先设计保守规则（见优化方案文档 §4）。

## 5. 扫描 PDF OCR 分支（方案 5，接口完成，真实引擎待环境）

- PdfDocumentParser：提取文本低于每页 50 字符阈值且 `RAG_OCR_ENABLED=true` 时走外部 OCR 命令
  （`RAG_OCR_COMMAND` 含 `{file}` 占位；临时 PDF + stdout 重定向临时文件避免管道死锁；超时 destroyForcibly）。
- OCR 产物 metadataJson 标记 `ocr=true` + ocrNote，上传日志 warn 留痕；**人工审核标准不放松**。
- `scripts/ocr_pdf.py`：PaddleOCR 3.x predict + 2.x 兜底封装。
- 验证：5 条单测以 stub 命令验证分支贯通（见 §1）。**真实 PaddleOCR 引擎未验证**：
  本机 Python 3.15 无 paddle wheel，需 Python 3.10–3.12 环境后按 `scripts/ocr_pdf.py` 头部说明安装复测。
  默认 `RAG_OCR_ENABLED=false`，现网行为不变（扫描件仍明确报错）。

## 6. 语义 Embedding 一键启用脚本（方案 1A，待 Key）

- `scripts/enable_semantic_embedding.ps1`：参数传 Key（仅进程环境变量，不落盘）→ 停旧 8081 java →
  起 0.10.5 jar → login 探测就绪 → `POST /api/admin/rag/reindex` 全量重嵌入 → v1+v2 双测试集评测
  （输出 rag_eval_semantic_v1/v2.json）。
- **未真实执行**：无 Embedding API Key。当前评测仍为 LOCAL_HASH 口径，语义收益未验证，不得宣称已升级。

## 7. 并发压测（方案 6，k6 v2.4.0，真实数据）

- 工具与脚本：k6 v2.4.0（windows-amd64，`backend/.run/k6/`，不入 Git）；
  `scripts/loadtest/k6_rag.js` 三场景 ramping-vus + `scripts/loadtest/run_loadtest.ps1`（每 5s 采样 java RSS 与 MySQL Threads_connected）。
- 场景：drug_query（0s 起，1→5→20 VU，60s）、rag_search（70s 起，同梯度）、sse_chat（140s 起，1→3→5 VU，真实调用 DeepSeek，选知识库内问题避免消耗外部搜索配额）。
- 执行：2026-12-06 00:48–00:51，8081（0.10.5 jar），总时长 **3m20.7s**，**1939 次迭代 0 中断**。
- 原始数据：`docs/ai-assistant/test-data/loadtest/k6-summary-20261206-004800.json`、`resource-20261206-004800.csv`；
  运行日志 `backend/.run/dec047-loadtest.log`。

| 指标 | 实测 | 阈值 | 结论 |
| --- | --- | --- | --- |
| checks | **3826/3826（100%）** | - | 通过 |
| http_req_failed | **0 / 1940（0%）** | <2% | 通过 |
| 药品查询延迟 | avg=12.42ms / **p95=16.06ms** / max=211.36ms | p95<3000ms | 通过 |
| RAG 检索延迟 | avg=95.07ms / **p95=118.67ms** / max=136.54ms | p95<5000ms | 通过 |
| SSE 完整回答耗时 | avg=2.25s / **p95=3.37s** / max=4.40s | p95<60s | 通过 |
| SSE 错误 | **0**（事件共 7108 个，全部正常收束） | <3 | 通过 |
| 后端 RSS | 716.5–**913.3MB**（38 个采样点，峰值出现在 SSE 阶段） | 观察项 | 无持续增长失控 |
| MySQL Threads_connected | 全程稳定 **11**（HikariCP 池复用，无连接泄漏迹象） | 观察项 | 正常 |

- 迭代分布：drug_query 1013 / rag_search 874 / sse_chat 52（由 checks 与总迭代数核算）。
- **k6 exit=0，全部阈值通过**。SSE 52 轮并发会话零误报中断（BUG-027 修复在并发下保持）。
- 口径声明：开发机单机、20 VU 峰值、3 分 20 秒短程；**不代表生产 1.8GB 共享服务器容量**，未做小时级浸泡；
  HikariCP active/pending 内部指标未采集（actuator 未暴露该端点，BUG-021 承接）。
- 踩坑：run_loadtest.ps1 首版 `-ArgumentList` 中字符串拼接未加括号被 PS 解析为独立参数（Cannot bind parameter 'InitializationScript'），
  加括号修复后重跑成功；脚本缺陷不涉及业务代码。

## 8. 已知限制与后续工作

1. 全部评测仍为本地哈希向量口径；语义 Embedding 接入后 v1/v2 必须重测（脚本已备好）。
2. v2 五个失败用例如实保留（BUG-045/046），金标已冻结。
3. OCR 真实引擎、语义 Embedding 真实启用均待环境/Key，本轮只交付代码与脚本并验证分支逻辑。
4. 压测为开发机单机口径，不代表生产 1.8GB 共享服务器容量；生产压测需用户事先确认。

## 9. 结论

- 单测 247/247、v1 回归 20/20（P95 793→286ms）、v2 新集 55/60 如实登记；冲突增强与 OCR 分支单测通过。
- 无 P0/P1 问题；新登记 BUG-045（P2）/BUG-046（P3）均为检索精度缺口，不触碰规则引擎权威与医疗安全红线。
- **未提交 Git、未部署**；IDE 8080 需 Rebuild 后重启加载 0.10.5。
