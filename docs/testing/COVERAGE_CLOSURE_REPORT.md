# BUG-021 测试覆盖收口报告（DEC-067，2026-12-08）

> 对应缺陷：BUG-021（AI 阶段七测试覆盖缺口）。执行方案：`docs/project-management/BUG005_BUG021_FIX_PLAN.md` T1–T5。
> 口径声明：**全部为开发机单机口径**（Windows 开发机，隔离测试栈 后端 8082 / MySQL 3307 / vite 5174），不代表生产 ECS（2vCPU/1.8GB）容量。共享 MySQL 3306、IDE 8080、vite 5173、生产 101.37.241.65 全程零接触；压测 / 浸泡 / E2E 互不同时运行。

## 1. 缺口收口总览

| 原缺口（AI_TEST_REPORT §10） | 本轮处置 | 结果 | 证据 |
| --- | --- | --- | --- |
| E03 运行时数据库断连未注入（§10.1） | T1 隔离栈 + T2 三段注入 | **18/18 PASS，已收口** | `db_failover_20261208-222245.json` |
| P08 无 actuator 未采集 Hikari 内部指标（§10.3） | T3 management 段 + 采样 | **已收口**（active/idle/pending/timeout 全程采样） | `stress-resource-20261208-225810.csv` |
| 并发仅测到 20（§10.7） | T3 阶梯 20→50→100 VU | **已收口**（23539 请求 0 失败） | `k6-stress-summary-20261208-225810.json` |
| 无小时级浸泡 / 内存泄漏测试（§10.7） | T4 60 分钟浸泡 + 15s 采样 + 冷却段 | **已收口**（overallPass=true，无泄漏迹象，SSE 0 错） | `*-20261208-231012.*` |
| 前端 E2E 无自动化（§10.9） | T5 Playwright 11 spec / 20 测试 | **20/20 PASS，已收口** | `E2E_REGRESSION_20261208.md` |
| E05 工具超时仅单测覆盖（§10.2） | 不在本轮（T2 断连段留下部分证据，见 §7） | **未收口，遗留** | — |
| 100 条金标 + 30 条对抗集（§10.4） | 不在本轮（A3 / E1） | **未收口，遗留** | — |

## 2. 隔离测试栈（T1，收口前提）

- `scripts/teststack/teststack.ps1`（start / stop / status / seed）：MySQL 8.0.34 第二实例，datadir `D:\mysql\allergy-teststack`（纯 ASCII），端口 3307 仅绑 127.0.0.1；PID 认领双校验（端口持有者 + 命令行含 datadir），防杀错进程。
- 后端 8082 跑独立 jar，`DB_URL`/`SERVER_PORT`/LLM/Embedding 全部环境变量注入，零业务代码改动；`-ManagementEndpoints 'health,metrics'` 控制 actuator 暴露（默认仅 health，生产行为不变）。
- 知识基线：`sync_knowledge_from_dev.ps1` 以 `mysqldump --single-transaction` **只读**导出共享库 23 张知识表（139 药 / 120 文档 / 1245 分段 / 78 APPROVED 规则）导入隔离库；**不复制任何用户数据表**。

## 3. E03 运行时数据库断连注入（T2）

- 脚本 `scripts/verify_db_failover.ps1`；证据 `docs/ai-assistant/test-data/db_failover_20261208-222245.json`（第三轮最终版，前两轮为脚本自身缺陷修复后重跑，中间产物已删除）。
- **18/18 PASS**，三段覆盖：
  1. 前置 5 项：health UP、登录 200、药品 200、RAG 有证据、3307 端口持有者校验。
  2. `taskkill /F` 崩溃注入：health ≤30s 变 DOWN；登录 HTTP 500 + code=50001 统一 JSON 错误体（无堆栈泄露，等待时长受 Hikari connectionTimeout≈30s 约束）；带 token 药品查询 401 + code=40101（JwtAuthFilter 查库失败 fail-closed，正确安全行为）；SSE 返回受控 JSON 错误、无伪造风险结果。
  3. 重启恢复：同 datadir 重启 mysqld 后 **11s 登录恢复 200，后端 PID 全程不变**（Hikari 自动重建连接，无需重启后端）；`mysqladmin shutdown` 优雅停机路径同样覆盖并恢复。
