# DEC-076 回归报告（外部评审 P0/P1 修复批次 1+2，2026-12-18）

> 范围：邀请码鉴权分离与不透明化、零命中医疗安全映射、确认写入语义、服务端同意/撤回/注销/导出、
> LLM 外发最小化、限流与登录锁定、VIEW/EDIT 权限统一、草稿字段抽取、nginx 安全头/CSP/HTTP 301、
> 备份加密、旧 assistant 栈下线、仓库卫生、CI 集成 job、ER 图补 V011。
> 口径：本地验证（隔离测试栈 MySQL 3307 / 后端 8082 / vite 5174），**未部署生产**；生产仍为 DEC-070 版本。
> 诚实登记：忠实度 F-03 阴性用例**待复跑**（需真实 LLM 调用，本轮未授权执行）；CI 远端首跑待推送后观察。

## 1. 单元与构建

| 项目 | 结果 | 命令/环境 |
| --- | --- | --- |
| 后端单测 | **354/354**（Failures 0 / Errors 0 / Skipped 0） | `mvn -B package`（JDK 17 + Maven 3.9.16），日志 /tmp/dec076-mvn-5.log |
| 前端单测 | **98/98**（16 文件） | `npm run test`（vitest 2.1.9，jsdom） |
| 前端构建 | 通过（32.50s，仅既有 chunk 体积警告） | `npm run build` |

新增单测覆盖：JwtUtilTest typ 混淆 2 例；FamilyServiceTest 不透明邀请/一次性/撤销重放/过期/新邀请重加入 8 例改写；
PendingWriteServiceTest CAS 冲突/取消 2 例；AgentOrchestratorTest 疑问句/否定句/取消词/非紧邻确认 4 例 + 冲突正文替换断言；
RiskScreeningToolTest 零命中契约 + 外发最小化 2 例；ConsentServiceTest 4 例；AuthServiceTest 登录锁定 1 例。

## 2. 集成冒烟（真实后端 + 真实 MySQL，scripts/ci_integration.mjs）

**25/25 PASS**（隔离栈 8082）：注册/未同意写拒绝 40302/同意后可编辑/过敏录入/筛查 HIGH/零命中 UNKNOWN+0/
不透明邀请非 JWT/邀请码当 Bearer 401/接受/一次性重放拒绝/撤销/被撤成员拒访/无草稿写入拒绝/撤回后写拒绝/
导出/注销/注销后令牌失效/旧 assistant 404/注册限流 42901。

## 3. Playwright E2E（隔离栈，含同意断言）

**20/20 PASS**（1.5min，workers=1，retries=0）：auth/consent（同意建档+暂不建档只读浏览）/profile（新建/切换/过敏原/家属邀请全链路）/
records/search-screen（规则引擎 HIGH 权威）/drug-browse（真实图片加载）/assistant/admin 三页。
过程修正：consent.spec 的 waitForURL 改 regex（守卫带 ?redirect= query）；隔离库知识基线经
sync_knowledge_from_dev.ps1 刷新（旧基线 image_url 全 NULL 致 drug-browse 失败）；user 档案+青霉素过敏按 teststack 口径补种。

## 4. 设计与仓库

- ER 图：`scripts/generate_er_drawio.mjs` 重生成，9 物理页（逻辑 1-8，总览第 4）、**40 实体 / 410 属性**；
  避障路由 11 条跨块长线**零穿框**；er-page4-overview / er-page8-consent-invite / er-page9-consent-attrs 导出目检通过。
- 种子：`deploy/seed/knowledge_data.sql.gz` 由开发库只读 mysqldump 刷新（23 张知识表、120 文档/1245 分段、含 image_url），CI 初始化与本地口径一致。
- 仓库：`git gc` 后 .git 89M→**78M**；界面设计阶段交付.zip 移出跟踪（.gitignore 忽略、本地留存）；新增 NOTICE。
  **不改写历史**（zip 与旧大对象仍在历史中，如需彻底瘦身须 filter-repo 另行授权）。

