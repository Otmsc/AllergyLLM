# BUG-005 / BUG-021 修复执行方案（DEC-066，纯构思未实施）

> 日期：2026-12-08。基线：生产=本地=0.10.10（mvn 283/283、vitest 79/79）。
> 本文把 DEC-059《AI_GAP_CLOSURE_PLAN》A4/D6 与 DEC-060《AI_CAPABILITY_ROADMAP》E2 的粗粒度构思细化为可执行方案，编号沿用其体系（T1–T5 对应 D6/E2，T6/T7 对应 A4 的 BUG-005 部分）。
> 状态：**全部未实施**。按 SKILL §1b，经用户确认后方可开工；每个工作包完成后按 §1c 落档并按 §〇.7 提交推送。

## 〇、范围与环境事实

### 本轮范围（7 个工作包）

| 包 | 内容 | 对应缺口 |
| --- | --- | --- |
| T1 | 隔离测试栈（第二 MySQL 实例 + 独立后端 + 独立 vite） | BUG-021 E03 的前置（共享库不可动） |
| T2 | E03 运行时数据库断连注入（崩溃/恢复/优雅停机三段） | BUG-021 / AI_TEST_REPORT §10.1 |
| T3 | Hikari 指标暴露与采集 + 更高并发压测（20→50→100 VU） | BUG-021 / §10.3、§10.7 |
| T4 | 小时级浸泡测试（60 分钟低负载长稳） | BUG-021 / §10.7 |
| T5 | 前端 Playwright E2E（10–12 个 spec） | BUG-021 / §10.9 |
| T6 | 正式 SRS（含权限矩阵附录） | BUG-005 / PROJECT_PROGRESS §5.1 |
| T7 | 文字用例描述 + 系统级架构图（含模块划分页） | BUG-005 / §5.1–5.2 |

### 明确不在本轮（仍登记遗留）

- 金标 v3 扩充 100 条 + 对抗 30 条（A3，标注工时 1–2 天，另行启动）。
- E05 工具超时的真实接口集成触发（现单测覆盖；T2 断连场景会顺带记录工具失败的实测行为，但不承诺构造稳定超时）。
- 课程报告整合、答辩 PPT、演示脚本（BUG-010）。
- 全部测试为**开发机口径**，不碰生产、不部署、不做生产压测。

### 环境事实（2026-12-08 本轮命令实证）

| 事实 | 结论 |
| --- | --- |
| Docker | **本机未安装**（`docker` 命令不存在）→ DEC-059 D6「本机 Docker 起 MySQL」假设不成立，改用本机 mysqld 第二实例 |
| MySQL 二进制 | `D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin\mysqld.exe` / `mysql.exe` 存在；共享实例 127.0.0.1:3306 有其他项目在用，**全程不动** |
| k6 | `backend/.run/k6/k6-v2.4.0-windows-amd64/k6.exe` 存在（git 忽略目录） |
| drawio | `D:\draw\draw.io\draw.io.exe`（DEC-046/051 已用其 CLI 真实导出 ER PNG） |
| actuator | 依赖已在 pom.xml；application-prod.yml 仅暴露 health；dev application.yml 无 management 段（默认仅 health）；SecurityConfig 仅放行 `/actuator/health` |
| 配置可覆盖 | `DB_URL`、`SERVER_PORT`、`LLM_*`、`AI_EMBEDDING_*` 均环境变量注入，隔离栈**零代码改动**即可指向独立库 |
| Playwright | frontend/package.json 无此依赖；DEC-054/057/058 有「Playwright + 本机 Chrome 无头」真实浏览器巡检先例 |
| 端口约定 | IDE 后端 8080、vite 5173 不碰；隔离栈用 **MySQL 3307 / 后端 8082 / vite 5174** |
| 测试账号 | user/123456、admin/123456（仓库脚本既有口径，仅种入隔离库） |
| 页面清单 | 路由实证：10 用户视图（login/consent/profile/search/common-drugs/assistant/drugs/:id/candidates/result/:id/records）+ 7 管理页面（overview/users/drugs/rules/medications/reference/conversations） |

## T1. 隔离测试栈（基础，T2/T3/T4/T5 复用）

