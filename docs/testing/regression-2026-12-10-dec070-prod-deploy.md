# DEC-070 生产升级 0.11.1 部署回归记录

> 日期：2026-12-10
> 升级路径：生产 **0.10.10 → 0.11.1**（DEC-069 四阶段优化成果上生产；本轮无代码改动，纯部署+文档）
> 环境：阿里云 ECS 101.37.241.65（Alibaba Cloud Linux 3，2 vCPU / 1.8GB RAM + 2GB swap），`/opt/yaoanjian`，Docker Compose 三容器 + 宿主 nginx 增量接入
> 授权：用户明确指示「完成部署 同步更新项目文档 和 AI助手功能文档 项目学习文档 最后把代码提交远程git」
> 关联：DEC-069（`regression-2026-12-10-dec069-quality.md`）、DEPLOYMENT_ACCEPTANCE §12、DEVELOPMENT_LOG DEC-070

## 1. 范围与总结论

将 DEC-069 本地 0.11.1（编排器 4 修复 + ToolParamSpec 统一参数校验 + V010 `ai_llm_usage` + `GET /api/admin/ai/stats` + hikari 超时 5s + 管理端统计卡片）部署到生产，并执行全量上线检查与 0.11.1 专项断言。

**结论：升级验收通过。`verify_prod_0105.mjs` 21/21 + 新脚本 `verify_prod_0111.mjs` 10/10，P0=0；生产=本地=0.11.1，生产版本漂移消除。** 所有数字均为真实公网/服务器实测，无虚构。

## 2. 升级内容

- **代码**：DEC-069 全部改动（mvn 337/337、vitest 82/82、一键回归 run2 6/6 PASS，见 DEC-069 回归记录）。本轮部署未再改代码，未重跑 mvn。
- **数据库**：**V010 `ai_llm_usage` 幂等迁移在生产手动执行并核对**（MIGRATION_OK；`ai_llm_usage` 表存在；版本表登记 V002/004/005/006/007/008/009/010，V003 无登记行属历史正常口径）。表数 **37→38**。知识数据未动（120 文档 / 1245 分段 / 78 APPROVED 规则）；用户数据未触碰。
- **配置**：服务器 `.env` `APP_VERSION=0.11.1`，14 键名齐全（含 DEC-061 的 AI_EMBEDDING_* 与独立生产 LLM Key）；旧配置备份 `.env.bak-0.10.10` 留存。密钥仅服务器 .env(600)，不入 Git/文档。
- **前端**：生产构建（`VITE_BASE=/yaoanjian/`、`VITE_API_BASE=/yaoanjian/api`）27.38s；新主 bundle **index-DeN5TfAU.js**（公网实拉 **1,223,037B**）；CSS **index-xqLVvUcB.css 388,494B 不变**；旧 bundle index-BKlF6efB.js 升级后 **404**（已断言）。
- **向量**：无需重嵌入（bge-m3 快照与 DEC-061 配置未变，mysql 容器 up 7 天未动）。

## 3. 部署执行记录

1. 本地前端生产构建通过（27.38s，仅既有大包警告）。
2. `pwsh -File deploy/local/upload.ps1 -Version 0.11.1` 成功：服务器 jar **63,020,389B** 与本地一致；V010 随 migrations 目录上传。
3. **V010 手动执行**：`deploy/init/02-migrations.sh` 仅在空库首次初始化时自动执行迁移，存量库升级必须手动执行新迁移（与 DEC-061 V009 同模式）。执行后核对表结构与版本登记（见 §2）。
4. `./scripts/deploy.sh up`：预备份 **allergy_llm_20261210_200933.sql.gz（6,043,803B）** + backup.log retention applied；镜像 backend:0.11.1（324MB）/ frontend:0.11.1（72.2MB）构建成功；三容器全部 **healthy**。
5. 回滚镜像 0.10.10 / 0.10.7 / 0.10.6 / 0.10.5 / 0.8.0 全部保留；磁盘余 **27G**。

## 4. 上线检查（verify_prod_0105.mjs，21/21 PASS）

| 项 | 实测 |
| --- | --- |
| 健康检查 | UP |
| demo/admin 双登录 | 通过 |
| 药品查询 | total=4 |
| 药品图片 | 200 |
| RAG 检索 | docs=5，top1=常见过敏原总览，来源完整 |
| 科普问答（常见过敏原） | KNOWLEDGE_BASE，1474ms |
| 风险筛查 Agent | RISK_SCREENING SUCCESS + 高风险警示 + 无绝对安全表述 |
| 规则引擎 | HIGH/MATCHED，161ms |
| 奶茶症状问题 | KNOWLEDGE_BASE（webSearch 未触发，软断言通过——内部证据已足属预期） |
| SSE 流式 | **171 事件**，2797ms，含 done |
| admin 对话审计 | total=52 |
| 权限边界 | 普通用户管理端 40301、未登录 401 |
| 静态资源实拉 | 新 bundle 200（1,223,037B）等 |