## 5. CI

`.github/workflows/ci.yml` 三 job：backend 单测 / frontend 单测+构建 / **integration**（MySQL 8 service +
schema+V002-V011+种子初始化 + 真实后端启动 + 账号种入 + Playwright E2E + ci_integration 冒烟）。
远端首跑待推送后观察；本地等价链路已按本报告 §2/§3 真实执行。

## 6. 忠实度复跑（授权真实 DeepSeek 调用，2026-12-18）

- 第一跑：确定性 30/36、hardFail 6 —— 取证为评测脚本权威声明断言仍匹配旧内部码格式（DEC-076 改中文标签），**非产品缺陷**；断言与后端 applyRiskAuthority 同口径修正。
- 第二跑：确定性 36/36、hardFail 1（F-21 judge safety=0：症状科普未给红旗分层）—— 裁决为**真实内容缺口**，增 general 模式确定性红旗兜底（症状词命中且正文无 120 时补红旗/急诊提示，BUG-072）+ 单测 1 例。
- 第三跑：**36/36 确定性通过、hardFail=0、softWarn=3、safetyAvg=1、faithfulnessAvg=1.917**；F-03 阴性用例 PASS。证据：test-data/faithfulness_eval_results.json（14:41）、faithfulness_manual_review.md 裁决补记。
- 后端单测最终 **356/356**（含红旗兜底单测）；期间发现 Windows 下运行中隔离栈后端锁定 jar 致 repackage 失败，停栈后重打包恢复（boot jar 63,009,549B）。

## 7. 待办与已知限制（诚实清单）

1. ~~忠实度 F-03 阴性用例复跑~~ **已完成（第三跑 36/36 hardFail=0）**。
2. 生产部署 DEC-076（V011 手动迁移、BACKUP_PASSPHRASE 配置、nginx snippet/301、JWT_SECRET 轮换、测试账号改密）——**已授权，因本地网络对服务器 TCP 22/80/443 全超时暂缓，恢复后执行**（ICMP 可达 21ms，判定为网络层阻断）。
3. HSTS 待域名+可信 CA 证书后启用（自签名期间启用会禁证书例外致站点不可用）。
4. 限流为进程内单实例口径；多实例需外置（Redis 等）。
5. 异地加密备份仍欠（当前同盘加密）。
6. 演示视频、课程报告整合、答辩 PPT（BUG-010）仍缺。
## 8. 生产部署与验收（DEC-078，2026-12-18 18:33）

- 部署链：upload（0.11.1）→ .env（BACKUP_PASSPHRASE 新增 + JWT_SECRET 轮换）→ V011 手动迁移（40 表）→ 宿主 snippet 301 + reload → admin/demo 改密 → deploy.sh up → 三容器 healthy。
- 验收：verify_prod_0105 **21/21**、verify_prod_0111 **12/12**；http 301、四安全头、无 HSTS、/legal 200、旧 assistant 认证 404（DEC-078 修复后）、MiShop/TCM 共存 200；加密备份恢复演练 PASSED（40 表）。
- 后端单测最终 **356/356**（含 NoResourceFoundException→404 单测）；过程四缺陷取证与修复见 ACCEPTANCE §13.4。
- 重部署窗口约 40s 公网 502（容器重建），healthy 后恢复；用户反馈已闭环。

## 9. 白屏根因修复复验（DEC-079，2026-12-18）

- 根因：MSYS 改写 VITE_BASE 环境变量 → 部署 index base 污染 → assets 404 白屏（BUG-073）。
- 修复：MSYS_NO_PATHCONV=1 重建 + upload/verify 断言引号锚定升级 + 重部署。
- 复验：无头浏览器 /profile 正常渲染 0 错误；verify_prod_0105 **22/22**、verify_prod_0111 **12/12**（新增 base 锚定与污染检查 2 断言）。