- **方案**：一个脚本管理「第二 MySQL 实例 + 独立后端 + 独立 vite」的起停与种子：
  1. `mysqld --initialize-insecure --datadir=backend/.run/teststack/mysql-data`（root 空密码、仅绑定 127.0.0.1，目录在 git 忽略区）。
  2. `mysqld --port=3307 --bind-address=127.0.0.1 --datadir=...` 独立进程启动，记录 PID 到 `backend/.run/teststack/mysql.pid`；stop 只杀自己记录的 PID。
  3. 种子：`deploy/init/01-schema.sql` + `deploy/migrations/V002–V009` + `deploy/seed/knowledge_data.sql.gz`（139 药/120 文档/78 规则全量知识）+ 测试账号（复用 `deploy/scripts/init-accounts.sh` 的账号口径，Windows 用 mysql 客户端执行）。
  4. 后端：0.10.10 jar（`mvn package` 产物）以 `SERVER_PORT=8082`、`DB_URL=jdbc:mysql://127.0.0.1:3307/allergy_llm`、既有 LLM/Embedding 环境变量启动。
  5. 可选前端：vite 5174，`VITE_API_TARGET=http://127.0.0.1:8082`。
- **技术**：PowerShell 脚本 + 本机 MySQL 8.0.34 二进制 + 既有 jar；无新安装。
- **新建文件**：`scripts/teststack/teststack.ps1`（start / stop / status / seed 四命令）。
- **修改文件**：无（全部走既有环境变量）。
- **原理**：故障注入与长时负载必须与共享库、IDE 进程隔离；MySQL 支持同机多实例（不同 datadir+端口），`DB_URL` 本就是外部化配置，隔离成本为零代码。
- **验收**：start 后 health UP、登录 200、药品查询 200、RAG 检索有命中；stop 后进程零残留、共享 3306 全程无感；脚本可重复执行（幂等）。
- **工时**：0.5 天。

## T2. E03 运行时数据库断连注入

- **方案**：在 T1 隔离栈上做三段注入，全部断言真实接口：
  1. **崩溃注入**：`taskkill /F /PID <自己的 mysqld>` → 断言后续请求返回受控错误（统一 JSON 错误体，不泄露堆栈、不无限挂起，等待上限受 Hikari connectionTimeout≈30s 约束）；`/actuator/health` 变 DOWN；AI 问答的工具失败走诚实文案，**不伪造风险结果**。
  2. **恢复注入**：重启 mysqld（同 datadir）→ Hikari 自动重建连接，≤60s 内登录/查询恢复 200，**无需重启后端**。
  3. **优雅停机**：`mysqladmin shutdown` → 同段 1 断言（计划内停机与崩溃两条路径都覆盖）。
  - 顺带记录：断连期间 Agent 工具调用在 8s 限额内失败并落审计的实测行为（作为 E05 的部分证据，不承诺稳定超时构造）。
- **技术**：PowerShell 探针（沿用 `verify_stage7_exceptions.ps1` 的 PASS/FAIL+JSON 证据风格）+ mysqladmin + actuator health。
- **新建文件**：`scripts/verify_db_failover.ps1`；证据 JSON 落 `docs/ai-assistant/test-data/`。
- **修改文件**：预期零业务代码改动；**若注入暴露缺陷**（挂起/堆栈泄露/不恢复）→ 登记新 BUG、修复并补单测，按 §1c 落档。
- **原理**：Hikari 的存活检测与连接重建是运行时韧性的核心路径；只有专属实例才能安全注入崩溃，这正是 §10.1 当年跳过 E03 的原因，如今用第二实例补上。
- **验收**：三段断言全过、真实证据存档；`AI_TEST_REPORT.md` §10.1 追加「已于 DEC-06x 覆盖」指针（不改写历史正文）。
- **工时**：0.5 天（含报告）。

## T3. Hikari 指标暴露 + 更高并发压测

