# 前端 E2E 回归测试记录（DEC-067 T5，2026-12-08）

## 1. 范围与环境

- 被测系统：隔离测试栈 vite 5174 → 后端 8082（jar 0.10.10，bge-m3 语义向量）→ MySQL 3307（知识基线只读同步自共享库：139 药 / 120 文档 / 1245 分段 / 78 APPROVED 规则；测试账号 user/admin）。
- 工具：@playwright/test ^1.65.2，channel:'chrome' headless（复用本机 Chrome，零浏览器下载）；workers=1、retries=0、零 skip。
- 运行命令：`cd frontend && npm run test:e2e`（webServer 自动起/复用 vite 5174；MySQL 与后端由 `scripts/teststack/teststack.ps1 start` 先行启动）。
- 真实外部依赖：2 个用例真实调用 DeepSeek API（SSE 问答 + 审计种数据），其余用例不调模型。

## 2. 结果（真实数字）

| 轮次 | 时间 | 结果 | 说明 |
| --- | --- | --- | --- |
| 首轮全量 | 2026-12-08 22:42 | 15/20 通过，5 失败 | 失败均为测试侧问题，见 §4 |
| 修复后子集 | 2026-12-08 22:46 | 9/9 通过（24.3s） | 4 个受影响文件重跑 |
| 最终全量 | 2026-12-08 22:47 | **20/20 通过（48.1s）** | 零 skip、零重试 |
| vitest 单测 | 2026-12-08 22:48 | **79/79 通过（13 文件）** | 无回归 |

## 3. 用例清单（11 spec / 20 测试）

| 文件 | 测试数 | 覆盖 |
| --- | --- | --- |
| auth.spec.js | 5 | 错密码弹后端文案（BUG-053）、user/admin 登录跳转、未登录 redirect、失效 token 清态（DEC-055） |
| consent.spec.js | 2 | 首次登录协议页：勾选同意建档 / 暂不建档 |
| admin-guard.spec.js | 3 | 普通用户禁入管理端、未登录重定向、管理员可入总览 |
| profile.spec.js | 2 | 新建档案+切换+添加过敏原（BUG-056）；家属邀请全链路：生成→一键复制（剪贴板实测）→admin 接受→备注→改权限→移除（BUG-057/059） |
| search-screen.spec.js | 1 | 查药→候选→筛查：规则引擎 HIGH「高风险」权威展示，AI 仅解释不判定 |
| records.spec.js | 1 | 用药记录与反应日志：录入→展示→删除闭环 |
| drug-browse.spec.js | 1 | 常见药品真实图片加载（BUG-050）→详情→本地防抖筛选 |
| assistant.spec.js | 2 | 真实 DeepSeek SSE：证据卡+多轮同会话+历史删除；话题门禁确定性拒答（不调模型不出证据） |
| admin-drugs.spec.js | 1 | 防抖搜索→新增→编辑停用→成分关联查看 |
| admin-rules.spec.js | 1 | 状态筛选→新建待审核→驳回闭环（不污染 APPROVED 规则集） |
| admin-conversations.spec.js | 1 | 真实问答种数据→用户名过滤→消息/证据/工具审计抽屉→API 清理会话 |

## 4. 首轮失败根因与修复（全部测试侧，无产品缺陷）

1. **证据卡断言落空（assistant / admin-conversations）**：含药品实体（阿莫西林）的问题被 `AgentOrchestrator.prepare` 确定性路由到 DRUG_LOOKUP；证据卡只由 KNOWLEDGE_SEARCH / RISK_SCREENING 结果装配（`buildEvidence`）。修复：改用无药品实体、在 RAG 语义评测集有金标文档的「牛奶过敏和乳糖不耐受是一回事吗」（top1=牛奶过敏与乳糖不耐受的区别），确定性走 KNOWLEDGE_SEARCH。追问改「那酸奶呢？」（≤12 字追问豁免过话题门禁）。
2. **strict mode 冲突（admin-drugs）**：AdminDialog 同时存在 ×（aria-label=关闭）与页脚「关闭」文字按钮。修复：改用 `.admin-modal__close`。
3. **redirect 编码断言错误（auth）**：Vue Router 不对 query 中斜杠做百分号编码，实际为 `redirect=/records`。修复：`new URL(page.url()).searchParams.get('redirect')` 语义断言。
4. **失效 token 清态断言失败（auth）**：`injectAuth` 用 addInitScript，每次导航重新注入，401 清态后 token 又被写回。修复：先加载同源文档，再一次性 `page.evaluate` 写入失效 token。
5. **规则查重可重复性（admin-rules，预防性修复）**：后端查重不区分审核状态（`AdminKnowledgeService.createRule`），驳回的 E2E 规则永久占用「成分+过敏原+匹配方式」组合，且无删除规则接口。修复：测试先经 API 取全量规则与下拉同口径前 50 条基础数据，预计算空闲 UNCERTAIN 组合后一次性提交。

## 5. 数据影响与清理

- 档案/过敏原/邀请/用药/反应/会话：用例内 API 或 UI 删除闭环清理。
- 管理端药品：每轮新增 1 条「E2E药…」并置停用（无删除接口，隔离库内可辨识测试数据）。
- 规则：每轮新增 1 条「E2E依据…」并驳回（REJECTED 不参与用户端筛查）；空闲组合预计算保证可重复。
- 全部写入仅发生在 3307 隔离库；共享 3306 与生产零接触。

## 6. 已知限制

- 单 worker 串行，未做跨浏览器矩阵（仅 Chrome）。
- 2 个真实 DeepSeek 用例依赖外网与 API 配额；整体超时分别放宽至 300s/240s，断言不放宽。
- 证据卡断言依赖意图路由的确定性；路由规则变更时需重选用例问题。
- 管理端「清理过期数据」按钮、审计保留策略变更未纳入 E2E（属低频运维操作，已有后端单测与人工验收）。
