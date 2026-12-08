# 60 分钟浸泡测试报告（DEC-067 T4，BUG-021 小时级稳定性缺口）

> 运行 stamp：`20261208-231012`。k6 窗口 **2026-12-08 23:10:13 → 2026-12-09 00:10:35**（60 分钟），资源采样延续至 00:11:35（含 60s 冷却段，共 61.35 分钟 / 244 个采样点）。
> 口径声明：**开发机单机口径**（Windows 开发机，隔离测试栈：后端 8082 jar 0.10.11 / MySQL 3307 第二实例 / bge-m3 语义 Embedding / MANAGEMENT_ENDPOINTS=health,metrics）。不代表生产 ECS（2vCPU/1.8GB）容量。共享 MySQL 3306、IDE 8080、vite 5173、生产 101.37.241.65 全程零接触；与压测（T3）、E2E（T5）互不同时运行。
> 对应缺口：`AI_TEST_REPORT.md` §10.7「短时采样（分钟级），未做小时级浸泡/内存泄漏测试」。

## 1. 结论

**overallPass = true，k6 exit = 0（全部阈值通过），四项判据全部通过**：

| 判据（run_soak.ps1 自动判读） | 阈值 | 实测 | 结果 |
| --- | --- | --- | --- |
| 完整运行 | sampledMinutes ≥ 59 | 61.35 min | PASS |
| 内存泄漏嫌疑 | 后 30min RSS 斜率 > 0.5MB/min **且** 后 30min 均值 − 前 30min 均值 > 30MB 才判疑似 | 斜率 **−3.918MB/min**；后 30min 均值 588.69MB **低于**前 30min 762.23MB（差 −173.54MB） | **无泄漏迹象** |
| 连接池 | 后 30min pending 峰值 ≤ 前 30min 峰值 + 1；冷却段 pending 均值 ≤ 0.5、active 均值 ≤ 1 | pending 前/后 30min 峰值均 **0**；timeout 全程 **0**；冷却段 active/pending 均值均 **0** | PASS |
| 失败率 | h1、h2 均 < 2% 且 h2 ≤ h1 + 1pp | h1 = **0.00%**（777 请求）、h2 = **0.00%**（773 请求） | PASS |
| SSE | 客户端错误计数 < 1 | **0 错误** / 13832 个 data 事件 / 103 次完整收束 | PASS |

## 2. 运行配置

- 脚本：`scripts/loadtest/k6_soak.js`（k6 v2.4.0）+ `scripts/loadtest/run_soak.ps1`（admin 登录 → metrics 检查 → 预热 → 15s 采样 Job → k6 → 60s 冷却 → 自动判读写盘）。DEC-047 基线脚本与 T3 压测脚本冻结未动。
- 场景：**drug 2 VU + rag 2 VU + SSE 1 VU，恒定负载 60 分钟**（vus_max=5）。浸泡目的是长时间稳定性/泄漏观察，采用低负载（≈0.43 迭代/s），不是最大吞吐容量测试（容量结论见 T3 压测报告）。
- SSE 问题全部取自知识库内（真实 DeepSeek 调用），每迭代间 sleep 限制发压速率。
- k6 阈值：http_req_failed rate < 2%（总体 + h1/h2 分半）；drug p95 < 3s、rag p95 < 5s（总体 + 分半）；SSE p95 < 60s；sse_errors count < 1。**exit=0，全部未触发**。
- 采样：每 15s 记录进程 RSS（后端 **PID 38744 全程不变**，无重启）、MySQL Threads_connected、Hikari active/idle/pending/timeout（actuator metrics）、后端日志 ERROR 行累计。

## 3. k6 结果（证据：k6-soak-summary-20261208-231012.json）

- **1551 个 HTTP 请求 0 失败（0.00%）**（含 1 次 setup 登录）；**2997/2997 断言通过**（drug status/code 722×2、rag status/code 725×2、sse complete 103）；**1550 次迭代**（drug 722 / rag 725 / SSE 103），k6 未报告任何中断迭代。
- 前半程（h1，0–30min）777 请求 0 失败；后半程（h2，30–60min）773 请求 0 失败——**无随时间劣化**。