- **方案**：
  1. `application.yml` 增加 `management.endpoints.web.exposure.include: ${MANAGEMENT_ENDPOINTS:health}`（默认 health，**生产行为不变**；压测进程注入 `MANAGEMENT_ENDPOINTS=health,metrics`）。
  2. 采集脚本以 admin Bearer token 访问 `/actuator/metrics/hikaricp.connections.*`（active/idle/pending/timeout）；若实测 JWT 过滤器不覆盖 actuator 路径，再最小化调整放行策略（仅 dev 生效，生产仍仅 health）。
  3. 新 `k6_stress.js`：drug/rag 阶梯 **20→50→100 VU**（纯 DB/缓存路径）；SSE **5→10 VU**（真实 DeepSeek，问题全部取知识库内，避免外部搜索配额）。阈值沿用 DEC-047 口径：失败率<2%、drug p95<3s、rag p95<5s、SSE 错误<3。
  4. 新 `run_stress.ps1` 复用 DEC-047 采样逻辑并追加 Hikari 指标列；`k6_rag.js`/`run_loadtest.ps1` 保持冻结（基线可比）。
- **技术**：k6 v2.4.0（已就位）+ micrometer/actuator + PowerShell 采样。
- **新建文件**：`scripts/loadtest/k6_stress.js`、`scripts/loadtest/run_stress.ps1`。
- **修改文件**：`backend/src/main/resources/application.yml`（+3 行，默认行为不变）；实施时 pom 升 0.10.11 并跑 mvn 全量回归；生产部署**不在本轮**。
- **原理**：并发上限由 Hikari 池（默认 10 连接）与 Tomcat 线程池决定，100 VU 能画出排队曲线；把「池满」从推测变成 active/pending 实测，正是 §10.3 的缺口。
- **验收**：产出真实 P95/失败率/Hikari 曲线；阈值不达标就如实报告瓶颈并给分析（不放宽阈值、不编数据）；全部数字标注开发机口径。
- **工时**：0.5 天。

## T4. 小时级浸泡测试

- **方案**：`k6_soak.js` 60 分钟低负载（drug 2 VU + rag 2 VU + SSE 1 VU，sleep 5–15s，SSE 约 30s 一次 ≈ 60–90 次真实调用）；`run_soak.ps1` 每 15s 采样 RSS、Hikari active/idle/pending、隔离库 Threads_connected、SSE 错误计数。
- **判据**（区分 JVM 平台期与真泄漏，避免误报）：后 30 分钟 RSS 相对前 30 分钟无持续单调上升；Hikari pending 无持续增长、active 回落到基线；SSE 0 错误；失败率不随时间恶化。
- **新建文件**：`scripts/loadtest/k6_soak.js`、`scripts/loadtest/run_soak.ps1`；CSV+JSON+结论落 `docs/ai-assistant/test-data/loadtest/`。
- **修改文件**：无。
- **原理**：内存/连接泄漏只在小时级时间尺度显形，DEC-047 的 200 秒压测覆盖不了（§10.7）；JVM 堆预热后 RSS 平台期属正常，判据必须看趋势而非绝对值。
- **验收**：60 分钟完整真实数据 + 曲线结论；若发现泄漏 → 登记 BUG 并定位（前后 heap dump 对比），不粉饰。
- **工时**：0.5 天 + 1 小时无人值守运行（期间并行写 T6/T7 文档）。
- **成本知会**：约 60–90 次真实 DeepSeek 调用（开发 Key，元级）。

## T5. 前端 Playwright E2E

- **方案**：`@playwright/test`（devDependency）+ **channel: 'chrome' 复用本机 Chrome**（零浏览器下载，DEC-054 先例；可选 `npx playwright install chromium` 作备选）。全部跑 T1 隔离栈（vite 5174 → 8082 → 3307），数据自种自清，不碰共享库与生产。
- **spec 规划（frontend/e2e/，10–12 个）**：
  1. `auth.spec.js`：错密码弹提示停留登录页 / user→profile / admin→overview / 失效 token 清态跳转（DEC-055 回归场景）。
  2. `consent.spec.js`：协议同意流程。
  3. `profile.spec.js`：新建档案 / 添加过敏原 / 家属邀请生成+复制 / 成员备注（DEC-057/058 回归场景）。
  4. `search-screen.spec.js`：防抖建议 → 候选 → 筛查 → 结果页风险卡片（规则引擎权威展示）。
  5. `records.spec.js`：用药记录 / 反应日志录入与删除。
  6. `drug-browse.spec.js`：常见药品图片加载（BUG-050 回归）/ 详情页。
  7. `assistant.spec.js`：SSE 流式科普 → 证据卡 → 多轮追问；话题门禁拒答；历史会话。
  8. `admin-guard.spec.js`：普通用户访问 /admin 被重定向（权限回归）。
  9. `admin-drugs.spec.js`：药品防抖搜索 / 编辑闭环。
  10. `admin-rules.spec.js`：规则审核闭环。
  11. `admin-conversations.spec.js`：对话审计 + 工具标记展示。