- 如实记录：断连期间请求进不了 Agent，`toolAuditDuringOutage` 为空，不能虚构工具超时审计（E05 遗留见 §7）。

## 4. Hikari 指标 + 更高并发压测（T3）

- 明细报告：`docs/testing/LOADTEST_STRESS_20261208.md`（含实施偏差：rag 场景原假设纯 DB 路径，实测 embedQuery 每查询远程调 SiliconFlow，故先加查询向量 LRU 缓存（1024 条，仅 REMOTE 非 fallback）再压测；pom 0.10.10→0.10.11，mvn 286/286）。
- 运行窗口 2026-12-08 22:58:13–23:03:47，k6 v2.4.0，**exit=0 全阈值通过**：
  - **23539 请求 0 失败（0.00%）、46913 断言 100%、23538 迭代 0 中断**（drug 11777 / rag 11598 / SSE 163）。
  - drug p95 总体 **9.99ms**（20/50/100 VU 稳态段 8.45 / 9.42 / 10.14ms）；rag p95 总体 **21.95ms**（21.91 / 21.46 / 22.24ms）；SSE p95 **2.87s**、22366 个 data 事件、**0 错误**（163 次真实 DeepSeek 调用全部完整收束）。
  - 资源（66 采样点）：RSS 586.2 → 峰值 **784.1MB**；MySQL Threads_connected 恒 **11**；**Hikari active 峰值 3/10、idle 最低 7、pending 全程 0、timeout 全程 0**。
- 结论：100 VU（≈200 req/s/场景）下连接池远未饱和（服务时间 6–14ms，理论需 1.3–2.9 连接与实测吻合）；「池满排队」在本负载模型下未出现，为实测结论而非推测。

## 5. 60 分钟浸泡（T4）

- 明细报告：`docs/testing/LOADTEST_SOAK_20261208.md`。脚本 `scripts/loadtest/k6_soak.js` + `run_soak.ps1`（15s 采样 + 60s 冷却 + 自动判读）。
- 运行窗口 2026-12-08 23:10:13 → 2026-12-09 00:10:35（k6 60min，采样 61.35min / 244 点），恒定 drug 2 VU + rag 2 VU + SSE 1 VU（低负载稳定性口径），后端 PID 38744 全程不变。
- **k6 exit=0，overallPass=true，四项判据全过**：
  - **1551 请求 0 失败、2997/2997 断言、1550 迭代 0 中断**（drug 722 / rag 725 / SSE 103）；h1/h2 分半失败率均 **0.00%**，无随时间劣化（drug p95 11.80→12.19ms、rag p95 48.85→52.35ms）。
  - **RSS 无泄漏迹象**：峰值 778.5MB，后 30min 均值 588.69MB **低于**前 30min 762.23MB，斜率 −3.918MB/min（JVM 堆回收），冷却段尾部 534.2MB。
  - **Hikari pending/timeout 全程 0**，MySQL Threads_connected 恒 **11**，冷却段 active/pending 均值 0 回基线；后端日志 ERROR 行累计 **0**。
  - **SSE 103 次真实 DeepSeek 调用全部完整收束**，13832 个 data 事件，客户端错误 **0**，p95 2.84s。
- 如实说明：15s 采样捕捉不到瞬时 Hikari active 峰值（以 T3 的 5s 采样峰值 3/10 为准）；浸泡为低负载稳定性口径，非「100 VU 持续 1 小时」组合。

## 6. 前端自动化 E2E（T5）