| 指标 | 总体 | h1（前 30min） | h2（后 30min） | 阈值 |
| --- | --- | --- | --- | --- |
| drug p95 | **12.00ms** | 11.80ms | 12.19ms | < 3000ms |
| drug avg / max | 8.54ms / 54.66ms | — | — | — |
| rag p95 | **51.27ms** | 48.85ms | 52.35ms | < 5000ms |
| rag avg / max | 27.04ms / 293.25ms | — | — | — |
| SSE p95 | **2.84s** | — | — | < 60s |
| SSE avg / max | 2.29s / 3.38s | — | — | — |

- h1→h2 延迟漂移：drug p95 +0.39ms、rag p95 +3.49ms，均在毫秒级噪声范围，无持续上升趋势。
- SSE：**103 次真实 DeepSeek 调用全部完整收束**（meta→delta*→done），13832 个 data 事件，客户端错误 **0**；累计接收 ≈9.6MB。

## 4. 资源与连接池（证据：soak-resource-20261208-231012.csv，244 采样点）

- **RSS**：起始 776.0MB → 峰值 **778.5MB** → 30min 处平台 742.6–742.7MB → 后 30min 均值 **588.69MB**（JVM 堆回收，G1 逐步归还内存）→ 冷却段尾部 **534.2MB**。前 30min 均值 762.23MB，后 30min 斜率 **−3.918MB/min**——内存不升反降，无泄漏迹象。
- **MySQL Threads_connected：全程恒 11**（244 个采样点无一例外），无连接泄漏。
- **Hikari**：pending 全程 **0**、timeout 全程 **0**；采样点 idle 恒 10（满池空闲）。15s 采样间隔下 active 采样值均为 0——低负载 + 毫秒级服务时间使瞬时占用大概率落在采样间隙，**瞬时 active 峰值以 T3 压测 5s 采样为准（峰值 3/10）**，此处如实说明采样粒度限制。
- **后端日志 ERROR 行累计：全程 0**。
- **冷却段（k6 结束后 60s）**：active 均值 0、pending 均值 0，连接池回基线，无残留排队。

## 5. 已知限制（如实登记）

1. 开发机单机口径，生产 ECS 容量与长时间稳定性未验证（不在本轮，不部署）。
2. 浸泡为 **5 VU 低负载稳定性口径**（≈0.43 迭代/s），不是高负载浸泡；「100 VU 持续 1 小时」的组合未测（T3 已验证 100 VU 短时全阈值通过）。
3. 15s 采样粒度捕捉不到瞬时 Hikari active 峰值（见 §4 说明）。
4. rag 稳态走查询向量 LRU 缓存（T3 预热），「缓存未命中 + 远程 embedding」路径未覆盖（受 SiliconFlow 限流约束）。
5. SSE 问题取知识库内、回答较短；长回答 / CRAG 外部增强路径的长时间并发未覆盖。
6. RSS 下降为 JVM 堆回收行为；判据为「斜率 + 均值差」双条件，不要求单调，也不以单一时刻值下结论。

## 6. 证据文件

| 文件 | 内容 |
| --- | --- |
| `docs/ai-assistant/test-data/loadtest/k6-soak-summary-20261208-231012.json` | k6 汇总（7316B，含分半指标与阈值判定） |
| `docs/ai-assistant/test-data/loadtest/soak-resource-20261208-231012.csv` | 资源采样 244 行（RSS/MySQL/Hikari/ERROR 行） |
| `docs/ai-assistant/test-data/loadtest/soak-analysis-20261208-231012.json` | 自动判读结果（overallPass=true，1128B） |
| `scripts/loadtest/k6_soak.js`、`scripts/loadtest/run_soak.ps1` | 可复跑脚本（判读口径内嵌于 run_soak.ps1） |

关联报告：`LOADTEST_STRESS_20261208.md`（T3 高并发）、`COVERAGE_CLOSURE_REPORT.md`（BUG-021 收口总览 §5）。