- **配置**：`playwright.config.js`（webServer 自动起 vite 5174，MySQL/后端由 teststack.ps1 先行启动；SSE 断言超时 120s；失败留 trace+截图）。
- **新建文件**：`frontend/playwright.config.js`、`frontend/e2e/*.spec.js`、`frontend/e2e/helpers.js`（登录/数据清理）。
- **修改文件**：`frontend/package.json`（+devDependency、+`test:e2e` 脚本）、`.gitignore`（+`frontend/test-results/`、`frontend/playwright-report/`）。
- **原理**：E2E 用真实浏览器断言用户可见行为，覆盖 vitest 组件测试够不着的路由守卫、SSE 渲染、跨页流程；隔离栈保证可重复、可清理、不污染。
- **验收**：全部 spec 真实执行通过（flaky 修到稳定，不 skip）；`npm run test:e2e` 一键复跑；vitest 79/79 不回归。
- **工时**：1–1.5 天。

## T6. 正式 SRS（含权限矩阵）

- **方案**：新建 `docs/requirements/SRS.md`，ISO/IEC/IEEE 29148 简化中文模板：
  1. 引言：目的 / 范围 / 术语 / 参考资料。
  2. 总体描述：用户角色（用户 / 家属 VIEW / 家属 EDIT / 管理员）、产品视角、运行环境、约束（**规则引擎唯一权威**等五条铁律）。
  3. 功能需求 FR-xx 按模块编号：认证与协议 / 药品查询 / 风险筛查 / 过敏档案与家属 / 用药记录 / AI 助手（RAG / Agent / CRAG / 审计）/ 管理端 7 模块 / 知识治理；每条含描述、优先级、来源、验收标准。
  4. 非功能需求 NFR-xx：性能（引用 k6/P95 实测数字并标注出处）、安全隐私（引用阶段七 S01–S09）、可靠性（降级路径）、可用性、可维护性。
  5. 外部接口：REST（OPENAPI.yaml 20 路径基线 + 运行时 Swagger 为准）、DeepSeek / SiliconFlow / Bing / 博查依赖与降级。
  6. 数据需求：37 表引用 7 页 ER 图；审计保留 90 天。
  7. **需求追踪矩阵**：FR ↔ UC ↔ 测试证据（mvn / vitest / 阶段七 / DEC 回归记录）。
  8. **附录：权限矩阵**（角色 × 接口组，依据 SecurityConfig 实际规则 + DEC-057 78/78 权限审计）。
- **来源**：可行性分析报告.pdf、个人竞品分析与功能需求报告.pdf、界面设计文档、OPENAPI.yaml、实际代码与测试报告——**只写已实现且可验证的需求**，规划项明确标注范围外。
- **新建文件**：`docs/requirements/SRS.md`。
- **修改文件**：无代码。
- **原理**：SRS 是验收与答辩的需求基线；追踪矩阵把需求-设计-测试钉成证据链，避免文档与代码脱节（本项目文档纪律的延伸）。
- **验收**：FR 覆盖 27 Controller 的全部业务面；每条 NFR 有出处；追踪矩阵无空行；权限矩阵与 SecurityConfig 一致。
- **工时**：1 天。

## T7. 文字用例描述 + 系统级架构图

