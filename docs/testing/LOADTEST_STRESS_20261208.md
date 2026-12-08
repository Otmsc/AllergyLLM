# 更高并发压测回归记录（DEC-067 T3，2026-12-08）

## 1. 范围与环境

- 对应缺口：BUG-021 / `docs/testing/AI_TEST_REPORT.md` §10.3（Hikari 连接池行为未实测）、§10.7（并发上限未探）。
- 被测系统：隔离测试栈后端 8082（jar **0.10.11**，bge-m3 语义向量，`MANAGEMENT_ENDPOINTS=health,metrics`）→ MySQL 3307（知识基线 139 药 / 120 文档 / 1245 分段 / 78 APPROVED 规则）。共享 3306、IDE 8080、生产全程零接触。
- 工具：k6 v2.4.0（`backend/.run/k6/`，不入 Git）；脚本 `scripts/loadtest/k6_stress.js` + `run_stress.ps1`（DEC-047 的 `k6_rag.js`/`run_loadtest.ps1` 冻结未动，基线可比）。
- 口径声明：**开发机单机口径**（Windows 开发机，非生产 ECS 2vCPU/1.8GB），不代表生产容量。
- 运行命令：`scripts/teststack/teststack.ps1 start -ManagementEndpoints 'health,metrics'` 后 `& .\scripts\loadtest\run_stress.ps1`。

## 2. 代码改动（随本包提交）

| 文件 | 改动 | 说明 |
| --- | --- | --- |
| `backend/.../rag/embedding/EmbeddingService.java` | 查询向量有界 LRU 缓存（1024 条，≈4MB 上限） | **只缓存 REMOTE 非 fallback 结果**，降级哈希不入缓存（防 BUG-060 混检口径）；模型进程内固定无需失效 |
| `backend/.../EmbeddingServiceTest.java` | +3 单测 | 缓存命中只调一次远程；fallback 不入缓存（3 次 thenThrow 耗尽重试后 thenReturn，verify times(4)）；无远程时本地路径不变 |
| `backend/src/main/resources/application.yml` | +management 段 | `include: ${MANAGEMENT_ENDPOINTS:health}`，默认仅 health，**生产行为不变**（application-prod.yml 本就仅 health） |
| `backend/pom.xml` | 0.10.10 → **0.10.11** | mvn 全量回归 **286/286 PASS BUILD SUCCESS**（22:57:19，日志 backend/.run/mvn-t3.log） |
| `scripts/teststack/teststack.ps1` | 默认 Jar 参数同步 0.10.11 | 无其他行为变化 |

**实施偏差（如实记录）**：原方案假设 rag 场景为"纯 DB/缓存路径"，实测 `embedQuery` 无缓存、每次查询都远程调用 SiliconFlow embedding API，100 VU 会打爆外部 API 且测的不是本系统容量。故新增查询向量 LRU 缓存后再压测；预热 6 条查询填缓存，稳态 rag 为 BM25+向量快照+DB 路径。SecurityConfig 无需改动：JwtAuthFilter 覆盖全路径，admin Bearer 即可访问 `/actuator/metrics`（实测验证）。

## 3. 压测设计

- 时间轴 330s：drug 0–115s、rag 125–240s、sse 250–330s；drug/rag 阶梯 20→50→100 VU（各 25s 稳态窗），SSE 5→10 VU。
- 稳态窗按 `RUN_START_MS` 打 stage 标签（vu20/vu50/vu100），ramp 段不计分阶段阈值；每 VU sleep 0.5s（单 VU ≈2 req/s）。
- SSE 真实调用 DeepSeek，问题全部取知识库内（避免外部搜索配额）；普通 http.post 读到流结束，断言 status 200 + 有 data 事件 + 无 error 事件。
- 阈值（沿用 DEC-047 口径）：失败率<2%；drug p95<3s、rag p95<5s（总体+各稳态段）；SSE p95<60s、错误<3。
- 资源采样：每 5s 记录 RSS / 隔离库 Threads_connected / Hikari active/idle/pending/timeout（admin token 访问 actuator）。

## 4. 结果（真实数字，2026-12-08 22:58:13–23:03:47）

**k6 exit=0，全部阈值通过；23539 请求 0 失败（0.00%），46913 断言 100% 通过，23538 迭代 0 中断。**

| 场景 | 迭代数 | avg | p95（总体） | p95 vu20 | p95 vu50 | p95 vu100 | max |
| --- | --- | --- | --- | --- | --- | --- | --- |
| drug_query | 11777 | 6.64ms | **9.99ms** | 8.45ms | 9.42ms | 10.14ms | 82.42ms（ramp 段） |
| rag_search | 11598 | 14.31ms | **21.95ms** | 21.91ms | 21.46ms | 22.24ms | 40.68ms |
| sse_chat | 163 | 2.32s | **2.87s** | — | — | — | 3.52s |

- SSE：22366 个 data 事件，**0 错误**；163 次真实 DeepSeek 调用全部完整收束。
- 资源曲线（66 个采样点）：RSS 586.2 → 峰值 **784.1MB**（低于 DEC-047 的 913.3MB）；MySQL Threads_connected 恒 **11**（池 10 + 采样 1）。
- **Hikari 排队曲线：active 峰值 3/10、idle 最低 7、pending 全程 0、timeout 全程 0。**

## 5. 结论与解释

1. 100 VU（≈200 req/s/场景）下连接池**远未饱和**：drug 平均服务时间 6.6ms、rag 14.3ms，理论所需并发连接 ≈ 吞吐×服务时间 ≈ 1.3–2.9，与实测 active 峰值 3 吻合。"池满排队"在本负载模型下未出现，这是实测结论而非推测。
2. rag p95 21.95ms 显著低于 DEC-047 的 286ms：查询向量命中 T3 LRU 缓存（省去 ~200ms 远程 embedding）+ BM25 已预热，稳态为 DB/缓存路径，符合方案设计。
3. 失败率 0、SSE 0 错、无中断：并发 100 VU 下功能正确性无回归。

## 6. 已知限制

- 每 VU sleep 0.5s 限制了发压速率；要真正压出 Hikari 排队需去 sleep 或构造慢查询，本轮未做（如实记录，不虚构"池满"数据）。
- RAG 稳态走查询缓存，未覆盖"缓存未命中+远程 embedding"的高并发路径（该路径受 SiliconFlow 限流约束，属外部依赖）。
- SSE 问题取知识库内、回答较短（p95 2.87s），长回答/外部增强路径的并发表现未覆盖。
- 开发机单机口径；生产容量需另行评估（不在本轮）。

## 7. 证据文件

- `docs/ai-assistant/test-data/loadtest/k6-stress-summary-20261208-225810.json`（k6 汇总）
- `docs/ai-assistant/test-data/loadtest/stress-resource-20261208-225810.csv`（66 行资源采样）
- `docs/ai-assistant/test-data/loadtest/stress-run-20261208-225810.json`（运行元信息：PID 38744、起止时间、exit=0）

## 8. 踩坑（本轮真实发生）

- k6 v2.4 `--summary-export` 的指标数值**直接挂在 metric 对象下**（`metrics.drug_latency.'p(95)'`），没有 `.values` 包装层；按旧假设取值全空。`run_soak.ps1` 自动判读已同步修正。
- 嵌套 `powershell -NoProfile -File`（PS 5.1）按 ANSI 读 UTF-8 无 BOM 脚本导致中文乱码解析错误；必须在外层 shell 直接 `& .\scripts\...ps1` 调用。
- `-ManagementEndpoints health,metrics` 不加引号会被 PS 解析成数组报参数转换错；必须 `'health,metrics'`。