- 明细报告：`docs/testing/E2E_REGRESSION_20261208.md`。@playwright/test ^1.65.2，channel:'chrome' headless（复用本机 Chrome 零下载），workers=1、retries=0、零 skip。
- `frontend/playwright.config.js` + `frontend/e2e/`（helpers + 11 spec / 20 测试）；`npm run test:e2e` 一键复跑（webServer 自动起/复用 vite 5174）。
- 最终全量 **20/20 PASS（48.1s，2026-12-08 22:47 轮）**；vitest **79/79** 无回归。首轮 15/20，5 个失败均为测试侧问题（意图路由确定性 / strict mode 双关闭按钮 / redirect 编码断言 / addInitScript 重复注入 / 规则查重可重复性），**未发现产品缺陷**，逐项根因与修复见明细报告 §4。
- 覆盖：认证 5、建档协议 2、管理端守卫 3、档案与家属邀请全链路 2、查药筛查（规则引擎 HIGH 权威展示）1、用药/反应记录 1、常见药品真实图片 1、AI 助手真实 SSE+证据卡+话题门禁 2、管理端药品/规则审核/对话审计 3。
- 数据影响：全部写入仅发生在 3307 隔离库；用例内删除闭环清理，管理端无删除接口的药品/规则以停用/驳回态留库可辨识。

## 7. 遗留缺口与已知限制（如实登记，不视为已收口）

1. **E05 工具超时集成触发**：仍未在真实接口构造稳定超时（T2 断连段请求进不了 Agent，无工具审计可采）；现有覆盖为单测 + DEC-056 生产偶发超时的真实审计取证（会话 31 KNOWLEDGE_SEARCH FAILED 3485ms）。
2. **金标 v3（100 条）+ 对抗集（30 条）**：未建设，留 A3 / E1（`AI_GAP_CLOSURE_PLAN.md`、`AI_CAPABILITY_ROADMAP.md`）。
3. **压测负载模型限制**：每 VU sleep 0.5s 限制发压速率；rag 稳态走查询缓存，未覆盖「缓存未命中 + 远程 embedding」高并发路径（受 SiliconFlow 限流约束）；SSE 问题取知识库内、回答较短，长回答 / 外部增强路径并发未覆盖；浸泡为 5 VU 低负载稳定性口径，「100 VU 持续 1 小时」组合未测。
4. **E2E 矩阵限制**：单 worker 串行、仅 Chrome；2 个真实 DeepSeek 用例依赖外网与配额；证据卡断言依赖意图路由确定性。
5. **生产容量**：全部数字为开发机口径，生产压测与分布式容量验证未做（不在本轮）。

## 8. 证据索引

| 文件 | 内容 |
| --- | --- |
| `docs/ai-assistant/test-data/db_failover_20261208-222245.json` | T2 断连注入 18 项断言明细 |
| `docs/ai-assistant/test-data/loadtest/k6-stress-summary-20261208-225810.json` | T3 k6 汇总 |
| `docs/ai-assistant/test-data/loadtest/stress-resource-20261208-225810.csv` | T3 资源采样 66 行 |
| `docs/ai-assistant/test-data/loadtest/stress-run-20261208-225810.json` | T3 运行元信息（PID 38744、exit=0） |
| `docs/testing/LOADTEST_STRESS_20261208.md` | T3 明细报告 |
| `docs/ai-assistant/test-data/loadtest/k6-soak-summary-20261208-231012.json` | T4 k6 汇总（分半指标 + 阈值判定） |
| `docs/ai-assistant/test-data/loadtest/soak-resource-20261208-231012.csv` | T4 资源采样 244 行 |
| `docs/ai-assistant/test-data/loadtest/soak-analysis-20261208-231012.json` | T4 自动判读（overallPass=true） |
| `docs/testing/LOADTEST_SOAK_20261208.md` | T4 明细报告 |
| `docs/testing/E2E_REGRESSION_20261208.md` | T5 明细报告 |
| `scripts/teststack/`、`scripts/verify_db_failover.ps1`、`scripts/loadtest/` | 可复跑脚本 |