- **文字用例**：新建 `docs/requirements/USE_CASES.md`，以 `docs/design/use-case-diagram.svg` 的全部用例节点为基线（实施时按图清点），每个 UC 含：ID / 名称 / 参与者 / 需求追踪（FR-xx）/ 前置条件 / 后置条件 / 基本流 / 备选流 / 异常流 / 业务规则 / 测试证据。覆盖用户端 10 视图、管理端 7 页面与家属双角色。
- **架构图**：新建 `scripts/generate_architecture_drawio.mjs`（沿用 `generate_er_drawio.mjs` 的生成器模式），产出 `docs/design/ARCHITECTURE.drawio` 两页：
  - 第 1 页 **系统架构总览**：浏览器 → nginx（静态资源 / 反代 / SSE）→ Spring Boot（Controller→Service→Mapper + Agent 编排 + 规则引擎 + RAG 管线）→ MySQL；外部 DeepSeek / SiliconFlow / Bing / 博查及降级路径；标注开发 / 生产形态差异（Compose 三容器）。
  - 第 2 页 **后端模块划分**：按 `com.hnucm.allergy` 实际包清点（实施时以代码为准），标注模块间依赖与 AI 子系统边界。
  - draw.io CLI（`D:\draw\draw.io\draw.io.exe -x`）导出 `architecture-page1-overview.png` / `architecture-page2-modules.png`，逐张目检（无重叠、不穿框）。
- **新建文件**：`docs/requirements/USE_CASES.md`、`scripts/generate_architecture_drawio.mjs`、`docs/design/ARCHITECTURE.drawio` + 2 张 PNG。
- **修改文件**：无代码。
- **原理**：文字用例补 UML 图缺失的行为契约（前置 / 后置 / 异常流）；架构图与 ER / UML 同一工具链，风格一致且可脚本再生成，答辩可追溯。
- **验收**：UC 与用例图节点一一对应；架构图与代码包结构、部署形态一致；PNG 目检通过。
- **工时**：1 天。

## 执行顺序与总工时

```
T1 隔离栈 → T2 断连注入 → T5 E2E → T3 高并发 → T4 浸泡 60min（后台跑，期间写 T6 SRS / T7 用例+架构图）→ 汇总报告
```

- 压测 / 浸泡 / E2E **互不同时运行**（避免互相污染数据与资源曲线）。
- 总工时约 **4.5–5.5 天**（不含浸泡无人值守 1 小时）；每包独立提交 + 回归 + 落档，可中途暂停。
- 建议节奏：D1 T1+T2 → D2 T5 → D3 T3+T4（浸泡后台）+T6 → D4 T7 + 汇总报告。

## 需要用户确认 / 提供

| # | 事项 | 必需性 |
| --- | --- | --- |
| 1 | 确认本方案与范围（T1–T7；金标 v3 / E05 / 课程报告 PPT 不在本轮） | **必需** |
| 2 | 知悉压测 + 浸泡约 200–300 次真实 DeepSeek 调用（开发 Key，元级成本） | 知会即可 |
| 3 | 其他 | **无需**：不装 Docker、无新 Key、无新安装（Chrome / k6 / drawio / mysqld 全部已就位）、不碰云服务器 |

## 验收与落档（§1c）

- 新增 `docs/testing/COVERAGE_CLOSURE_REPORT.md`：E03 三段 / 高并发 / 浸泡 / E2E 全部真实数字 + 判据 + 已知限制（开发机口径声明）。
- 更新 `AI_TEST_REPORT.md` §10（已覆盖项追加指针，不改写历史）、`BUG_TRACKER.md`（BUG-005 → 已解决；BUG-021 → 部分解决，剩金标 v3 + E05）、四份管理文档、`DOCUMENT_INDEX.md`。
- 若 T3 实施配置改动：pom 升 0.10.11，mvn 全量回归；**生产部署另行确认，不在本轮**。

## 风险与红线

- 全部测试开发机口径；不碰生产、不部署；共享 3306 与 IDE 8080 全程零接触。
- 隔离实例 datadir / PID 自管理，stop 只杀自己记录的进程；datadir 在 git 忽略区。
- 注入 / 浸泡若暴露真实缺陷 → 登记 BUG、修复、回归，不放宽阈值、不编造数据。
- SSE 真实调用受 DeepSeek 限流影响，429 如实记录为外部依赖行为。
- 密钥红线不变：Key 只进环境变量，不入仓库 / 文档 / 日志。