测试会话 **51/52/53 已清理**；结果 JSON `backend/.run/verify_prod_0105_results.json`（git 忽略）。

## 5. 0.11.1 专项断言（新脚本 scripts/verify_prod_0111.mjs，10/10 PASS）

| 断言 | 实测 |
| --- | --- |
| `GET /api/admin/ai/stats?days=7` 结构完整 | tools=61、llmCalls=4、cost=0.0112 元（**配置单价估算，非账单**）、p95=2014ms |
| 数值字段类型/非负 | 通过 |
| llmCalls>=1 | 通过（**V010 采集链路生产生效**） |
| days=999 clamp | →90 |
| days=0 clamp | →1 |
| demo 访问 stats | 40301 |
| 未登录访问 stats | 401 |
| 旧 bundle index-BKlF6efB.js | 404 |
| 新 bundle index-DeN5TfAU.js | 200 |

结果 JSON `backend/.run/verify_prod_0111_results.json`（git 忽略）。统计窗口内数字来自上线检查产生的真实调用，非构造数据。

## 6. 服务器终检与共存服务

- 宿主 nginx HTTPS(-k)=200；HTTP `/yaoanjian/` 200。
- **MiShop(:18080)=200**；**TCM(:18081) 根路径 404**——DEC-061 记录 401 为当时探针口径差异，两进程分别 uptime 8 天/7 天未重启，**非本轮影响，不称回归**，如实记录。
- backend 近 10 分钟日志 **ERROR=0**；`ai_llm_usage` rows=4（上线检查真实调用产生）。
- mysql 容器 up 7 天未动；本轮零接触宿主 java 进程。

## 7. 数据基线变化

- **生产 users=3（原基线 2）**：第三账号 `user`（user_id=3，USER 角色，2026-12-07 16:06:27 注册）为正常注册账号，非测试残留；admin(1)/demo(2) 完好。**基线更新为 users=3，未触碰任何账号。**
- 表数 37→38（V010）；ER 图（DEC-051，37 实体）未含新表，记已知限制。
- 知识基线不变：139 药 / 120 文档 / 1245 分段 / 78 APPROVED 规则 / 10 PENDING。

## 8. 复现步骤

```powershell
# 1 前端生产构建
cd frontend; $env:VITE_BASE="/yaoanjian/"; $env:VITE_API_BASE="/yaoanjian/api"; npm run build
# 2 上传（jar/dist/migrations）
pwsh -File deploy/local/upload.ps1 -Version 0.11.1
# 3 存量库手动执行新迁移（02-migrations.sh 仅空库首次自动）
ssh xiaomi-server 'cd /opt/yaoanjian && docker compose -f docker-compose.prod.yml exec -T mysql sh -c "mysql -uroot -p\$MYSQL_ROOT_PASSWORD allergy_llm < /migrations/V010__ai_llm_usage.sql"'
# 4 服务器 .env APP_VERSION=0.11.1 后构建启动（自动预备份）
ssh xiaomi-server 'cd /opt/yaoanjian && ./scripts/deploy.sh up'
# 5 公网断言（凭证 backend/.run/prod_creds_0105.json，git 忽略）
node scripts/verify_prod_0105.mjs   # 21/21
node scripts/verify_prod_0111.mjs   # 10/10（先跑 0105 产生真实 LLM 调用）
# 回滚（如需）
ssh xiaomi-server 'cd /opt/yaoanjian && ./scripts/deploy.sh rollback 0.10.10'
```

## 9. 已知限制与尚存风险（如实声明）

1. HTTPS 仍为自签名 IP 证书、无域名（BUG-026 C1 欠）；备份仍同盘、无异地（C2 欠）。
2. ER 图 37 实体未含 `ai_llm_usage`（V010），下次绘图时补。
3. TCM 探针口径差异（401 vs 404）见 §6，非回归。
4. 忠实度 10 条人工抽检清单（DEC-069，占比 27.8%）仍待用户执行。
5. rag-v2（V2-23）/v3（九条）阈值失败为冻结已知限制（BUG-045 部分解决/046/061）；生产未重跑全量金标评测，语义质量承接 DEC-061/069 本地结论 + 本轮生产 RAG/科普探针。
6. stats 成本为配置单价估算，非服务商账单；生产样本量小（llmCalls=4），P95 仅供趋势参考。
7. BUG-010 剩课程报告/答辩 PPT/演示脚本；BUG-061 剂型子串陷阱待处理。

## 10. 结论

**0.11.1 生产升级验收通过（21/21 + 10/10，P0=0）；生产=本地=0.11.1。** 备份 6,043,803B、回滚 0.10.10 可用、共存服务未破坏、测试数据已清理、密钥零入库。文档同步清单见 DEVELOPMENT_LOG DEC-070。
