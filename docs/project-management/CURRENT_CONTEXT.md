# 当前交接上下文（CURRENT_CONTEXT）

> 更新时间：2026-12-07
> 当前阶段：AI 助手阶段一~八**全部完成**（2026-12-03）。阶段七全链路测试验收通过（169/169，P0=0）；**阶段八云服务器部署已完成并实测验收**（初版后端 **0.8.0**，Docker Compose 三容器上线阿里云 101.37.241.65，公网上线检查 16/16，备份恢复/回滚演练通过，见 `docs/deployment/DEPLOYMENT_ACCEPTANCE.md`、DEC-034）。2026-12-04 用户实测反馈两个 P1 缺陷（BUG-027 SSE 误报中断、BUG-028 非药品提问误入筛查模板），已修复并回归（DEC-035，0.8.1）；同日完成**通用知识兜底（v0.9）+ CRAG 外部增强（v0.10）**（DEC-036，含 BUG-029 档案路由修复）；晚间再完成**输出纪律 + 话题门禁 + 限额 50（v0.10.1）**（DEC-037，BUG-030/031 修复）；随后完成**外部检索改写与相关性门禁 + 症状回答红旗分层（v0.10.2）**（DEC-038，`mvn test` 219/219、真实接口 40/40，BUG-032/033 修复，博查兜底首次真实走通）；再完成**回答话术信任修复 + 前端工具调用摘要移除（v0.10.3）**（DEC-039，`mvn test` 220/220、真实接口 41/41，BUG-040/041 修复，SKILL 新增 §1c 技术改进记录强制要求）。**2026-12-07 生产已升级 0.10.5 并推送远程仓库（DEC-052，上线检查 19/19，BUG-048 旧 jar 覆盖缺陷已修复）；IDE 8080 已加载 0.10.5**。课程阶段十的「文档整理与答辩」未开始；tag v1.0.0 待用户确认
> 2026-12-05 晚更新：完成 **AI 助手身份净化 + 管理端对话审计与定期清理（DEC-043，本地 0.10.4）**——用户端删来源徽章/琥珀提示框/内部话术（红线免责与审计落库保留），管理端新增「对话审计」页 + `/api/admin/ai/**` 五接口 + 每日 03:30 定时清理（保留 90 天可配置，无表结构变更）。`mvn test` **233/233**、vitest **48/48**、真实接口 **33/33**。**生产仍 0.8.0；0.10.4 未提交未部署；IDE 8080 需 Rebuild 后重启加载 0.10.4**。
> 2026-12-05 深夜更新：完成 **知识库数据丰富 + 药品图片补齐（DEC-044，纯数据无代码改动，后端保持 0.10.4）**——成分 +87（290）、药-成分关联 +201（220）、规则 APPROVED 3→78（60 既有批准+15 新建批准，权威 DIRECT 类经用户授权直接审核；10 条含糊 CROSS/RELATED 留 PENDING）、15 篇过敏科普 APPROVED 入库（RAG 116 文档/1230 分段）、DailyMed 图片 +38（jpg 101/svg 37/无图 1）、BUG-043 drug 146 开塞露数据缺陷修复。回归：RAG 20/20、新科普检索 5/5、Agent+筛查 9/9（常见过敏原/芒果改走 KNOWLEDGE_BASE，青霉素V钾片新规则 MATCHED/HIGH）。**生产仍 0.8.0；未提交未部署**。
> 2026-12-05 深夜再更新：完成 **国内药品占位图与缺失字段补全（DEC-045，数据丰富 + 前端小修，后端保持 0.10.4）**——博查付费图搜 27 张商品图写库（每张人工看图复核，11 药判错/无可靠图保留占位；jpg 128/svg 10/无图 1）、CN 药 1/2/3/184 五说明书字段+英文名与 179 英文名、36 US 药 openFDA 补空字段（英文名/用法/适应症/禁忌空字段归零；不良反应 31/贮藏 27/规格 18 空属证据缺失不编造）、4 篇 CN 说明书 RAG 入库（120 文档/1245 分段/160 来源）、BUG-044 图片来源三态标注修复（DrugDetailView.vue）。回归：RAG 20/20（P95=793ms）、vitest 48/48、build 通过。**生产仍 0.8.0；未提交未部署**。
> 2026-12-06 更新：完成 **RAG 已知限制优化构思 + 手绘风格 ER 图（DEC-046，纯文档/设计交付，无代码改动，后端保持 0.10.4）**——`docs/ai-assistant/AI_RAG_OPTIMIZATION_PLAN.md` 对 AI_RAG_DESIGN §15 六条限制逐条构思（P1=语义 Embedding API + 50–100 条独立金标测试集；均未实施，实施前需 SKILL §1b 确认）；`docs/design/ER_DIAGRAM.drawio` 三页 Chen 记法 ER 图（draw.io CLI 导出三张 PNG 目检通过）；核实实际业务表 **37 张**（历史文档口径 36，§B/§L 已更正）。**生产仍 0.8.0；未提交未部署**。
> 2026-12-06 再更新：完成 **RAG 六项优化实施（DEC-047，后端 0.10.4→0.10.5）**——BM25 启动预热（v1 回归 20/20，P95 **793→286ms**）、60 条 9 类别独立金标测试集 v2 冻结并实测 **55/60**（Recall@5=0.96、MRR=0.8807、P95=156ms；5 失败 DB 取证登记 BUG-045 P2 库外药名误召回 / BUG-046 P3 单字过敏原与口语症状，金标不改）、冲突提示来源权威分级+日期+版本（仍非裁决）、OCR 外部命令分支（默认关闭，stub 单测通过，真实引擎待 Python 3.10–3.12）、k6 压测全阈值通过（checks 3826/3826、失败 0/1940、SSE 零错误、RSS 峰值 913.3MB、MySQL 连接恒 11）、语义 Embedding 一键脚本就绪待 Key。`mvn test` **247/247**。**生产仍 0.8.0；0.10.5 未提交未部署；IDE 8080 需 Rebuild 后重启加载 0.10.5**。
> 2026-12-06 更新（DEC-048）：完成 **后端启动时序竞态修复 + 开发就绪自检（纯前端+脚本，后端保持 0.10.5）**——**BUG-047（P3）**登录「无法连接服务器」多次复发，取证为启动时序竞态（前端秒起、IDE 冷启动数十秒，窗口内 Vite 代理拒连即报错；现链路 health 200/代理登录 200 正常，非代码回归）。`http.js` 连接级失败自动探测就绪（GET /api/auth/login，**20×1.5s≈30s**，第二轮复发由 12s 增强）后重试一次 + `scripts/check_dev_ready.ps1` 三段自检。回归：vitest **53/53**（+5）、build 通过。**生产仍 0.8.0；未提交未部署**。
> 2026-12-07 更新（DEC-050）：完成 **界面模式开关移除，完整界面保留为唯一体验（纯前端，后端保持 0.10.5）**——删「默认/完整」开关（prefs.js uiMode、ToolDrawer 阅读偏好组、seg-pill 死样式）；ScanRitual 比对演示保留为唯一界面行为（非灰态自动播放一次 + 常驻重看按钮，灰态不播）。回归：vitest **53/53**、build 通过（33.37s）、开关残留 0。**生产仍 0.8.0；未提交未部署**。
> 2026-12-07 再更新（DEC-051）：完成 **全库 ER 图重绘（纯设计交付，后端保持 0.10.5）**——`scripts/generate_er_drawio.mjs` 覆写 `docs/design/ER_DIAGRAM.drawio` 为 **7 页**（3 模块联系图 + 全库总览 + 3 实体属性页，**37 实体 / 381 属性**，主键下划线），draw.io CLI（`D:\draw`）导出 7 张 PNG 逐张目检通过；总览 8 条跨块长线避障改走廊折线不穿框。手绘 Chen 记法风格、无多余文字。**生产仍 0.8.0；未提交未部署**。
> 2026-12-07 三更新（DEC-052）：完成 **生产升级 0.8.0→0.10.5 + 代码推送远程**——代码提交 **38e11b7** 推送 `origin feature/stage-4-frontend`；V008 迁移 + 18 张知识表快照同步（ingredient 290/docs 120/chunks 1245/rules_approved 78，**users=2 不变**）；博查 Key 注入服务器 .env（600）。首轮检查捕获 **BUG-048（P1）**：target 残留双版本 jar + Dockerfile 通配符 COPY 按字母序后者覆盖，镜像 tag 0.10.5 实跑 0.8.0——改 ARG 版本精确 COPY + upload.ps1 清理旧产物后重建，**上线检查 19/19**（科普 KNOWLEDGE_BASE、风险 HIGH/MATCHED、外部增强 WEB_SEARCH SUCCESS、SSE 156 事件、审计/权限边界全过）；HTTPS(-k) 200、前端哈希与本地一致。备份 906,892B + 回滚 `deploy.sh rollback 0.8.0` 可用。明细 `docs/testing/regression-2026-12-07-prod-upgrade-0105.md`、DEPLOYMENT_ACCEPTANCE §10。**生产=本地=0.10.5，均已提交推送**
> 2026-12-07 四更新（DEC-053）：修复 **公网白屏 BUG-049（P1）**——scp 保留本地 700 目录权限，容器 nginx(uid 101) 读不到 `dist/assets` 致 JS/CSS 全 403（index 200 但白屏）；Dockerfile `RUN chmod -R a+rX` 根治 + upload.ps1 远端 chmod 双保险，服务器重建 nginx 镜像后公网 JS/CSS 全 200；验证脚本补「静态资源实拉」断言，复检 **21/21**。生产仍 **0.10.5**（仅 nginx 重建，数据未动）。明细回归文档 §6
> 2026-12-07 五更新（DEC-054）：完成 **公网全链路浏览器巡检与三缺陷修复（纯前端+nginx 配置，后端保持 0.10.5）**——用户报「点击登录没反应」，真实浏览器（Playwright+本机 Chrome 无头）实测**登录链路正常未复现**（未勾选协议点登录会弹「请先阅读并勾选同意相关协议」警示，勾选后成功跳 /profile，admin 跳 /admin/overview）；巡检发现并修复 **BUG-050（P1）**药品图片 `/img/` 根绝对路径缺 `/yaoanjian` 前缀公网全 404（新增 `frontend/src/utils/assets.js` resolveAssetUrl + 单测 5 条，CommonDrugs/DrugDetail/Result 三视图接入）、**BUG-051（P2）**index.html Google Fonts 外链国内 ERR_CONNECTION_RESET 阻塞渲染（删除 preconnect+样式表，本地字体栈兜底）、**BUG-052（P2）**容器 nginx index 无 Cache-Control 致旧首页启发式缓存（`deploy/frontend/nginx.conf` 加 `location = /index.html` no-cache，服务器 dist 清空重传+nginx 重建）。回归：vitest **58/58**（+5）、真实浏览器 **9/9**（登录/常见药品 20/20 图/详情图/查药/AI SSE+证据卡/admin 审计，0 console 错误 0 失败请求）、API **21/21**（新 bundle index-CnPnKg3H.js 已部署，旧 bundle 404 确认，测试会话已清理）。明细 `docs/testing/regression-2026-12-07-public-ui-fixes.md`；同步更新 BUG_TRACKER / DEVELOPMENT_LOG / PROJECT_PROGRESS / 本文件。**已提交推送；生产=本地后端 0.10.5，前端为 DEC-054 新构建**
> 2026-12-07 六更新（DEC-055）：修复 **BUG-053（P1）登录 401 静默无提示**——用户 DevTools 截图实证登录接口 401；取证：后端对错误凭据正确返回 401+「用户名或密码错误」，前端 `http.js` 把所有 401 当会话过期处理，在登录页既不跳转也不提示=**DEC-054 未复现的「点击登录没反应」真正根因**（上轮巡检用正确凭据未踩到）。修复：401 按请求 URL 分流（登录接口 401 弹后端文案，其余清态+跳转，跳转抽成可注入 navigation）+ LoginView/ProfileView 补 catch 消除未处理拒绝。回归：vitest **62/62**（+4）、公网真实浏览器 **9/9**（错密码弹提示、失效 token 跳回登录页、demo/admin 正常、图片 20/20，0 pageerror/0 应用控制台错误）、API **21/21**；注册接口重名探测 409 正常（未写数据，users=2 不变）。生产前端新构建 **index-FDxT8IYW.js** 已部署（旧 bundle 404，index no-cache），后端保持 **0.10.5** 零改动。生产库仅 demo/admin 两账号（密码见本地 `backend/.run/prod_creds_0105.json`，git 忽略），用户也可公网自助注册；本地注册账号不同步生产。明细 `docs/testing/regression-2026-12-07-login-401-fix.md`。**已提交推送**
> 2026-12-07 七更新（DEC-056）：修复 **BUG-054（P1）检索超时误报「未查询到」+ BUG-055（P3）SSE ASYNC 鉴权日志噪音**，后端 0.10.5→**0.10.6 并已部署生产**——用户实测「芒果有什么过敏原」得到假性「未查询到」，审计取证为会话 31 KNOWLEDGE_SEARCH FAILED「工具调用超时（>3000ms）」3485ms（会话 32 同题 SUCCESS 710ms），**数据与部署本身正常**（doc160/168 APPROVED、120 文档/1245 分段）；根因是 3s 工具超时在生产 2vCPU/1.8G 共享机器偶发误杀慢检索（VectorRetriever 每查询全量 DB 读取），失败又被 LLM 说成「未查询到」。修复：tool-timeout-ms 默认 **8000**（AGENT_TOOL_TIMEOUT_MS 可配）+ KNOWLEDGE_SEARCH 超时重试一次（仅只读检索，两次均审计）+ 检索失败确定性文案「知识库检索暂时未能完成…请稍后重试」（不再表述为未查询到）+ SecurityConfig 放行 ASYNC/ERROR dispatch。回归：mvn **249/249**（+2）、公网芒果 API/SSE 探针 PASS（KNOWLEDGE_BASE+3 证据）、UI 实测 **4/4**、API **21/21**、浏览器 **9/9**、vitest **62/62**（前端零改动）、部署后 10min AccessDenied/ERROR **0**。无表结构变更，用户会话 31/32 保留。明细 `docs/testing/regression-2026-12-07-mango-tool-timeout.md`。**已提交推送；生产=本地=0.10.6；IDE 8080 需 Rebuild 重启加载 0.10.6**。已知限制承接：VectorRetriever 全量 DB 读取未重构（留待性能优化）、自签名 IP 证书、备份同盘、哈希嵌入待语义 Key
> 2026-12-07 八更新（DEC-057）：完成 **家属邀请码/新建档案修复 + 全项目功能重审（前端 + 后端 0.10.6→0.10.7，均已部署生产）**——用户报「无法生成家属邀请码 + 无法新建档案」，取证三个 P1：**BUG-056** ProfileView 调用 createProfile 未 import（ReferenceError 被静默吞掉）且已有档案用户无新建入口；**BUG-057** 邀请抽屉脚本在但模板从未存在（git 22abf66 起缺失）；**BUG-058** 删除被 screening_detail 外键引用的过敏记录 500（生产日志 fk_detail_profile_allergy 实证，审计中真实命中）。修复：ProfileView 补 import + 档案切换条常显「＋ 新建档案」+ el-dialog 建档表单 + el-drawer 邀请抽屉（VIEW/EDIT、24/168/672h、复制/到期时间）+ 切换档案同步刷新成员列表；ProfileService.deleteAllergy 先置空 screening_detail 引用再删除（沿用 MedicationService 模式）。全功能重审全部真实执行：API 审计 **78/78**（用户端+管理端全接口：认证/401/403、档案/过敏/用药/反应 CRUD、筛查 HIGH/MATCHED、家属邀请→接受→VIEW/EDIT→撤销→拒访→自邀拒、KG、RAG search/reindex 120 文档/1245 分段、Agent 非流式+SSE、会话越权拒、管理端统计/用户/药品/成分/过敏原/规则审核闭环/用药/对话审计消息+工具标记+保留策略 90 天/rag/agent audit/普通用户 403）；浏览器专项 **12/12**（真实点击建档/邀请生成 JWT/过敏弹窗/admin 三页）；浏览器全链路 **9/9**；`verify_prod_0105.mjs` **21/21**；mvn **250/250**（+1）；vitest **67/67**（+5）。部署：前端 bundle **index-CZmaffxd.js**（旧 FDxT8IYW 404）+ 后端 0.10.7 jar `deploy.sh up` 自动预备份，三容器 healthy，**无表结构变更**。测试数据全清理：第二轮经 API 全清；第一轮残留经带 DEC057 守卫的 SQL 精确删除（删除前 mysqldump 备份 6.4MB），**demo 档案 1（名"1"）、过敏 1 条、用户会话 35–40 保留**。明细 `docs/testing/regression-2026-12-07-profile-invite-audit.md`。**已提交推送；生产=本地=0.10.7；IDE 8080 需 Rebuild 重启加载 0.10.7**。承接限制不变
> 2026-12-07 九更新（DEC-058）：完成 **家属备注 + 邀请码 HTTP 降级复制 + 成员列表样式补齐（后端 0.10.7→0.10.8，本地）**——新登记并修复 **BUG-059（P2）**：生产纯 HTTP 非安全上下文 `navigator.clipboard` 不可用（局域网 IP 真实浏览器实证 isSecureContext=false），ProfileView 复制无降级直接抛错点击无反应；修复为 clipboard 优先 + execCommand 降级（沿用 ResultView/RecordsView 既有模式），双路径失败诚实提示。新功能：家属绑定后所有者可设备注——**V009 幂等迁移**加 `profile_access.member_remark VARCHAR(50) NULL`、`PUT /api/family/members/{accessId}/remark`（requireOwner、trim、≤50 字、空白清 NULL、UpdateWrapper 显式 set）、前端成员行「备注」按钮（ElMessageBox.prompt）+ 徽标展示；附带补齐 DEC-057 成员列表从未定义的全组样式类（P3）。回归全部真实执行：mvn **255/255**（+5）、vitest **72/72**（+5）、V009 本地两遍幂等、API 探针 **15/15**（含 403/401/400/404 边界与撤销重接受备注保留）、真实浏览器 **9/9 ×2 轮**（非安全上下文降级复制/备注持久化/清空，0 JS 错误）；测试数据全清理（user 17–24 带守卫删除 leftover=0），临时服务已停。明细 `docs/testing/regression-2026-12-07-family-remark-copy.md`。**已提交推送；生产仍 0.10.7，0.10.8 未部署（部署时生产库需先执行 V009，幂等）；IDE 8080 需 Rebuild 重启加载 0.10.8**。承接限制不变
> 权威依据：`PROJECT_OVERVIEW.md`、`PROJECT_PROGRESS.md`、本文件、`DEVELOPMENT_LOG.md`、`BUG_TRACKER.md`
> 系统名称：**药安鉴**（2026-11-29 由「药安查」更名）

## A. 一句话现状

项目 Vue 3 前端（用户端 8 路由 + 管理端 6 页面）已按 BLISTER 原型完成，保留 Spring Boot、MySQL、JWT 与全部业务逻辑。2026-12-01 依次补齐 F08 用药/反应记录、P4b 家属绑定、P5 AI 辅助建议与 P6 管理端：管理员可完成「新增药品 → 关联成分 → 审核规则 → 用户端生效」闭环；2026-12-02 管理端概览增加 ECharts 饼图并新增跨档案「用药记录」查询页；同日完成阶段九系统测试：后端单测 76/76、真实接口回归 53/53、数据库一致性核查与 6 个页面浏览器验收全部通过，修复 3 个 P2 缺陷，报告见 `docs/testing/TEST_REPORT.md`。同日交付《界面设计文档》`docs/interface-design/药安鉴_界面设计文档.docx`（V1.1：37 页、9 章、19 张真实运行截图，已含 AI 助手页，见 DEC-023/025）。2026-12-02 新增顶部导航「AI 助手」：本地知识库检索 + 规则引擎只读比对，可选外部大模型改写，未配置或调用失败时自动降级为知识库模板（DEC-024）。2026-12-03 完成 AI 助手阶段一「项目分析与总体架构设计」（5 份文档 + 架构图，待人工审核，**未编码**），目标架构为知识图谱 + 混合 RAG + LLM + 单 Agent + 独立规则引擎，见 `docs/ai-assistant/`。2026-12-03 完成 AI 助手阶段二「药物知识库与知识图谱开发」：V002 迁移新增 8 张知识表，10 个 `/api/knowledge/**` 查询接口，CSV/XLSX 导入与错误导出，11 个单测与 16 项真实接口集成断言。同日完成 AI 助手阶段三「药物知识混合 RAG 检索系统」：V003 迁移新增 RAG 文档/分段/版本表，文档上传/解析/清洗/分段/元数据/版本/审核，101 篇种子文档/1185 个分段；BM25 + 向量 + RRF + 图谱增强 + 证据不足与矛盾提示；`POST /api/rag/search`、`GET /api/rag/status` 与 8 个管理端接口；20 条领域测试集 **20/20**、Recall@5=1.0、MRR=1.0、准确率=1.0、P95=128ms。同日完成 AI 助手阶段四「大模型服务与 AI 基础问答」：DeepSeek 接入（Key 仅环境变量、可配置模型/地址/超时、重试与降级）、六类场景 Prompt 独立管理（`prompts.yml`）、V004 会话与消息表、会话 CRUD 与归属校验、`POST /api/ai/chat` 与 SSE 流式 `/api/ai/chat/stream`、回答统一返回 answer/citations/relatedDrugs/riskResult/warning/conversationId；新增 27 个单测（全量 **143/143**），`scripts/verify_ai_chat.ps1` 真实接口 **34/34**（含真实 DeepSeek 多轮问答、无效 Key 降级、注入、SSE），**待人工审核**。同日完成 AI 助手阶段五「药物过敏 AI Agent」：V005 迁移新增工具审计表 `ai_tool_call_log` 与待确认写入草稿表 `agent_pending_write`（数据库 **36 表**），`agent` 包实现 `AgentTool` 统一接口 + `ToolRegistry` 白名单 + 7 个业务工具（药品查询/个人过敏档案/药物成分/风险筛查/知识库检索/用药记录整理/过敏反应记录整理）+ `AgentOrchestrator` 确定性调度（紧急短路、确认写入、注入防护、意图路由、超时/限额、审计、风险一致性）+ 待确认写入两段式流程；接口 `POST /api/ai/agent/chat`、`/chat/stream`（SSE）、`GET /tools`、`GET /audit` 与 `GET /api/admin/agent/audit`；后端升级 **0.6.0**。新增 30 个单测覆盖 12 类场景，全量 `mvn test` **173/173**；`scripts/verify_agent.ps1` 真实接口 **48/48**（筛查 MATCHED/HIGH 来自规则引擎、草稿→确认→真实写入→清理、跨用户档案 DENIED、紧急短路、审计核对、SSE），**等待人工验收**。同日完成 AI 助手阶段六「Vue 3 AI 助手前端开发与业务集成」：后端 V006 迁移新增 `risk_details_json`/`evidence_json` 两列（版本 0.7.0，`mvn test` 173/173）；前端重写 `/assistant`（对话首页 + 流式对话 + 历史会话抽屉），新增 `RiskResultCard`（四态风险卡片）、`EvidencePanel`（可展开证据）、`ConfirmCard`（待确认写入）三组件与 `api/ai.js`（SSE fetch 流式：停止/超时/断线重试）、`utils/markdown.js`（marked + DOMPurify 消毒）；vitest 前端单测 **25/25**、`npm run build` 通过；浏览器验收三组全过（流式回答与工具摘要、风险卡片四要素、证据展开、草稿→确认写入 WRITE SUCCESS、历史切换、控制台无报错、390px 断点无溢出）；测试数据已清理，**等待人工验收**。部署与答辩材料尚未完成；阶段残余问题统一登记在 `BUG_TRACKER.md`。

2026-12-03 完成 AI 助手阶段七「全链路测试与安全验收」：`mvn test` **174/174**、`verify_agent` **48/48**（0.7.1 回归）、`verify_knowledge_graph` 16/16、`verify_ai_chat` 34/34、`evaluate_rag` **20/20**（Recall@5=1.0、MRR=1.0、P95=137ms；阈值 0.05/0.10/0.20/0.30 对比后保留默认 0.10）、`verify_stage7` **35/35**（医疗 M01-M10 / 安全 S01-S09 / 性能实采 / 异常）、`verify_stage7_exceptions` **16/16**（LLM 不可达/错误 Key/无 Key/Embedding 不可达故障注入，规则引擎均不受影响），真实接口断言合计 **169/169**。唯一产品缺陷 **BUG-020**（P2，缺必填参数 500→400）已修复并回归，后端升级 **0.7.1**；P0=0、P1=0。测试数据已清理（TEST-KG 残留物理删除、236 条测试会话软删除、`TEST-%` 归零）。交付 `docs/testing/AI_TEST_PLAN.md`、`AI_TEST_REPORT.md`、`AI_SECURITY_REVIEW.md`、`AI_MEDICAL_SAFETY_REVIEW.md` 与明细 JSON；覆盖缺口/已知限制登记 BUG-021/022。「开发前构思说明」规则已写入 `.trae/skills/project-handover/SKILL.md` §1b。**阶段七结束按要求停止，不部署**（DEC-033）。

2026-12-03 完成 AI 助手阶段八「云服务器部署」（DEC-034）：确认仓库 `http://106.53.194.250:90/202401020204/AllergyLLM.git` 与服务器阿里云 ECS **101.37.241.65**（Alibaba Cloud Linux 3，2vCPU/1.8GB+2GB swap，ssh 别名 `xiaomi-server`；与 MiShop/TCM 共存，增量接入不破坏既有服务），固定事实已写入必读文档 SKILL.md §〇。后端升级 **0.8.0**（actuator 健康检查、移除 JWT 默认密钥、application-prod.yml、CORS 环境变量化），前端支持 `/yaoanjian/` 子路径。生产 `/opt/yaoanjian` 三容器（mysql:8.0.34 仅内网 / backend / nginx）全部 healthy，公网 **`http://101.37.241.65/yaoanjian/`** 与 **`https://101.37.241.65/yaoanjian/`**（自签名 IP 证书，无域名）上线检查 **16/16** 通过；36 表、知识种子与本地逐表一致；备份 cron + 独立库恢复演练（行数比对）+ 回滚演练通过；日志密钥 0 泄露；共存服务回归正常。部署期修复 BUG-023（P1，drug 表 8 字段 schema 漂移→V007 迁移）、BUG-024（P2，dash 不支持 /dev/tcp 健康检查）、BUG-025（P2，restore.sh 引号）。已知限制：无域名 HTTPS、备份同盘无异地、1.8GB 共享内存、本地哈希嵌入（BUG-021/022 承接）。交付 `deploy/` 全套与 `docs/deployment/` 四份文档 + 冒烟明细 JSON。本地提交完成，**推送与 tag v1.0.0 待用户确认**；按要求阶段八结束后停止。

2026-12-04 用户实测反馈修复（DEC-035，后端 **0.8.1**）：**BUG-027**（P1，前端）SSE 正常收到 `event:done` 后连接关闭仍误报「流式连接意外结束」——`api/ai.js` 增加 settled 标记，done/error 之后的 reader 结束与 catch 不再报错；**BUG-028**（P1，后端）「每次吃芒果都会过敏」等非药品提问被误路由到筛查澄清模板并误标「模型服务不可用」——`AgentOrchestrator` 无药品澄清分支增加强筛查意图/药品语境关键词门槛，其余落入 KNOWLEDGE_SEARCH+LLM；确定性规则直答的 warning 改为「本次回答由平台确定性规则生成」，前端降级横幅同步改为中性文案。回归：`mvn test` **177/177**、vitest **29/29**、`npm run build`（含 `/yaoanjian/` 生产参数版）通过；8085 真实接口验证芒果提问走 DEEPSEEK 且如实回答证据不足、SSE meta→delta*→done 完整。测试会话已清理，测试进程已停止。**IDE 8080 需 Rebuild 后重启才能生效 0.8.1；生产镜像仍为 0.8.0，重新部署待用户确认**。明细见 `docs/testing/regression-2026-12-04.md`。

2026-12-04 通用知识兜底 + CRAG 外部增强（DEC-036，后端 **0.10.0**）：解决「库外科普问题（如芒果有哪些过敏原）调了模型却只答未收录」。① KNOWLEDGE_SEARCH 完全未命中且通过科普门禁（非药品语境、非档案意图）时切换 `generalKnowledge` 提示词允许模型通用知识作答，确定性护栏强制来源声明 + 「不含正式风险等级」，riskResult 恒为 null；② 同一 BAD 分支挂 WEB_SEARCH 工具（CRAG）：Bing 网页抓取免费基础源 → 失效自动切换博查 API（Key 仅环境变量；**Key 有效但账户无余额 403，充值前付费兜底不生效**），外部证据 EXTERNAL/UNVERIFIED 永不进规则引擎；限额 10 次/人/日 + 全局 200 次/日 + 30s 间隔（MySQL 原子扣减，DENIED 不计数）；③ answerSource 五态（RULE_ENGINE/KNOWLEDGE_BASE/LLM_GENERAL/LOCAL_TEMPLATE/EXTERNAL_AUGMENTED）V008 加列持久化，SSE 与历史全链路携带，前端来源徽章区分已审核/未审核；④ 修复 BUG-029「我的过敏原」被知识检索劫持（isProfileIntent 优先路由 PROFILE_ALLERGY）。药品事实证据唯一（M09 拒答实测保持）、规则引擎风险权威、紧急 120 短路均回归通过。验证：`mvn test` **209/209**、vitest **32/32**、`npm run build` 通过、`scripts/verify_general_knowledge.ps1` **27/27**（8081 实测 Bing 基础源成功、限流 DENIED 降级、配额 3/10 核对）。明细 `docs/testing/regression-2026-12-04-v0.10.md`。**未提交未部署；IDE 8080 需 Rebuild 后重启加载 0.10.0**。

2026-12-04 晚 输出纪律 + 话题范围门禁 + 限额调整（DEC-037，后端 **0.10.1**）：针对用户 17:30 实测「常见过敏原被答成个人档案 + 暴露内部工具叙述」。① 取证：实测走 IDE 8080 旧进程（0.8.1，DB 会话 307 answer_source 全 NULL），档案劫持已由 BUG-029 在 0.10.0 修复，**需 Rebuild 重启**；② `prompts.yml` 四场景加输出纪律（只答所问、禁叙述工具/检索/审核机制、查不到统一「未查询到相关信息」、仅草稿才引导确认、无关问题礼貌拒答），`AgentOrchestrator`/`ChatService` 兜底措辞同步去内部字眼；③ 最终兜底前加确定性话题门禁（TOPIC_KW 宽词表覆盖吃/喝/身体/不舒服等口语词 + ≤12 字追问豁免），无关问题 RULE_ENGINE 直答拒答零工具零模型；④ 外部搜索单用户日限额 10→**50**（全局 200/日与 30s 间隔不变）。验证：`mvn test` **213/213**、`verify_general_knowledge.ps1` **35/35**、`verify_ai_chat.ps1` **34/34**（首轮 12 FAIL 为 PS 5.1 脚本编码缺陷，修脚本后全过）；实测常见过敏原→LLM_GENERAL 精确科普零档案工具、「今天吃了芒果身体不舒服是为什么」正常回答、写诗请求确定性拒答。明细 `docs/testing/regression-2026-12-04-v0.10.1.md`。**未提交未部署**。

2026-12-04 晚 外部检索改写与相关性门禁 + 红旗分层（DEC-038，后端 **0.10.2**）：针对用户评审「俺刚刚吃了点西瓜 感觉身体不舒服」证据面板 5 条全是「俺」字典释义（审计 log_id 183 取证：旧改写整句口语进 Bing）。① `WebSearchService` 改写 v2：FILLER 口语填充词剔除 + SUBJECT 主体词表抽取 →「西瓜 过敏 症状 原因」；② 相关性门禁 v2：标题+摘要必须命中医学领域词，含主体词时还须命中主体词或泛类目词（食物/水果等），全过滤视为该源 FAILED 审计留痕自动切下一源（门禁 v1 曾被「西瓜视频」同名品牌页穿透，验证实测捕获后收紧）；③ `prompts.yml` generalKnowledge 加红旗分层强制（呼吸困难/喉头紧缩/全身荨麻疹等→立即 120 或急诊）、结尾追问 ≤2 项、禁弱化表述，字数 300→400。验证：`mvn test` **219/219**、`verify_general_knowledge.ps1` **40/40**；实测西瓜问题 Bing 品牌页被拦→**博查兜底首次真实 SUCCESS**、证据 5 条全部为西瓜过敏医学科普页、回答含红旗分层+追问+无弱化表述。明细 `docs/testing/regression-2026-12-04-v0.10.2.md`。**未提交未部署**。

2026-12-04 晚 回答话术信任修复 + 前端工具调用摘要移除（DEC-039，后端 **0.10.3**）：针对用户实测奶茶场景（会话 375 消息 766/768）「正文内部话术损信任 + 底部工具调用摘要暴露机制」。① 取证：`applyGeneralGuards` 强制注入来源前缀与「规则引擎」后缀，且被模型多轮模仿（消息 768 实际 KNOWLEDGE_BASE 仅调档案工具却自称「综合外部网页检索」）；② 后端删前缀注入/SSE 前缀推送/generalPrefix，保留绝对安全纠正，免责改「缺失才补」中性话术；③ `prompts.yml` 来源纪律：正文禁「外部网页检索/未经平台审核/知识库/工具调用」字眼、禁复述历史话术，科普只自然提及机构名、档案可直接说明、常识不提来源；④ 前端 `AssistantView.vue` 删工具摘要行（ConfirmCard 与 warning 合规区保留）；⑤ SKILL 新增 §1c 技术改进记录强制要求。合规声明保留在 warning 区与证据 UNVERIFIED 徽章，红线不放松。验证：`mvn test` **220/220**、vitest **32/32**、`verify_general_knowledge.ps1` **41/41**；SQL 扫描新回答正文内部话术 0 命中。明细 `docs/testing/regression-2026-12-04-v0.10.3.md`。**未提交未部署**。

2026-12-05 服务器错误排查 + 导航点击震动移除（DEC-040，纯前端，后端保持 **0.10.3**）：① 用户报「IDE 后端访问网站服务器错误」——取证当前 IDE 进程 PID 1708（13:31 启动）已加载 0.10.3，全量约 28 项真实接口（登录/档案/药品/筛查 screeningId=24 MATCHED-HIGH/advice/会话 91 条与消息回读/agent 三例/SSE/rag/admin）全部通过，DB 当日无失败调用；根因为 13:31 重启前的旧 IDE 进程（12-04 Maven 重建后旧 JVM 类过期/混载），重启后问题已消失，本轮未改后端代码。② BUG-042（P3）：`ledger.css` 删 `@keyframes nav-tap`（translateX ±1.5px 抖动），`.nav__link:active/.admin-nav__link:active` 改 `opacity: 0.72`，保留轻按反馈不位移。vitest **32/32**、`npm run build` 通过，5173 HMR 生效。明细 `docs/testing/regression-2026-12-05-nav-tap.md`。**未提交未部署**。前端丰富方案已构思（会话搜索/导出、证据来源预览、档案反应时间线、成分关系图、记录筛选导出、骨架屏、深色模式、风险对比），按 SKILL §1b 待用户确认后实施。

2026-12-05 前端丰富方案 1/3/4/6 实施（DEC-041，纯前端，后端保持 **0.10.3**）：用户确认实施 4 项。① 会话搜索导出：AssistantView 历史抽屉标题关键词过滤 + 「导出」按钮生成 Markdown（Blob 下载，含风险摘要/合规声明/免责，不含 toolCalls）；② 反应时间线：RecordsView「列表/时间线」切换 + 新组件 ReactionTimeline（severity 色点，编辑删除沿用 canEdit）；③ 成分关系图：DrugDetailView 药品→成分→过敏原三列 ECharts 图（新组件 IngredientGraph + utils/ingredientGraph），数据走已有接口 `/knowledge/ingredients/{id}/allergens`（api 新增 listIngredientAllergens），**仅 APPROVED 关联**、活性成分优先前 10、Promise.allSettled 失败降级、空态"未查询到关联不等于安全"；④ 骨架屏：新组件 SkeletonBlock（lines/table/detail/chat），替换药库列表/药品详情/助手历史加载提示。vitest **43/43**（+11）、`npm run build` 通过（2331 modules），5173 HMR 生效。明细 `docs/testing/regression-2026-12-05-frontend-enhancements.md`。**未提交未部署**。已知限制：未做浏览器人工实测。未实施方案剩余：② 证据来源预览、⑤ 记录筛选导出、⑦ 深色模式、⑧ 风险对比（构思见 DEC-040，实施前仍需 §1b 确认）。

2026-12-05 全站页面标题说明性小字移除（DEC-042，纯前端，后端保持 **0.10.3**）：按用户截图示例删除各页主标题下的说明性副文——用户端 6 页（SearchView/RecordsView/CommonDrugsView/DrugDetailView/AssistantView 页头与首页简介/LoginView）+ 管理端 6 页 admin-sub + RecordsView 侧栏「复诊摘要」说明与「统计窗口」注释，共 14 处文案；同步清理死样式（.lede-sub/.rec-sub/.side-body/.login-sub/.home__desc/admin.css .admin-sub）。**刻意保留**：同意书法定告知、空态提示、只读提示、规格选择安全提示、合规免责与「未命中不等于安全」。rg 残留 0、vitest **43/43**、`npm run build` 通过，5173 HMR 生效。明细 `docs/testing/regression-2026-12-05-copy-cleanup.md`。**未提交未部署**。

2026-12-05 晚 AI 助手身份净化 + 管理端对话审计与定期清理（DEC-043，后端 **0.10.4**）：① 用户端删「通用知识 · 未审核」等来源徽章（AssistantView）、EvidencePanel 琥珀提示框、后端 warning 未审核/外部检索降级/限额话术（AgentOrchestrator 删 webNote/webSearchNote/buildWarning 拼接）；历史旧 warning 前端 `utils/warningText.js` sanitizeWarning 固定整句过滤。**红线保留**：基础免责、「本次未调用正式风险筛查服务…」、「未命中不等于安全」、注入/确定性规则提示、RiskResultCard、证据列表与单条来源「未审核」小标；answerSource/evidence 等审计字段照常落库。② 管理端新增 `AdminConversationController`（`/api/admin/ai/conversations`、`/{id}/messages`、`/{id}/tools`、`/audit-policy`、`/cleanup`）+ `AdminConversationService`（用户名过滤分页、消息回读含证据/工具/来源/完整 warning）+ 前端 `admin/AdminConversationsView.vue`（菜单 07「对话审计」，抽屉详情标注检索了哪些知识与检索词，手动清理按钮）。③ `AiAuditCleanupService` `@Scheduled` 每日 03:30 清理三表超期数据（`app.audit.retention-days` 默认 90、`cleanup-enabled` 默认 true、`cleanup-cron` 可配置，环境变量 AI_AUDIT_*），`AllergyApplication` 加 `@EnableScheduling`；**复用既有三表，无表结构变更、无新迁移**。验证：`mvn test` **233/233**（+13）、vitest **48/48**（+5）、`npm run build` 通过、`scripts/verify_admin_ai_audit.ps1` **33/33**（权限 401/403、warning 净化、审计与实时回答一致、清理 cutoff 90 天前删 0 条）。测试会话 391/392 已软删除，8081 验证进程已停止。明细 `docs/testing/regression-2026-12-05-admin-ai-audit.md`。**未提交未部署**。已知限制：cron 03:30 真实触发未等到验证（逻辑经手动接口+单测覆盖）；审计页未做浏览器人工实测。

2026-12-05 深夜 知识库数据丰富 + 药品图片补齐（DEC-044，**纯数据无代码改动**，后端保持 **0.10.4**）：① 成分 **203→290**（+87，复方感冒药/中成药/OTC 外用缺失成分）、药-成分关联 **19→220**（+201，覆盖 117 药，有成分药 133/139），复方组成经博查多源核验（证据 `scripts/_dec044_bocha_results.json`）。② 规则 APPROVED **3→78**：60 条既有 PENDING + 15 条新建按用户授权「有权威证明的直接审核通过」批准（DIRECT 类教科书级药理分类），**10 条含糊 CROSS/RELATED 留 PENDING**（旧 18/24/46/69-72 + 新水杨酸/格列吡嗪/格列美脲），PENDING 不进风险判定。③ 15 篇过敏科普平台整理撰写（依据中国药典2020/WHO IUIS/WAO/EAACI NIAID/中华医学会共识，不复制正文）APPROVED 入库：RAG 文档 **116**、分段 **1230**、来源 **160**（+163 科普汇编）。④ DailyMed 公开接口补图 **38 张**（39 目标，drug 211 无候选；drug 9 NON-ASPIRIN 误配与 drug 3 胶囊未匹配已修正并人工看图核实），`drug.image_url` 分布 **jpg 101/svg 37/无图 1**。⑤ BUG-043（P2）：drug 146 开塞露适应症/用法误存英文滴眼液文本，核实后修复并关联甘油 ACTIVE。验证：RAG 固定测试集 **20/20**（Recall@5=1.0、P95=744ms）、新科普检索 **5/5**、Agent+筛查 **9/9**（「常见过敏原」「芒果」改走 KNOWLEDGE_BASE 不再拒答，阿莫西林仍 MATCHED/HIGH，青霉素V钾片新规则 MATCHED/HIGH）。测试会话 394/395 已删除。明细 `docs/testing/regression-2026-12-05-knowledge-enrichment.md`。**未提交未部署**。已知限制：6 顺势疗法 US 药无成分映射（200/201/210/211/215/226）、37 中文药 SVG 占位图、`verify_general_knowledge.ps1` 芒果/常见过敏原旧断言待同步（科普入库后走 KNOWLEDGE_BASE 属预期改善）。

2026-12-05 深夜 国内药品占位图与缺失字段补全（DEC-045，数据丰富 + 前端小修，后端保持 **0.10.4**）：① 博查付费图搜补中文药商品图 **27 张写库**（38 目标，`frontend/public/img/drugs/cn-{id}.jpg`，每张人工看图复核厂商/批准文号/剂型；**11 药判错或无可靠图删文件保留占位**：111/134/148/149/179/184/190/191/195/198/211，其中 134/179/190 厂商错配、148 保健食品图、149 招标广告、191/195 DB 演示组合市场不存在），`drug.image_url` 分布 **jpg 128/svg 10/无图 1**；清单 `scripts/_dec045_image_manifest.json`（含来源 URL）、SQL `_dec045_image_updates.sql` 已执行。② CN 药 1/2/3/184 五说明书字段+英文名（博查多源证据 `_dec045_text_digest.txt`/`_dec045_storage_digest.txt`；184 限定优泌林R 常规型）、179 英文名；36 个 US 药按 openFDA 标签只补空字段（`_dec045_openfda_evidence.json`；6/211 首轮品牌错配已重查修正 `_dec045_openfda_fix.json`；顺势疗法药加 FDA 未评估声明、OTC 无禁忌段用 Warnings 加前缀、规格仅单剂量填）。139 药英文名/用法用量/适应症/禁忌空字段**归零**；不良反应空 **31**/贮藏空 **27**/规格空 **18** 属证据缺失不编造。③ 4 篇 CN 说明书 RAG 上传审核（`scripts/dec045-labels/*.md`，sourceId 29，DRUG_LABEL，version 2.0）：RAG 文档 **120**、分段 **1245**、来源 **160**。④ BUG-044（P3）：`DrugDetailView.vue` 图片来源标注 `endsWith('.jpg')` 会把 cn- 博查图错标 DailyMed → imgSourceNote 三态（cn- 博查/其他 jpg DailyMed/占位示意）；api-note 条件 `==='openFDA'` 与存量 'openFDA:fetch' 不匹配 → startsWith。⑤ 幂等脚本 `scripts/enrich_drugs_dec045.mjs` 可重跑（只补空字段+RAG 标题去重），结果 `_dec045_enrich_result.json` 失败 0。验证：RAG **20/20**（Recall@5=1.0、MRR=1.0、P95=793ms）、vitest **48/48**、build 通过、5173 cn-101/cn-151.jpg 均 200。明细 `docs/testing/regression-2026-12-05-cn-drug-enrichment.md`。**未提交未部署**。已知限制：11 药无可靠图、OTC 缺段落字段留空、US 批准文号约定 NULL、未做浏览器人工实测。

2026-12-06 RAG 已知限制优化构思 + 手绘风格 ER 图（DEC-046，**纯文档/设计交付无代码改动**，后端保持 **0.10.4**）：① `docs/ai-assistant/AI_RAG_OPTIMIZATION_PLAN.md` 对 AI_RAG_DESIGN §15 六条限制逐条构思——语义 Embedding（已有 `app.rag.embedding.*` 配置零代码接 BGE-M3 API；自部署 TEI 需 2GB+ 内存生产 1.8GB 放不下）、测试集 20→50–100 条分层独立金标（hold-out 冻结，覆盖 DEC-044/045 新内容）、BM25 启动预热+单文档增量（独立索引服务当前规模暂缓）、冲突检测扩剂量/禁忌/版本维度+来源权威分级（**仍提示非裁决**）、扫描 PDF PaddleOCR 分支（标低置信人工审核不放松）、k6 并发压测（开发机为主不虚构数据）；优先级 P1=Embedding+测试集、P2=预热+压测、P3=冲突扩展+OCR。**均未实施，实施前需 SKILL §1b 确认**。② `scripts/draw_er_diagram.mjs` 生成 `docs/design/ER_DIAGRAM.drawio` 三页 Chen 记法 ER 图（复用用户手绘参考样式：矩形实体/菱形联系/1-N 基数标签，按 information_schema 真实外键绘制；第1页核心业务 12 实体/14 联系、第2页知识图谱 16/16、第3页 AI 助手与 RAG 15/9），`D:\draw` draw.io CLI 导出 `er-page1-core.png`/`er-page2-knowledge.png`/`er-page3-ai-rag.png` 逐张目检通过。③ 核实实际业务表 **37 张**（V008 新增 ai_web_search_usage 后；历史文档口径 36，见 §B/§L 更正）。零代码改动无新 BUG 编号，不需回归测试（沿用 233/233、48/48 基线）。**未提交未部署**。

2026-12-06 RAG 六项优化实施（DEC-047，后端 **0.10.5**）：按 `AI_RAG_OPTIMIZATION_PLAN.md`（DEC-046 构思，用户确认「综合选择每项最优方案」）实施。① 语义 Embedding：`scripts/enable_semantic_embedding.ps1` 一键脚本（注入 AI_EMBEDDING_* → 重启 → 全量重索引 → v1/v2 重测），**待 Embedding Key 未真实启用**（评测仍 LOCAL_HASH）；② 测试集 v2：`docs/ai-assistant/test-data/rag_testset_v2.json` **60 条 9 类别**冻结，`evaluate_rag.ps1` 增 forbiddenTerms 负向断言与 byCategory 报表，实测 **55/60**（Recall@5=0.96、MRR=0.8807、P95=156ms、Max=225ms、Avg=121.3ms）；5 失败（V2-21/23/51/53/54）DB 取证为真实检索缺陷，登记 **BUG-045（P2 库外药名误召回）/BUG-046（P3 单字过敏原/口语症状召回缺口）**，单字守卫不放松、不为通过率改金标；③ BM25 启动预热：ApplicationReadyEvent 异步预热 + 单文档变更增量失效，v1 回归 **20/20**、P95 **793→286ms**（Max=327ms、Avg=189.8ms）；④ 冲突检测保守增强：来源权威分级 + 日期 + 版本提示（**仍提示非裁决**；剂量/禁忌维度因误报风险不做）；⑤ OCR：`PdfDocumentParser` 外部命令分支（RAG_OCR_ENABLED 默认 false）+ `scripts/ocr_pdf.py`（PaddleOCR），stub 单测 5 条通过，真实引擎待 Python 3.10–3.12（本机 3.15 无 paddle wheel）；⑥ k6 压测：`scripts/loadtest/` 三场景（drug/rag/SSE），8081 真实跑 3m20.7s **exit=0 全阈值通过**——checks 3826/3826、http_req_failed 0/1940、drug avg=12.42ms/p95=16.06ms、rag avg=95.07ms/p95=118.67ms、SSE avg=2.25s/p95=3.37s 零错误（7108 事件）、RSS 峰值 913.3MB、MySQL Threads_connected 恒 11，原始数据 `docs/ai-assistant/test-data/loadtest/`。验证：`mvn test` **247/247**（+14）。明细 `docs/testing/regression-2026-12-06-rag-optimization.md`。**未提交未部署**。

2026-12-06 后端启动时序竞态修复 + 开发就绪自检（DEC-048，**纯前端+脚本，后端保持 0.10.5**）：用户实测登录「无法连接服务器」多次复发，登记并修复 **BUG-047（P3）**。取证：直连 health **200 UP**、经代理登录 **200 返回 token**——根因为**启动时序竞态**（前端秒级就绪、Spring Boot 冷启动数十秒，窗口内登录被 Vite 代理拒连即报错），非代码回归。修复：`frontend/src/api/http.js` 拦截器对连接级失败（无响应/502/≥500 且 data 非对象）先 `waitForBackend()` 探测就绪（GET /api/auth/login，最多 **20 次×1.5s≈30s**，probe 可注入）再重试一次（`_backendRetried` 防循环；ECONNABORTED 超时与真实后端 JSON 500 不重试），等待时提示「后端服务尚未就绪，正在等待启动…」一次；新增 `scripts/check_dev_ready.ps1`（8080 健康+5173 监听+代理登录三段自检，UTF-8 BOM）。**第二轮复发（01:12–01:17）**：后端 01:08 重启（PID 3844）、vite 01:12 重启（PID 41344），用户点击仍落冷启动窗口、原 12s 等待不足→增强至 30s；正确 JSON 复测直连与双代理登录均 200（PS curl 内联 JSON 转义曾产生假 500，改 `--data @file`）。回归：vitest **53/53**（+5）、`npm run build` 通过、真实链路 200、自检实跑通过。明细 `docs/testing/regression-2026-12-06-backend-startup-race.md`（§6）。已知限制：真实停机窗口未复现（不停用户 IDE 进程），等待-重试由单测覆盖；SSE ai.js 未改动。**未提交未部署**。

## B. 运行与验证环境

- 前端：`frontend/`，Vite 开发服务，当前实例 `http://localhost:5173/`（2026-12-05 实测 node PID 40072，`vite.config.js` 默认端口 5173；旧文档中的 5199 实例已不存在）。
- 后端：最新构建 `backend/target/allergy-platform-0.10.6.jar`（2026-12-07 检索超时修复：8s 超时 + KNOWLEDGE_SEARCH 重试 + 失败诚实文案 + ASYNC 放行，DEC-056；**生产镜像同为 0.10.6**）。日常开发由 IDE `AllergyApplication` 运行配置启动 8080（DEC-032：命令行 jar 与 IDE 二选一，不占用 8080）；前端 5173 代理指向 8080。IDE 8080 当前仍为 0.10.5 类，需 **Rebuild 后重启 IDE 运行配置**加载 0.10.6，前端 `npm run dev` 重新启动；IDE 运行配置 `.run/AllergyApplication.run.xml`（git 忽略）已含 DB_PASSWORD/JWT_SECRET/LLM_API_KEY/WEB_SEARCH_API_KEY。本地验证可用 `backend/.run/start-8081.ps1`（git 忽略，读运行配置环境变量在 8081 起 jar，默认 0.10.6）。命令行 Maven 构建：mvn 不在 PATH，用 `$env:JAVA_HOME="C:\Users\tom\.jdks\ms-17.0.19"` 后调用 `D:\java\ide\IntelliJ IDEA 2026.2.1\plugins\maven-plugin\lib\maven3\bin\mvn.cmd`（DEC-043 踩坑；本轮亦可用 `C:\Users\tom\.m2\wrapper\dists\apache-maven-3.9.16\56ba1f9f\bin` 加入 Path）。
- **生产环境（2026-12-03 上线）**：`ssh xiaomi-server` → `/opt/yaoanjian`；访问 `http(s)://101.37.241.65/yaoanjian/`（HTTPS 自签名 IP 证书）；API 前缀 `/yaoanjian/api`，健康检查 `/yaoanjian/actuator/health`。生产密钥仅在服务器 `/opt/yaoanjian/.env`（600，不入仓库/文档）；生产账号 admin/demo 口令由用户另行保管（部署会话已单独告知）。运维命令见 `docs/deployment/SERVER_OPERATIONS.md`；**严禁破坏共存服务 MiShop/TCM**。
- 数据库：本机 MySQL 8.0.34，库 `allergy_llm`（**37 表**（2026-12-06 DEC-046 按 information_schema 核实；历史口径 36 表）：20 原有 + 8 知识图谱 + 1 知识版本 + 2 RAG + 1 RAG 版本 + 2 AI 会话 + 2 Agent 审计/草稿 + 1 外部搜索限额 `ai_web_search_usage`（V008）；`ai_conversation_message` 含 risk_result/risk_details/evidence/tool_calls 四类 JSON 快照列）。ER 图见 `docs/design/ER_DIAGRAM.drawio`（三页 Chen 记法 + 三张 PNG）。
- 后端启动必须注入环境变量，**密码不写入仓库、不写入本文档**；本机默认 JDK 命令异常，需使用 `C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe`：

```powershell
$env:DB_PASSWORD="<用户本地提供>"
$env:JWT_SECRET="<至少 32 字符的随机串>"
# 可选：配置外部 AI 模型；不配置时自动使用本地规则模板
# $env:AI_BASE_URL="https://api.openai.com/v1"
# $env:AI_API_KEY="<模型服务密钥>"
# $env:AI_MODEL="gpt-4o-mini"
# $env:AI_TIMEOUT_MS="8000"
# 可选：配置 RAG Embedding；不配置时使用 local-hash-ngram-v1 兜底
# $env:AI_EMBEDDING_BASE_URL="https://api.siliconflow.cn/v1"
# $env:AI_EMBEDDING_API_KEY="<Embedding 服务密钥>"
# $env:AI_EMBEDDING_MODEL="BAAI/bge-m3"
# $env:AI_EMBEDDING_VERSION="2024-01"
# 可选：配置基础问答大模型（DeepSeek）；Key 只能通过环境变量注入，不写入仓库
# $env:LLM_API_KEY="<DeepSeek API Key>"
# $env:LLM_BASE_URL="https://api.deepseek.com/v1"
# $env:LLM_MODEL="deepseek-chat"
# 未配置 LLM_API_KEY 时基础问答自动降级为本地知识模板
# 可选：CRAG 外部增强（v0.10）；不配置 Key 时仅用免费 Bing 网页抓取基础源
# $env:WEB_SEARCH_API_KEY="<博查 API Key>"
# $env:WEB_SEARCH_ENABLED="true"
# $env:WEB_SEARCH_PER_USER_DAILY="50"; $env:WEB_SEARCH_GLOBAL_DAILY="200"; $env:WEB_SEARCH_MIN_INTERVAL_MS="30000"
C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe -jar backend\target\allergy-platform-0.10.6.jar
```

- 前端启动：

```powershell
cd frontend
npm run dev -- --host 127.0.0.1 --port 5173
```

- **开发启动顺序（BUG-047，DEC-048）**：先启动 IDE 后端并等待启动完成（冷启动数十秒），再在前端登录；`http.js` 对连接级失败会自动探测就绪（GET /api/auth/login，最多 **20 次×1.5s≈30s**）并重试一次，等待期间提示「后端服务尚未就绪，正在等待启动…」。一键自检：`powershell -File scripts/check_dev_ready.ps1`（8080 健康 + 5173 监听 + 代理登录三段）。2026-12-06 01:08 IDE 8080 重启（PID 3844，0.10.5 类，health UP）；第二轮复发取证为用户点击落冷启动窗口，等待预算已由 12s 增强至 30s。

- **访问地址辨析（DEC-049）**：本机开发一律用 `http://localhost:5173/`；`10.138.68.165` 是**本笔记本的校园网 WLAN IP（Hnzyydx-xyw），不是云服务器**，本机经该地址页面/登录实测均 200，其他设备访问不通最可能为校园网 AP 客户端隔离（防火墙已放行 node）；真正的云服务器为阿里云 `http://101.37.241.65/yaoanjian/`（实测 200、health UP；生产版本 **0.10.6**，DEC-056 已部署，与本地一致）。

- 验证账号：`user / 123456`（`profileId=7`，档案「我的过敏档案」）。2026-11-29 验证时在该档案写入一条**测试用**过敏记录：青霉素类（重度、医生已确认、临床记录、备注「验收测试数据」）。
- 验证用筛查样本：#12 阿莫西林胶囊 → MATCHED / HIGH（命中）；此前的 #11 为 MATCHED / UNKNOWN（未命中）。

## C. 技术栈与目录

- 前端：Vue 3 + Vite + Vue Router + 自定义 reactive store + Axios + Element Plus。
- 后端：Spring Boot 3.2 + MyBatis-Plus + MySQL + JWT。
- 关键目录：
  - `frontend/src/styles/tokens.css`：BLISTER Token（纸、墨、铝箔、处方红；旧变量名到新值的兼容映射）。
  - `frontend/src/styles/ledger.css`：全局重置、顶栏、按钮/输入/标签/印章、抽屉、Element Plus 映射、响应式与打印。
  - `frontend/src/components/BlisterBoard.vue`：药板组件（有效成分/辅料分组、动态列宽、stagger 入场、命中冲压、gapcell）。
  - `frontend/src/components/`：`AppLayout.vue`、`ToolDrawer.vue`、`SpectrumBar.vue`、`ScanRitual.vue`、`AllergenModal.vue`、`DoseIcon.vue`、`AppIcon.vue`、`RiskGauge.vue`（已不被结果页使用）。
  - `frontend/src/views/`：登录、同意、档案、查药、候选、结果、记录。
  - `docs/design/design-system.md`：当前 BLISTER 设计系统；`docs/design/archive/` 与 `reference/v1.2/`：历史资料（仅追溯）。

## D. 路由与页面职责

| 路由 | 页面 | 说明 |
| --- | --- | --- |
| `/login` | 登录 / 注册 | 账号密码 + JWT；协议勾选；左侧问题句 + 右侧纸面表单 |
| `/consent` | 敏感信息单独同意 | 同意书编号、处理规则、签署位；状态存 `localStorage['allergy.consent.v1']` |
| `/profile` | 我的过敏档案 | 档案抬头 + 已核验大数字 + 四列过敏清单 + 诚实提示 + 档案变更 + 最近筛查 / 家庭档案成员管理（生成邀请码、粘贴接受、VIEW/EDIT 权限切换、移除与退出共享） |
| `/search` | 查药 | 左大标题 + Rx 搜索条 + 最近关键词；右过敏档案卡与本月统计；下最近筛查三行台账 |
| `/candidates` | 候选药品 | 剂型/厂商索引筛选、平铺台账、同名多规格提示、上次筛查结论 |
| `/common-drugs` | 常见药品 | 本地药库分页列表、关键词筛选、整行进入详情、手动页码跳转与越界提示 |
| `/assistant` | AI 助手 | 顶部导航第 5 项；对话检索本地药品/过敏原/已审核规则，可按当前档案只读比对；展示依据引用、模型来源与降级提示；不写入筛查记录 |
| `/drugs/:id` | 药品详情 | 本地药品基本信息、说明书字段、图片与来源；未获得的数据留空 |
| `/result/:id` | 筛查结果 | 药品抬头 + 左侧药板（有效成分/辅料）+ 右侧 sticky 结论栏 + 判定依据表 + AI 辅助建议（解释/替代方向/就医提醒/应急处理，可降级）+ 药品信息 |
| `/records` | 用药与反应记录 | 用药记录与反应日志的录入、编辑、删除与分页列表；筛查台账、复诊摘要、近 90 天统计 |
| `/admin/overview` | 管理端概览 | 用户、档案、药品、成分、过敏原、规则与筛查统计卡片；ECharts 饼图（规则审核分布、筛查风险分布、用户账号状态） |
| `/admin/users` | 用户管理 | 用户分页、关键词/角色/状态筛选、启用与停用（禁止停用自己、保留至少一个管理员） |
| `/admin/drugs` | 药品与成分 | 药品分页/新增/编辑、药品-成分关联与取消关联 |
| `/admin/rules` | 规则审核 | 规则筛选、新建待审核规则、通过/驳回并填写原因 |
| `/admin/medications` | 用药记录 | 跨档案用药记录分页；按用药开始日期、药品名称、反应类型（严重程度）筛选；展示档案所有者、用药状态与反应汇总 |
| `/admin/reference` | 基础数据 | 成分与过敏原分页查询、新增与编辑（名称唯一、类型/类别/状态校验） |
| 旧路径 | 重定向 | `/profiles`、`/drugs`、`/screen`、`/screenings/:id`、`/assistant` 均重定向到新路由 |

## E. 当前设计系统摘要（BLISTER v5）

- 方向：骨白纸 `#F2EFE6` + 4px 网点 + 哑光铝箔药板 + 处方红 `#B32E24`；最大圆角 5px，无玻璃、无彩色渐变、无大投影。
- 字体：标题与结论用宋体（Songti SC / STSong / SimSun），正文 PingFang / 微软雅黑，编号与元信息 IBM Plex Mono。
- 结构：区块以 1px / 2px 墨线分隔；结论用斜置双线处方章；表格与台账以横线组织，不用卡片阴影。
- 药板编码：大小=地位（有效 58% / 辅料 42%）；红=命中、琥珀=交叉、银=未命中、灰+45°斜纹=未录入；辅料整组缺失渲染整行 `.gapcell`。
- 文案红线：未命中 ≠ 安全；不可判定 ≠ 通过；低风险 ≠ 可随意服用；交叉反应不代表必然发生。
- 无障碍：保留风险文字/图形/颜色多重编码、可见焦点、移动端触控目标。

## F. 已实现功能与真实边界

已实现（真实接口）：

- 登录 / 注册、JWT 会话、路由守卫。
- 敏感信息单独同意记录。
- 档案列表 / 创建 / 重命名 / 切换；过敏记录增删改、完整度、档案变更记录（由真实过敏记录生成，不伪造版本号）。
- 药品关键词搜索、候选筛选、发起筛查、结果四态（高/中/低/未完成）、药板成分编码、命中依据、交叉链路、来源弹窗。
- 筛查记录分页、近 90 天统计、复诊摘要复制（含过敏史、筛查、用药与反应）、最近查看风险标尺。
- 用药记录：新增 / 编辑 / 删除、剂量频次、起止日期、CURRENT/COMPLETED/STOPPED 状态、分页加载。
- 过敏反应日志：关联用药记录自动带出药名、发生时间、症状描述、严重程度、后续情况、来源、增删改与分页。
- 记录页写操作按档案权限控制：OWNER / EDIT 可写，只读共享档案隐藏操作并提示。
- 家属绑定：档案所有者生成无状态 JWT 邀请码并设置 VIEW/EDIT；家属粘贴邀请码加入；所有者查看成员、切换权限、移除成员；被授权家属可退出共享；成员列表按视角过滤。
- AI 辅助建议：`GET/POST /api/screenings/{id}/advice`；未配置外部模型时由本地规则模板生成「解释 / 替代药物方向 / 就医提醒 / 应急处理」四段内容，配置 `AI_API_KEY` 后调用 OpenAI 兼容接口，超时或失败自动降级；调用记录写入 `ai_advice_record`，仅含药品与规则结果。
- 管理端：`/api/admin/**` 提供用户分页与启停、药品分页/新增/编辑、药品-成分关联、成分与过敏原查询、规则列表/新建/审核、概览统计、跨档案用药记录查询；知识库写操作写入 `knowledge_audit_log`（前后快照 + 操作人 + 原因）；`/admin` 路由由 `meta.requiresAdmin` 与 `roleCode==='ADMIN'` 双重守卫。
- AI 助手：`GET /api/assistant/status`、`POST /api/assistant/chat`；先检索本地药品/过敏原/已审核规则，提供 `profileId` 时复用 `ScreeningService.evaluate` 做只读比对（不落库）；配置 `AI_API_KEY` 时调用 OpenAI 兼容模型改写，未配置或失败自动降级为知识库模板；回答附规则引擎依据与「不构成诊断」声明。
- 混合 RAG：`POST /api/rag/search` 返回 documents/entities/relations/evidence/confidence/insufficientEvidence；BM25（中文二元组 + 实体精确加权）+ 向量余弦 + RRF 融合 + 图谱增强；普通用户仅检索 APPROVED 文档与关系，管理员可 `includeUnreviewed=true` 查看待审核数据；无证据明确返回 `insufficientEvidence=true`。文档管理端点：上传/列表/详情/审核/停用/种子/重建向量（仅 ADMIN）。当前实际 Embedding 为 `local-hash-ngram-v1` 兜底，生产推荐 `BAAI/bge-m3`。
- AI 基础问答：`POST /api/ai/chat`（非流式）与 `POST /api/ai/chat/stream`（SSE：meta→delta*→done/error）；复用 RAG 证据组织上下文，六类场景 Prompt（`prompts.yml`），DeepSeek 调用失败自动降级本地知识模板（`fallback=true`）；返回 answer/citations/relatedDrugs/riskResult/warning/conversationId；`riskResult` 仅在显式传 `profileId`+`drugId` 时由规则引擎只读筛查产生，模型不得自填。会话接口：`/api/ai/conversations` 新建/列表/消息/删除，归属校验越权 404。
- 导航收起/恢复、移动底部标签栏；用户端与管理端顶栏统一 56px、选中墨底 + 字号放大（点击震动 DEC-040 已移除；界面模式默认/完整开关 DEC-050 已移除，比对过程演示保留为唯一界面行为）；移动底部标签栏 5 项（档案/查药/药库/记录/助手），工具入口保留在顶栏。

明确未接入（页面必须如实标注，不得造假）：

- AI 未配置外部模型时，结果页如实标注「本地规则模板（未配置外部模型）」，不冒充模型输出。

本地联调说明：Vite 代理默认指向 8080，可用 `VITE_API_TARGET=http://127.0.0.1:8084 npm run dev` 指向独立后端；后端 CORS 已允许 localhost 任意端口。

## G. 后端接口现状

- `/api/auth/login`、`/api/auth/register`
- `/api/profiles`（列表/创建/更新/删除）、`/api/profiles/{id}/allergies`（增删改查）
- `/api/allergens`（搜索/列表）
- `/api/drugs`（分页搜索、详情、说明书来源）
- `/api/screenings`（发起筛查、分页列表、详情与明细快照）
- `/api/screenings/{id}/advice`（GET 读取最近一次 AI 建议、POST 生成；需档案读权限）
- `/api/assistant/status`（模型配置状态与建议问题）、`/api/assistant/chat`（知识库检索 + 规则只读比对 + 可选模型改写；`profileId` 可选，越权档案返回 403）
- `/api/rag/search`（混合 RAG 检索）、`/api/rag/status`（模型/文档/阈值状态）
- `/api/admin/rag/sources`（可用知识来源）、`/api/admin/rag/documents`（上传/列表）、`/api/admin/rag/documents/{id}`（详情/停用）、`/api/admin/rag/documents/{id}/review`（审核）、`/api/admin/rag/seed`（种子文档）、`/api/admin/rag/reindex`（重建向量）
- `/api/ai/status`（模型配置）、`/api/ai/chat`（非流式问答）、`/api/ai/chat/stream`（SSE 流式）、`/api/ai/conversations`（新建/列表）、`/api/ai/conversations/{id}/messages`（历史）、`DELETE /api/ai/conversations/{id}`（结束）
- `/api/profiles/{profileId}/medications`（用药记录分页、新增、更新、删除）
- `/api/profiles/{profileId}/reactions`（反应日志分页、新增、更新、删除，可按 medicationId 过滤）
- `/api/family/invite`（生成邀请码）、`/api/family/accept`（接受邀请）、`/api/family/members`（成员列表）、`/api/family/members/{accessId}`（撤销/退出）、`/api/family/members/{accessId}/permission`（变更权限）
- `/api/admin/users`（分页）、`/api/admin/users/{id}/status`（启停）
- `/api/admin/drugs`（分页/新增）、`/api/admin/drugs/{id}`（编辑）、`/api/admin/drugs/{id}/ingredients`（查询/关联）、`/api/admin/drugs/{id}/ingredients/{linkId}`（取消关联）
- `/api/admin/ingredients`、`/api/admin/allergens`（基础数据分页）
- `/api/admin/rules`（分页/新建）、`/api/admin/rules/{id}/review`（APPROVED/REJECTED）
- `/api/admin/stats`（概览统计）
- `/api/admin/medications`（跨档案用药记录分页，支持 `fromDate`/`toDate`/`drugName`/`reactionType`）；以上全部要求 `ROLE_ADMIN`，匿名 401、普通用户 403

规则引擎只使用 `APPROVED` 规则，取最高风险合并；数据不足时返回 UNKNOWN / INCOMPLETE，不推测、不降级。前端只呈现，不得在页面侧改写判定。

## H. 已知缺口与下一步

> 阶段残余问题（含"待验证/未开始"项）统一登记在 `docs/project-management/BUG_TRACKER.md`，此处只列推进方向。

1. ~~**阶段 9 系统测试**~~（2026-12-02 已完成：功能 / 异常 / 越权 / 边界回归 53/53、单测 76/76、管理端/家属绑定/AI 建议/记录页浏览器验收通过，见 `docs/testing/TEST_REPORT.md`）。
2. ~~**AI 助手阶段七评测与安全**~~（2026-12-03 验收通过：169/169、P0=0/P1=0，DEC-033）。~~**AI 助手阶段八云服务器部署**~~（2026-12-03 完成并实测验收：16/16 上线检查、备份恢复/回滚演练通过，DEC-034，`docs/deployment/DEPLOYMENT_ACCEPTANCE.md`）。
3. **阶段 10 剩余：文档整理与答辩**（部署部分已完成）：SRS / 架构图 / 课程报告整合 / 答辩 PPT / 演示脚本；另有 BUG-021 测试覆盖缺口、BUG-022 语义 Embedding 与规则库扩充、生产 Key 更换与异地备份等运营改进项。~~Docker Compose、环境变量模板、初始化数据~~（阶段八已交付）。~~界面设计文档~~（2026-12-02 已交付，V1.1 于 2026-12-03 补充 AI 助手页，见 DEC-023/025）。
   - 2026-12-05 DEC-044 已完成规则库/知识库数据扩充的一大部分（成分 +87、关联 +201、APPROVED 规则 78、科普 15 篇、图片 +38）；BUG-022 剩余为语义 Embedding 升级与 10 条 PENDING 规则人工审核。
   - 2026-12-05 DEC-045 再补国内药品数据（博查商品图 +27、CN/US 说明书字段补全、4 篇说明书 RAG 入库，120 文档/1245 分段）；中文药占位图仅剩 10 个（多为厂商错配/演示组合无可靠图，见 DEC-045 已知限制），字段空值仅剩 OTC 标签缺段落的不良反应 31/贮藏 27/规格 18。
4. ~~**管理端**~~（2026-12-01 已完成：`/api/admin/**` + `/admin` 五页面 + 真实接口闭环，页面验收见 BUG-012）。
5. ~~**F08 用药记录 / 反应日志**~~（2026-12-01 已完成）。
6. ~~**P4b 家属档案绑定**~~（2026-12-01 已完成：5 个接口 + 档案页成员管理）。
7. ~~**P5 AI 辅助建议**~~（2026-12-01 已完成：模板降级 + 可选外部模型 + 调用记录 + 结果页四段展示）。
8. ~~**AI 助手通用知识兜底**~~（2026-12-04 **已实现并验证**，DEC-036，0.10.0）：KNOWLEDGE_SEARCH 完全未命中且通过科普门禁时进入 LLM_GENERAL（generalKnowledge 提示词 + 确定性护栏 + answerSource 五态 + V008 加列），药品事实仍证据唯一（M09 拒答实测保持）。设计 `docs/ai-assistant/AI_GENERAL_KNOWLEDGE_DESIGN.md`，回归 `docs/testing/regression-2026-12-04-v0.10.md`。
9. ~~**CRAG 外部增强**~~（2026-12-04 **已实现并验证**，DEC-036，0.10.0）：WEB_SEARCH 工具 = Bing 网页抓取基础源（本机实测成功）→ 博查 API 进阶源（0.10.0 验证时 403 无余额；**0.10.2 回归实测已真实走通**，见 DEC-038）；限额 **50 次/人/日（0.10.1 起，原 10）** + 全局 200 次/日 + 30s 间隔实测生效（DENIED 不计数）；外部证据 EXTERNAL/UNVERIFIED 永不进规则引擎。评审 `docs/ai-assistant/AI_CRAG_FEASIBILITY_REVIEW.md`。遗留：Bing 抓取尽力而为不承诺稳定；间隔时间戳内存态重启清零；博查余额耗尽时自动降级。
10. ~~**输出纪律 + 话题门禁**~~（2026-12-04 晚 **已实现并验证**，DEC-037，**0.10.1**）：提示词四场景输出纪律（精确对题、禁内部机制叙述、统一「未查询到相关信息」）+ 确定性话题门禁（口语化症状问题放行、完全无关问题零工具拒答）+ 限额 50；BUG-030/031 修复。回归 `docs/testing/regression-2026-12-04-v0.10.1.md`。遗留：话题门禁为宽词表启发式，边缘话题交由提示词二次判断；限额 50 未做真实耗尽测试（配置+单测核验）。
11. ~~**外部检索改写与相关性门禁 + 红旗分层**~~（2026-12-04 晚 **已实现并验证**，DEC-038，**0.10.2**）：改写 v2（主体词抽取「西瓜 过敏 症状 原因」）+ 相关性门禁 v2（医学领域词必须，防字典释义/同名品牌污染；全过滤 FAILED 切源）+ generalKnowledge 红旗分层/追问/禁弱化；BUG-032（P1）/033（P2）修复。回归 `docs/testing/regression-2026-12-04-v0.10.2.md`。遗留：词表启发式覆盖有限；门禁为关键词级非语义级，可能误滤摘要不含领域词的相关页（宁降级不放垃圾证据）。
12. ~~**回答话术信任修复 + 工具摘要移除**~~（2026-12-04 晚 **已实现并验证**，DEC-039，**0.10.3**）：后端删来源前缀/规则引擎后缀强制注入（保留绝对安全纠正 + 条件式中性免责）、提示词来源纪律（科普只提机构名/档案可直说/常识不提来源/禁复述历史话术）、前端删工具调用摘要行；SKILL 新增 §1c 技术改进记录强制要求；BUG-040/041（P3）修复。合规声明保留 warning 区与证据徽章。回归 `docs/testing/regression-2026-12-04-v0.10.3.md`。遗留：历史旧回答仍带注入前缀，模型偶发模仿需观察。

13. ~~**RAG 六项优化（DEC-046 构思）**~~（2026-12-06 **DEC-047 实施**，**0.10.5**）：BM25 启动预热（v1 P95 793→286ms）、60 条独立金标 v2（实测 55/60）、冲突提示来源权威分级+日期+版本（仍非裁决）、k6 压测全阈值通过，四项完成并实测；语义 Embedding 一键脚本就绪**待 Key**、OCR 分支就绪**待 Python 3.10–3.12**（默认关闭）。遗留 BUG-045（P2 库外药名误召回）/BUG-046（P3 单字过敏原/口语症状），待语义 Embedding 接入后重测 v2。回归 `docs/testing/regression-2026-12-06-rag-optimization.md`。
14. ~~**芒果问答退化修复（检索超时误报未查询到）**~~（2026-12-07 **DEC-056 实施并部署**，**0.10.6**）：BUG-054（P1）/BUG-055（P3）修复，8s 超时 + KNOWLEDGE_SEARCH 重试 + 失败诚实文案 + ASYNC 放行；mvn 249/249、公网芒果回归全绿。**遗留性能优化项**：VectorRetriever 每查询全量拉取 1245 分段 embedding_json（DB 读取无缓存），建议与语义 Embedding 接入一并重构（向量常驻缓存或独立索引服务），本轮未做。回归 `docs/testing/regression-2026-12-07-mango-tool-timeout.md`。

## I. 本轮验证记录

- 2026-11-29 `npm run build` 通过（1706 个模块；仅有 Vite 大包体积提示，无构建错误）。
- 使用真实 Spring Boot API 与 MySQL 验证：登录 `user/123456`；档案 7 添加测试过敏原后，阿莫西林胶囊筛查返回 MATCHED / HIGH，明细含「阿莫西林 → 青霉素类」，规则依据为直接对应；未命中样本返回 MATCHED / UNKNOWN。
- 用 Edge headless 截图核查登录、查药、结果、档案、记录五页：1440 宽正常；430 宽通过 iframe 实测 `innerWidth = scrollWidth = 430`，无横向溢出；移动端底部标签栏、药板单列、结论印章完整可见。
- 验证过程中生成的截图、seed/diag 临时页已删除，未留在仓库。
- 1024 档本轮未重新截图，因布局为 980px 断点以上的桌面两栏，结论沿用同日桌面核查。
- 2026-11-30 NMPA `datasearch` 页直接请求为 HTTP 412，自动化浏览器为 HTTP 400；仅取得分类文本，未取得药品记录，未绕过安全机制。百度直抓进入验证码页，因此改用搜索接口与可公开读取的监管/厂家说明书。
- 100 种本地药原有英文名/用法用量/适应症覆盖 88/73/73；经两轮逐药补全后为 **99/99/99**，禁忌、不良反应、贮藏分别为 **99/99/99**，共 151 条药品-来源关联。SQL 由 `scripts/supplement_cn_labels.mjs` 生成至 `scripts/_cn_label_supplement.sql`（中文说明书）与 `scripts/enrich_drugs.mjs --safety-only` 生成 `scripts/_enrich_safety.sql`（openFDA），均只填空值，不覆盖既有内容与图片。
- openFDA 安全字段采用严格匹配：通用名必须完全相同，且剂型须与说明书声明的剂型/释放特征一致（缓释、肠溶、分散片单独校验），并排除 “capsule shaped tablets” 这类形似描述；无剂型声明的候选直接排除。最终 34 种药、78 个字段命中，未匹配的改用中文说明书补齐。
- 仍留空且已确认原因的项：胰岛素注射液（“优泌林 300U:3ml”同时对应常规型、NPH 与 70/30 三种制剂，无法唯一确定）用法、适应症、禁忌、不良反应、贮藏全部留空；复方鲜竹沥液未获得可靠英文名。
- `CommonDrugsView.vue` 手动跳页实测：第 6 页首条索引 101；输入 0 显示「请输入 1 至 6 之间的整数页码」且不跳页；再跳第 3 页首条索引 41；控制台无错误。`npm run build` 与后端 `mvn -q -DskipTests package` 均通过。
- 药品详情页「说明书来源」改为按真实发布方逐条列出（最多 5 条），不再只显示 `labelVersion`；来源来自 `drug_source` + `knowledge_source`。前端 `npm run build` 通过。
- 最新后端 Jar 在 8081 复验：阿莫西林胶囊、阿莫西林克拉维酸钾片、双氯芬酸钠缓释片、奥美拉唑镁肠溶片、乳果糖口服溶液、缬沙坦胶囊、琥珀酸美托洛尔缓释片、复方鲜竹沥液均返回禁忌/不良反应/贮藏与来源；胰岛素按预期为空。**当前 IDEA 8080 进程仍为旧 DTO，需在 IDEA 中重启后端才能在页面看到全部字段。**
- 2026-12-01 F08 验证：`mvn -q test` 25/25 通过（新增 8 个用药/反应单测）；以 `spring-boot:run` 在 8082 启动最新代码，真实接口冒烟通过——新增用药记录 → 分页列表 → 新增反应（自动带出药名）→ 更新为 STOPPED → 非法严重程度返回 400 → 访问不存在档案返回 404 → 删除用药记录后反应日志保留且 `medicationId` 置空 → 清理后用药记录为 0。前端 `npm run build` 通过（1712 模块）。记录页浏览器验收尚未执行；IDEA 8080 需重启后才有两组新接口。
- 2026-12-01 P4b 验证：`mvn -q test` 37/37 通过（新增 12 个家属绑定单测）；8083 真实接口冒烟 11 条通过——生成 VIEW 邀请码 → 新账号接受（accessId 落库）→ 所有者看到 OWNER + 成员 → 升级 EDIT → 成员视角只返回自己一条 → 成员自撤销后 `access_status=0` → 无效邀请码 400 → 自邀请 400 → 非所有者改权限 403 → 跨档案撤销被拒；前端 `npm run build` 通过。家属页面浏览器验收尚未执行（见 BUG_TRACKER BUG-001）。
- 2026-12-01 P5 AI 验证：新增 8 个 AI 单测，`mvn -q test` 45/45 通过；8083 真实接口冒烟——`POST /api/screenings/18/advice` 返回 TEMPLATE/SUCCESS，命中样本解释为「阿莫西林与过敏原青霉素类存在直接对应关系；最高风险等级为高风险」，四段内容与免责声明齐全；`GET` 返回同一条记录；`NOT_FOUND` 样本返回「知识库中未找到…」；跨用户调用返回 403；`ai_advice_record` 的 `input_summary` 仅含药品与规则结果，无姓名手机号；前端 `npm run build` 通过。外部模型真实调用与页面浏览器验收未执行（无 API Key），降级逻辑由单测覆盖。
- 2026-12-01 P6 管理端验证：新增 18 条管理端单测（知识库 9、用户 5、统计 1、访问控制 3），`mvn test` **63/63** 通过；`npm run build` 通过（新增 5 个管理页面）。8084 实例真实接口闭环：匿名访问 `/api/admin/users` → 401，普通 USER 访问 `/api/admin/stats` → 403；临时将 `user`(10) 提升为 ADMIN 后：统计 200、新增药品 213、关联成分 2、新建规则 4（PENDING）→ 审核前筛查 MATCHED/UNKNOWN（matched=0）→ 审核通过 → 筛查 MATCHED/HIGH（matched=1）→ 新建规则 5 并驳回为 REJECTED → 禁止停用当前账号返回 400；验证后已将用户 10 恢复 USER，并将药品 213 置 `drug_status=0`、规则 4/5 置 `REJECTED` 以消除副作用。级联删除冒烟残留被安全策略拦截，筛查 19/20 与审计日志 2-7 保留（BUG-014）。管理端页面浏览器验收尚未执行（BUG-012）。
- 2026-12-01 BUG 集中修复验证：`mvn test` **71/71** 通过（新增 JwtAuthFilter 3、筛查无效 drugId 2、成分/过敏原 3）；`npm run build` 通过。5174 浏览器（Vite `VITE_API_TARGET` → 8084）实测：管理员登录后 `/admin/overview` 9 个统计卡片、`/admin/users` 12 条、`/admin/drugs` 124 条、`/admin/rules` 1 条、`/admin/reference` 5 条成分均正常，控制台无错误、无横向溢出；`/records` 实测新增、编辑剂量、删除 SMOKE-MED-01 全链路通过且记录已清理。CORS 预检对 5174 返回 200。用户 10 角色已恢复 USER，8084/5174 进程已停止。
- 2026-12-01 管理员与数据清理：`admin` 密码重置为 `123456`，8080 最新后端实测登录成功；`/api/admin/stats` 直连 8080 与经 5173 代理均返回 200。删除测试账号 11/12、档案 8、授权 2 及 BUG-014 冒烟数据，复核计数均为 0。当前 8080 后端由本轮启动，5173 前端开发服务器保持运行，管理端访问地址 `http://localhost:5173/admin/overview`。
- 2026-12-02 概览饼图：`/api/admin/stats` 新增 `rejectedRuleCount`、`mediumRiskScreeningCount`、`lowRiskScreeningCount`、`unknownRiskScreeningCount`；8084 实测返回 HIGH=10、UNKNOWN=8、MEDIUM/LOW=0，规则 PENDING=1/APPROVED=2/REJECTED=0。`mvn test` 与 `npm run build` 通过；5174 浏览器实测三个饼图均以 canvas 渲染、统计卡片同源、控制台无错误。IDEA 的 8080 进程（10:49 启动）早于本次编译，需重启后前端才能拿到新字段；若 5173 在 echarts 安装前启动，重启 `npm run dev` 即可。
- 2026-12-02 基础数据补充：`scripts/supplement_reference_and_rules.sql` 幂等执行后，`ingredient=203`（ACTIVE 158 / EXCIPIENT 45）、`allergen=122`（FOOD 49 / OTHER 32 / DRUG 41）、`ingredient_allergen=70`（APPROVED 3 / PENDING 67）、`knowledge_source=158`；脚本连续执行两次计数不变。登记 WHO/IUIS Allergen Nomenclature、COMPARE、AllergenOnline v24（2026-01-26）、Allergome、Allergenia 五个来源，过敏原描述含 Ara h 1、Bos d 4、Gal d 1、Der p 1、Bet v 1 等官方命名。重新构建后端后在 8080 真实接口验证：成分 total=203、过敏原 total=122、待审核规则 total=67（第 4 页 7 条），关键词「头孢」13 条、「尘螨」2 条，`/api/admin/stats` 计数一致；验证进程已停止。新增规则全部 PENDING，需在 `/admin/rules` 人工复核，审核前不参与筛查。
- 2026-12-02 阶段九系统测试：`mvn test` **76/76**（新增 `GlobalExceptionHandlerTest`）、`npm run build` 通过；`scripts/verify_system_test.ps1` 真实接口回归 **53/53**（认证、越权、核心链路、用药/反应、家属绑定、AI、管理端、边界）；数据库核查重复名称 0、孤儿规则 0、停用引用 0；浏览器验收结果页 AI 四段建议、记录页、管理端概览 9 卡片 + 3 饼图、管理端用药记录 4 筛选器、家属 VIEW 视角「共享·只读」均通过。修复：非法日期由 500 改为 400；共享档案权限视角与所有者操作误显示；管理端表格 8px 水平溢出。测试临时账号、用药、反应、筛查与 AI 记录已清理，数据库恢复测试前状态（用户 10、筛查 18、AI 记录 3）。
- 2026-12-02 《界面设计文档》交付：`docs/interface-design/药安鉴_界面设计文档.docx`（1.9 MB、33 页、9 章、17 张图）。截图取自已运行的前后端（8080 + 5199），经 Chrome CDP 定视口截取并按区块拆分长页（`user-result-1/2`、`user-records-1/2`）；`sanitize.py` 后处理，Word 导出 PDF 逐页墨量检测无空白页（`near-blank []`）。详见 `DEVELOPMENT_LOG.md` DEC-023。
- 2026-12-02 AI 助手验证：`mvn test` **76/76**（含 `ScreeningService` 9 条，确认 `create` 重构后行为不变）、`npm run build` 通过。真实接口：`GET /api/assistant/status` 返回 `modelConfigured=false` / `TEMPLATE`；`POST /api/assistant/chat` 用「阿莫西林胶囊有哪些成分？」返回单一药品、有效成分阿莫西林、已审核规则「阿莫西林 → 青霉素类（直接对应 · 高风险）」、按档案 7 只读比对 `HIGH/命中 1 条`、3 条依据；「阿莫西林有什么禁忌？」命中同名不同剂型；「青霉素过敏，用药要注意什么？」命中过敏原「青霉素类」并排除「青霉」前缀误匹配；无知识条目问题如实返回通用说明；空 message 返回 400、无效令牌 401。请求前后档案 7 的筛查总数均为 **8**，确认只读比对未落库。浏览器：1440/390 均无横向溢出、控制台无错误，顶部导航出现第 5 项「05 AI 助手」且选中态正确，移动底部标签栏 5 项。外部模型真实调用未执行（本机无 API Key），模型失败降级由代码路径保证、未伪造模型输出。
- 2026-12-03 《界面设计文档》V1.1：补充 3.10 AI 助手（默认状态与回答两张真实截图）、3.11 移动端适配顺延；同步导航 05、移动标签栏「助手」、权限矩阵、F11、路由与接口、截图索引与版本记录。重截 `assistant-empty.png`、`assistant-answer.png` 与更新后的 `mobile-search.png`（5 项标签栏）。`keepNext` 修正「主要功能」与「3.11」孤立标题；Word 导出 PDF 共 **37 页**，逐页墨量检测 `near-blank []`。详见 DEC-025。
- 2026-12-03 AI 助手阶段一设计交付：`docs/ai-assistant/` 下 `AI_ASSISTANT_ARCHITECTURE.md`、`AI_TECH_STACK_EVALUATION.md`、`AI_MODULE_DEPENDENCIES.md`、`AI_DEVELOPMENT_PLAN.md`、`AI_DEPLOYMENT_DESIGN.md` 与 `ai-assistant-architecture.svg`。本阶段只读取代码/文档/数据库并编写设计，未修改业务代码、未建表、未引入依赖、未部署。实际读取：20 表 schema、现有 assistant/AI/screening 代码、路由与接口；2026-12-03 接口实测：10 用户、7 档案、139 药品、203 成分、122 过敏原、70 规则（APPROVED 3 / PENDING 67）、18 筛查，`modelConfigured=false`。发现差异与风险：`PROJECT_OVERVIEW.md` 仍为 2026-11-25 快照、`AI_PROMPT.md` 标注未接模型、无 actuator、`application.yml` 有 JWT 默认值、现有模型调用路径会外发命中过敏原名称。详见 DEC-026。
- 2026-12-03 AI 助手阶段二知识图谱：V002 迁移执行成功，数据库 29 表（20 现有 + 8 新增 + 版本表）；`/api/knowledge/**` 10 个只读接口；CSV/XLSX 导入（GRAPH/INSTRUCTION）、校验、重复识别、错误 CSV、批次统计、单事务；新增 11 个单测，全量 `mvn test` **87/87**；`scripts/verify_knowledge_graph.ps1` 真实接口 **16/16**（药品→成分→过敏原→证据、已审核/未审核、403、成分缺失、无来源拒绝、错误导出、清理）。测试数据 `TEST-KG-*` 已清理；正式数据未被删除。详见 DEC-027。
- 2026-12-03 AI 助手阶段三混合 RAG：V003 迁移执行成功，数据库 **32 表**；`ai_rag_document` / `ai_rag_chunk`，101 篇种子文档、1185 个分段（来源均为已核验药品说明书，非模型生成）。新增 `RagDocumentService`、`RagSeedService`、`Bm25Retriever`、`VectorRetriever`、`RrfFusionService`、`RagGraphEnhancer`、`ConflictDetector` 与 `POST /api/rag/search`、`GET /api/rag/status`、8 个管理端接口。PDFBox 3.0.3 支持 PDF 解析；本地无 Embedding Key，实际使用 `local-hash-ngram-v1` 1.0.0 512 维，明确标注非语义模型。新增 29 个 RAG 单测，全量 `mvn test` **116/116**；`scripts/evaluate_rag.ps1` 20 条测试集 **20/20**，Recall@5=1.0、MRR=1.0、准确率=1.0、平均 97.4ms、P95=128ms；阈值扫描 0.10/0.15 准确率 1.0，0.20 起丢失多药品召回，因此本地默认 0.10、远程建议 0.30。测试文档 `TEST-RAG-*` 已清理并重建索引，正式知识库恢复 101 篇/1185 段。详见 DEC-028。
- 2026-12-03 AI 助手阶段四大模型服务与基础问答：V004 迁移执行成功，数据库 **34 表**（`ai_conversation` / `ai_conversation_message`）；`llm` 包实现 `LlmProvider` 统一接口 + `DeepSeekLlmProvider`（JDK HttpClient，SSE 解析，错误映射）+ `LlmService`（网络/超时/5xx 重试，401 不重试）+ `StreamHandle`（可取消流式）；`PromptRegistry` + `prompts.yml` 独立管理六类场景 Prompt；`conversation` 包会话 CRUD 与归属校验（越权 404）；`chat` 包问答编排（RAG 证据→上下文→模型→引用/相关药品/风险快照/警告）+ SSE 流式（meta→delta*→done/error，`Connection: close` 修复缺失终止分块）。Key 仅经环境变量 `LLM_API_KEY` 注入，本地以用户提供的 DeepSeek Key 实测真实多轮问答成功；无效 Key 实测降级 `fallback=true`。新增 27 个单测，全量 `mvn test` **143/143**；`scripts/verify_ai_chat.ps1` 真实接口 **34/34**（多轮、引用、无证据、紧急、非医疗、注入、400 校验、筛查集成、会话 CRUD、跨用户 404、SSE 完整事件）。测试会话数据已清空（0 行）。详见 DEC-029。
- 2026-12-03 登录「网络异常」修复：阶段四开发期间后端多次重启（打包/换 Key 测试），窗口期内 Vite 代理返回 HTTP 500 空响应，前端 http.js 将所有无 message 的错误一律显示为模糊的「网络异常」。已改为区分超时/后端不可达：后端停止时实测代理返回 500 空体，新提示「服务器响应异常：请确认后端服务已启动（http://127.0.0.1:8080）」会命中该分支。修复后浏览器实测 admin 登录 200 → 跳转管理端；`npm run build` 通过。当前本机存在两个 Vite 实例（5199 文档实例、5174 用户侧实例），两者代理均正常，建议统一使用 5199。
- 2026-12-03 AI 助手阶段五药物过敏 AI Agent：V005 迁移执行成功，数据库 **36 表**（`ai_tool_call_log`、`agent_pending_write`、`ai_conversation_message.tool_calls_json`）；`agent` 包：`AgentTool`/`ToolRequest`/`ToolResult`/`ToolRegistry` 白名单 + 7 个工具（DRUG_LOOKUP/PROFILE_ALLERGY/INGREDIENT_LOOKUP/RISK_SCREENING/KNOWLEDGE_SEARCH/MEDICATION_DRAFT/REACTION_DRAFT）+ `AgentOrchestrator`（确定性路由、紧急短路、注入防护、确认写入、单工具 3s 超时/单请求 ≤5 次、审计）+ `ToolAuditService` + `PendingWriteService`；接口 `POST /api/ai/agent/chat`、`/chat/stream`、`GET /tools`、`GET /audit`、`GET /api/admin/agent/audit`；prompts.yml 新增 agent 模板，`app.agent` 配置，pom 0.6.0。新增 30 个单测（12 类场景），全量 `mvn test` **173/173**；`scripts/verify_agent.ps1` 真实接口 **48/48**（白名单 7 工具、缺药名追问、筛查 MATCHED/HIGH 且声明以规则引擎为准、档案、药品+成分顺序调用、知识检索、用药草稿→未确认拒绝→确认写入+1→清理、反应草稿→确认写入→清理、紧急 120 不调工具、跨用户档案 DENIED 且不泄露、注入标注、会话审计含脱敏参数、管理端审计、SSE done 含 toolCalls）。数据库核查：审计表含 SUCCESS/DENIED 记录，草稿表 PENDING→EXECUTED 流转正确，消息表含 `tool_calls_json` 快照。详见 DEC-030。
- 2026-12-03 AI 助手阶段六前端开发与业务集成：后端 V006 迁移新增 `ai_conversation_message.risk_details_json`/`evidence_json`（版本 **0.7.0**，`mvn test` 173/173）；`AgentReplyView` 增 `riskDetails`（四态/命中成分/过敏原/依据/来源/需核实信息）与 `evidence`（来源/标题/片段/审核状态），工具调用明细含草稿结构化 data，`MessageView` 同步暴露（历史会话可重放风险卡片与证据）。前端：重写 `AssistantView.vue`（首页欢迎语/常见问题/药品查询与风险筛查快捷入口/输入框/历史入口；对话界面流式输出/停止生成/复制/重新生成/错误重试；历史会话抽屉切换与删除）；新增 `components/assistant/RiskResultCard.vue`、`EvidencePanel.vue`、`ConfirmCard.vue`；`api/ai.js`（Agent chat + SSE fetch 流式（AbortController 取消、180s 超时、断线提示重试）+ 会话 CRUD）；`utils/markdown.js`（marked + DOMPurify 消毒）；新增依赖 marked/dompurify，devDeps vitest/@vue/test-utils/jsdom。前端单测 **25/25**（SSE 解析 6、Markdown 消毒 4、风险卡片 5、证据 3、确认卡片 5），`npm run build` 通过。浏览器验收（5199 + 8080）：三组全过——首页六元素、流式回答与「工具调用 · DRUG_LOOKUP 成功 / INGREDIENT_LOOKUP 成功」摘要、风险卡片四要素（药品名/状态徽章/命中成分→过敏原/依据来源/脚注）、证据可展开（来源/标题/片段/APPROVED）、待确认记录卡片→确认写入→「WRITE SUCCESS · 已写入」、历史抽屉列出与切换会话、控制台无红色报错；移动端 390px 断点样式核实（单列入口、msg 100% 宽、抽屉全宽）无横向溢出。期间修复：5199 Vite dev server 因写入窗口缺文件致 import-analysis 失败（页面空白），重启并清 `.vite` 缓存后恢复。测试数据已清理（会话/审计/草稿 0，测试用药记录已删除）。详见 DEC-031。
- 2026-12-03 阶段六代码已提交并推送远程：提交 `64b7489`（26 个文件），`feature/stage-4-frontend` 与 `develop`（快进）均推送 origin 成功；工作区干净。后端 8080 运行 0.7.0、前端 5199 运行最新代码。
- 2026-12-03 AI 助手阶段七全链路测试：8084 运行 0.7.0 基线→0.7.1 修复版，8085 独立实例做故障注入（不可达 LLM 地址/错误 Key/空 Key/不可达 Embedding）。真实结果：`mvn test` **174/174**（新增缺参 400 回归单测）、`verify_agent` **48/48**、`verify_knowledge_graph` 16/16、`verify_ai_chat` 34/34、`evaluate_rag` **20/20**（P95=137ms，阈值 0.20/0.30 均 19/20 漏召回 Q14 多药品，保留默认 0.10）、`verify_stage7` **35/35**、`verify_stage7_exceptions` **16/16**，合计真实接口断言 **169/169**。性能实采：药品查询 P50=38ms/P95=57ms、LLM 问答 P95≈1.7s、Agent P95≈1.5s、SSE 3/3 done、并发 20 错误 0、内存 434→639-674MB、MySQL Threads_connected=21/max 151。修复 BUG-020（`GlobalExceptionHandler.handleMissingParam`→400 VALIDATION，0.7.1）；修正测试脚本问题 8 项（PS 5.1 编码/断言误设/字段名/SSE 事件格式/管道死锁等）。数据清理：TEST-KG 药品 234/235 及关联数据与 1 篇 APPROVED 状态 RAG 文档 API 停用+SQL 物理删除（分段→文档→药品），`TEST-%` 全库归零，清理后 RAG 终测 20/20；236 条测试会话经 API 软删除归零。未覆盖项如实登记（E03 断连/E05 集成超时/Hikari 指标/金标准与对抗集规模/浸泡测试，BUG-021/022）。详见 DEC-033 与 `docs/testing/` 四份交付文档。

- 2026-12-03 AI 助手阶段八云部署验收（全部公网实测，明细 `docs/deployment/stage8_smoke_results.json`）：三容器 healthy（mysql 129.8MiB/512m、backend 293.6MiB/768m、nginx 3.9MiB/64m，宿主可用内存约 1058MB）；上线检查 16/16——前端 200/132ms、demo 与 admin 登录、错误口令 40101、健康 UP/95ms、药品查询 total=4/125ms、DeepSeek provider=DEEPSEEK fallback=False/1454ms、RAG hits=5 evidence=7/258ms、Agent DRUG_LOOKUP+INGREDIENT_LOOKUP 审计 2 条/1403ms、未登录档案 401、跨用户会话 404/40401、跨用户档案 403/40301、阿莫西林 vs 青霉素过敏 MATCHED/HIGH matchedCount=1/151ms、SSE 6492B event:done/2070ms、HTTPS(-k) 200/118ms。数据库 36 表，种子计数与本地一致（139/203/122/70/101/1185）；备份 802556B + cron 30 3 * * *；独立库恢复演练 8 表行数逐一相等后删库；`deploy.sh rollback 0.8.0` 执行成功；backend stdout/文件日志/nginx 日志密钥扫描 0 命中；MiShop 80 / TCM 8080 / TCM 443 回归均 200。修复 BUG-023/024/025（V007 迁移、bash 健康检查、restore.sh 直传参数）。详见 DEC-034 与 `DEPLOYMENT_ACCEPTANCE.md`。
- 2026-12-04 用户实测反馈修复回归（0.8.1，明细 `docs/testing/regression-2026-12-04.md`）：`mvn test` **177/177**（新增 3 个意图路由单测）、vitest **29/29**（新增 4 个 SSE 终态单测）、`npm run build` 通过（含 `/yaoanjian/` 生产参数版 dist）。8085 真实接口：「每次吃芒果都会过敏 这是怎么回事」provider=DEEPSEEK、fallback=false、KNOWLEDGE_SEARCH、如实回答证据不足；「这个药会过敏吗」仍澄清但 warning 为「本次回答由平台确定性规则生成」；「阿莫西林胶囊能用吗」正确进入 RISK_SCREENING；SSE 原始流 meta→delta*→done 完整（200/4004B/2495ms）。测试会话 290-293 已删除（admin 剩余 0），8085 进程已停止。详见 DEC-035。
- 2026-12-04 通用知识兜底 + CRAG 外部增强验证（0.10.0，明细 `docs/testing/regression-2026-12-04-v0.10.md`）：`mvn test` **209/209**（AgentOrchestratorTest +10、websearch 包 4 类 +22）、vitest **32/32**（EvidencePanel +3）、`npm run build` 通过；`scripts/verify_general_knowledge.ps1` 真实接口 **27/27 PASS**（8081，user/profileId=7）：芒果→EXTERNAL_AUGMENTED（BING_HTML SUCCESS 343ms，EXTERNAL/UNVERIFIED 证据 + 带 url 引用）、花生 SSE 30s 内 WEB_SEARCH DENIED 降级 LLM_GENERAL（meta/delta/done + answerSource 完整）、「我的过敏原」→PROFILE_ALLERGY（BUG-029 修复回归）、虚构霉素维持拒答零外部检索、紧急 120 短路零工具、鸡蛋窗口外 SUCCESS（162ms）、历史 answerSource 回读一致、配额 user 3/10 / 全局 3/200（DENIED 不计数）。首轮 5 个 FAIL 经 DB 取证均为脚本缺陷（PS 5.1 中文解码/审计字段名/等待基准），修正后全过。8081 验证进程已停止，8080 IDE 未触碰。详见 DEC-036。
- 2026-12-04 晚 输出纪律 + 话题门禁验证（0.10.1，明细 `docs/testing/regression-2026-12-04-v0.10.1.md`）：`mvn test` **213/213**（+4：科普不劫持档案/口语症状过门禁/无关问题零工具拒答/短追问豁免）；`verify_general_knowledge.ps1` **35/35 PASS**（新增科普路由/无内部叙述/口语症状/无关拒答 8 断言）、`verify_ai_chat.ps1` **34/34 PASS**（首轮 12 FAIL 取证为 PS 5.1 中文请求体/响应编码缺陷，修复脚本后全过，后端无回归）。8081 实测：「常见过敏原有哪些」→LLM_GENERAL 列出吸入/食入/接触/药物类过敏原、零 PROFILE_ALLERGY、无「本次工具」叙述；「今天吃了芒果身体不舒服是为什么」→正常分析并提示就医信号；「帮我写一首关于春天的诗」→RULE_ENGINE 拒答零工具。限额 50 为配置+单测核验，未真实耗尽。前端无改动（32/32 维持）。8081 进程核对命令行后停止，8080 IDE 未触碰。详见 DEC-037。
- 2026-12-04 晚 外部检索改写与相关性门禁验证（0.10.2，明细 `docs/testing/regression-2026-12-04-v0.10.2.md`）：`mvn test` **219/219**（改写 v2 2 例 + 相关性门禁 5 例，替换旧改写用例 1 例）；`verify_general_knowledge.ps1` **40/40 PASS**（35→40：+西瓜口语问题/红旗分层/无弱化/证据领域词/检索词抽取）。8081 实测：「俺刚刚吃了点西瓜 感觉身体不舒服」检索词「西瓜 过敏 症状 原因」（审计 log_id 242），Bing 返回「西瓜视频」品牌页被门禁全部拦截（log_id 241 FAILED 留痕）→ **博查兜底 SUCCESS**，证据 5 条全部为西瓜过敏医学科普页（大众养生网/三知健康/医联媒体/小荷健康等），回答含红旗分层（→立即 120 或急诊）+ 追问 + 无弱化表述。中间轮次 2 次 FAIL 均取证为脚本缺陷（PS 5.1 审计 Latin-1 解码、warning 断言词表缺「过于频繁」/误用 .error 字段），后端无回归。前端无改动（32/32 维持）。8081 进程核对命令行后停止，8080 IDE 未触碰。详见 DEC-038。
- 2026-12-04 晚 回答话术信任修复验证（0.10.3，明细 `docs/testing/regression-2026-12-04-v0.10.3.md`）：`mvn test` **220/220**（+1：模型自带免责不重复追加；2 例断言改「无内部话术+中性免责」）；vitest **32/32**、`npm run build` 通过；`verify_general_knowledge.ps1` **41/41 PASS**（40→41：西瓜段+正文无内部话术负向断言，芒果/SSE 断言改中性免责+负向）。8081 实测（DB 消息 770-788）：芒果→EXTERNAL_AUGMENTED（BOCHA SUCCESS）、常见过敏原→LLM_GENERAL 精确科普零档案工具、鸡蛋窗口外 SUCCESS、西瓜检索词「西瓜 过敏 症状 原因」+证据全相关+红旗分层+追问；虚构霉素拒答/急症 120 短路/话题门禁维持。SQL 扫描 message_id>=770 ASSISTANT 正文「外部网页检索/未经平台/本回答不包含正式风险等级/工具调用」命中 **0 条**，warning 列合规声明完整。8081 进程核对命令行（0.10.3 jar）后停止，8080 IDE 未触碰。详见 DEC-039。

- 2026-12-05 服务器错误排查 + 导航震动移除（DEC-040，明细 `docs/testing/regression-2026-12-05-nav-tap.md`）：当前 IDE 后端（PID 1708，13:31 启动，0.10.3）全量约 28 项真实接口实测全部通过——双账号登录、users/me、profiles/7 及 allergies/medications/reactions、drugs 搜索/registry/详情、allergens、screenings 列表+新建（screeningId=24 MATCHED/HIGH）、advice（adviceId=7 SUCCESS）、family、assistant/status、ai/status、conversations（total=91）与 375/378/384/385 消息回读、agent/tools/audit、agent/chat 三例（成分→KNOWLEDGE_BASE、常见过敏原→LLM_GENERAL 无内部前缀、阿莫西林+profileId7→HIGH）、SSE stream（meta/delta/done）、rag/status、knowledge/drugs、admin 四接口；DB 当日仅本轮测试记录且全 SUCCESS。服务器错误根因为重启前旧 IDE 进程类过期/混载，无需代码修复；正确地址 `http://localhost:5173`。BUG-042 修复：`ledger.css` 删 nav-tap keyframes、`:active` 改 opacity 0.72；vitest **32/32**、`npm run build` 通过（2323 modules）。后端未改动，版本保持 0.10.3。

- 2026-12-05 前端丰富方案 1/3/4/6（DEC-041，明细 `docs/testing/regression-2026-12-05-frontend-enhancements.md`）：vitest **43/43**（基线 32 + conversationExport 4 + ingredientGraph 4 + ReactionTimeline 3）；`npm run build` 通过（2331 modules，27.32s，仅既有大包提示）；5173 dev server HMR 生效。新增 utils/conversationExport.js、utils/ingredientGraph.js、components/ReactionTimeline.vue、components/IngredientGraph.vue、components/SkeletonBlock.vue；修改 api/index.js、AssistantView/RecordsView/DrugDetailView/CommonDrugsView。后端未改动，版本保持 0.10.3。**已知限制：未做浏览器人工实测（单测+构建验证），关系图/导出下载/时间线切换的页面表现待用户浏览器确认**。

- 2026-12-05 全站标题小字移除（DEC-042，明细 `docs/testing/regression-2026-12-05-copy-cleanup.md`）：rg 全仓复核 lede-sub/rec-sub/admin-sub/login-sub/home__desc/side-body 残留 **0 处**；vitest **43/43**；`npm run build` 通过（2331 modules，30.75s，LoginView/SearchView/RecordsView/AssistantView CSS 体积下降）；5173 HMR 生效。修改 12 个视图 + admin.css，后端未改动保持 0.10.3。**已知限制：未做浏览器人工实测，删除后的页面留白观感待用户确认**。

- 2026-12-05 晚 身份净化 + 管理端对话审计验证（0.10.4，DEC-043，明细 `docs/testing/regression-2026-12-05-admin-ai-audit.md`）：`mvn test` **233/233**（基线 220 + AiAuditCleanupServiceTest 5 + AdminConversationServiceTest 5 + AdminConversationAccessControlTest 3；AgentOrchestratorTest 4 处 warning 断言改 doesNotContain）；vitest **48/48**（基线 43 + warningText 5，EvidencePanel 用例改断言不渲染）；`npm run build` 通过；`scripts/verify_admin_ai_audit.ps1` 8081 真实接口 **33/33 PASS**——audit-policy 90 天/开启、未登录 401、普通用户访问审计与清理 403、芒果科普（EXTERNAL_AUGMENTED）warning 无「未经平台知识库审核/外部网页检索/额度/外部检索暂不可用/过于频繁」且保留免责与「未命中不等于安全」、审计列表 username 过滤与 join、消息回读 answerSource/warning/证据条数/工具摘要与实时回答逐项一致、KNOWLEDGE_SEARCH 检索词「芒果有哪些过敏原」留痕（WEB_SEARCH 博查 SUCCESS）、手动清理 cutoff=2026-09-06 三表删 0 条且近期数据完好。首轮 32/33 的 1 FAIL 取证为脚本与前端解析取错字段（KNOWLEDGE_SEARCH 参数是 question 非 query），修正后全过。测试会话 391/392 软删除，8081 进程核对命令行（0.10.4 jar）后停止；验证时 8080/5173 均未运行，IDE 未触碰。


- 2026-12-05 深夜 知识库数据丰富验证（DEC-044，纯数据，明细 `docs/testing/regression-2026-12-05-knowledge-enrichment.md`）：8080 IDE 后端（0.10.4）真实执行——`evaluate_rag.ps1` **20/20**（Recall@5=1.0、MRR=1.0、P95=744ms，无回归）；`verify_dec044_search.mjs` **5/5**（常见过敏原/芒果/牛奶vs乳糖/急救/口腔过敏综合征 top 命中新科普）；`verify_dec044_agent.mjs` **9/9**（常见过敏原与芒果 → KNOWLEDGE_BASE 含具体内容零档案劫持、阿莫西林筛查 MATCHED/HIGH screeningId=25、青霉素V钾片新批准规则 MATCHED/HIGH screeningId=26）；DB 计数核对 ingredient 290/drug_ingredient 220/规则 APPROVED 78/PENDING 10/RAG 116/chunks 1230/sources 160；图片写库后 jpg 101/svg 37/无图 1，5173 访问 3/9/226.jpg 均 200，drug 3/9 人工看图核实。测试会话 394/395 删除。业务代码零改动，`mvn test`/vitest 未重跑（无代码变更，沿用 DEC-043 基线 233/233、48/48）。

- 2026-12-05 深夜 国内药品补全验证（DEC-045，明细 `docs/testing/regression-2026-12-05-cn-drug-enrichment.md`）：8080 IDE 后端（0.10.4）真实执行——`evaluate_rag.ps1` **20/20**（Recall@5=1.0、MRR=1.0、准确率=1.0、P95=793ms、Max=799ms，LOCAL_HASH，报告 `docs/ai-assistant/test-data/rag_eval_results.json`）；前端 vitest **48/48**（9 文件）、`npm run build` 通过（33.8s）；DB 计数核对 cn 图 **27** 与 `frontend/public/img/drugs/cn-*.jpg` 27 文件一一对应、jpg 128/svg 10/无图 1、英文名/用法/适应症/禁忌空 0、不良反应空 31/贮藏空 27/规格空 18、RAG 120/chunks 1245/sources 160；5173 访问 cn-101.jpg/cn-151.jpg 均 HTTP 200；27 张图全部人工看图复核。后端零代码改动，`mvn test` 未重跑（沿用 233/233 基线）。
- 2026-12-06 RAG 优化构思 + ER 图交付（DEC-046，纯文档/设计）：`information_schema` 核实业务表 **37 张**并逐表核对外键用于绘图；`ER_DIAGRAM.drawio` 三页经 `D:\draw` draw.io CLI（`-x -f png -s 2 -p 1/2/3`）导出 PNG，逐张目检通过（无穿框/无交叉线/1-N 标签齐全，第三页收紧布局后重导复检）。**零业务代码改动，无新 BUG 编号，不需回归测试**（沿用 mvn 233/233、vitest 48/48 基线）；优化方案均未实施。

- 2026-12-06 RAG 六项优化验证（0.10.5，DEC-047，明细 `docs/testing/regression-2026-12-06-rag-optimization.md`）：`mvn test` **247/247**（43 类，surefire failures=0 errors=0 skipped=0；基线 233 + Bm25RetrieverWarmupTest 3 + RagIndexWarmupListenerTest 3 + PdfDocumentParserTest 5 + ConflictDetectorTest +3，日志 `backend/.run/dec047-mvn-test.log`）；v1 `evaluate_rag.ps1` **20/20**（Recall@5=1.0、MRR=1.0、P95=**286ms**、Max=327ms、Avg=189.8ms，预热生效 793→286）；v2 60 条 **55/60**（Recall@5=0.96、MRR=0.8807、P95=156ms、Max=225ms、Avg=121.3ms；V2-21/23/51/53/54 失败经 DB 取证登记 BUG-045/046，金标冻结不改）；冲突 v2 用例 V2-59/60 **2/2**。k6 压测（2026-12-06 00:48–00:51，8081 跑 0.10.5 jar，3m20.7s，1939 迭代 0 中断）**exit=0 全阈值通过**：checks **3826/3826**、http_req_failed **0/1940**、drug avg=12.42ms/p95=16.06ms/max=211.36ms、rag avg=95.07ms/p95=118.67ms/max=136.54ms、SSE avg=2.25s/p95=3.37s/max=4.40s、sse_errors=0（7108 事件）、RSS 716.5–**913.3MB**（38 采样点）、MySQL Threads_connected 全程 **11**；原始数据 `docs/ai-assistant/test-data/loadtest/k6-summary-20261206-004800.json` + 同名 resource CSV，日志 `backend/.run/dec047-loadtest.log`。压测 SSE 产生的 **52 轮测试会话（396–447，user 账号）已按 ID 区间+时间窗软删除**（record_status=0，窗口内活跃残留 0）；8081 进程 PID 10004 核对命令行（0.10.5 jar）后停止，8080 IDE 未触碰。语义 Embedding 与真实 OCR 引擎未启用（待 Key/待 Python 环境），未虚构任何数据。

- 2026-12-06 后端启动时序竞态修复验证（DEC-048，纯前端+脚本，明细 `docs/testing/regression-2026-12-06-backend-startup-race.md`）：vitest **53/53**（10 文件，基线 48 + http.test.js 新增 5）；`npm run build` 通过（32.11s）；真实链路直连 `/actuator/health` **200 UP**、经 5173 代理登录 user/123456 **200 返回 token**（127.0.0.1 与 localhost 双通）；探测端点 GET /api/auth/login 实测返回后端 JSON `{"code":50001,...}`（全局异常处理器包装 405），判就绪逻辑正确；`check_dev_ready.ps1` PS 5.1 实跑输出「前后端均就绪」。踩坑修复：脚本 UTF-8 必须带 BOM（PS 5.1 否则 GBK 乱码）、Test-Port 内改 Write-Host 防返回值管道吞输出。已知限制：真实后端停机窗口未复现（不能停用户 IDE 8080 进程），等待-重试路径由单测覆盖；SSE ai.js 未改动。后端零改动保持 0.10.5，`mvn test` 未重跑（沿用 247/247 基线）。
- 2026-12-06 DEC-048 第二轮复发排查（01:12–01:17，明细回归记录 §6）：用户再报无法登录；取证后端新进程 PID 3844（01:08 启动）/vite PID 41344（01:12 启动），health 200 UP，DB 正常（user 行有效、last_login_at=01:07:04、MySQL Uptime 91603s 未重启）。PS curl 内联 JSON 转义损坏请求体产生假 50001，改 `--data @file` 后直连 8080 与 5173 代理（127.0.0.1/localhost）登录均 **200 返回 token**——后端无回归，用户点击落冷启动窗口。`backendWait.attempts` 8→**20**（≈30s），Vite HMR 确认供给新参数；vitest **53/53**、build 通过（24.30s）。
- 2026-12-07 界面模式开关移除验证（DEC-050，纯前端，明细 `docs/testing/regression-2026-12-07-uimode-removal.md`）：vitest **53/53**（10 文件，12:30 全删版 / 12:32 最终版两轮均过）；`npm run build` 最终版通过（**33.37s**，仅既有大包警告）；`rg "uiMode|seg-pill|isFull" frontend/src` 残留 **0**；ScanRitual.vue 经 `git restore --source=HEAD` 恢复且 git status 干净。已知限制：旧 localStorage `allergy.uiMode` 残留键无代码读取无副作用未清理；未做浏览器人工实测。后端零改动保持 0.10.5，`mvn test` 未重跑（沿用 247/247 基线）。

- 2026-12-07 全库 ER 图重绘验证（DEC-051，纯设计交付，明细 DEVELOPMENT_LOG DEC-051）：脚本输出 **7 页 / 实体 37 / 属性 381 / 总览节点 227**，避障路由 8 条无「仍穿框」警告；7 张 PNG draw.io CLI 真实导出并逐张目检（风格同参考手绘图、无多余文字、椭圆无重叠、主键下划线、总览折线不穿框）。零代码改动不需回归（沿用 mvn 247/247、vitest 53/53 基线）。已知限制：属性短名为注释简化非列名原文。

## J. 约束与禁区

- 不改后端判定逻辑、数据库结构与 OpenAPI 契约；前端不得伪造风险结论或 AI 输出。
- 不删除必要信息与操作；不以视觉改造为由削弱无障碍。
- 敏感信息（过敏史）不得发送到第三方，除非 P5 明确合规方案并获得用户同意。
- 数据库密码、JWT 密钥只通过本地环境变量注入，不写入仓库与文档。
- 未通过验收的阶段不得进入下一阶段。
- **AI 助手阶段四/五未经人工审核/验收前，不得进入下一阶段**：阶段六前端助手体验（SSE 消费/引用/会话）待阶段五验收通过后启动；Agent 侧不得新增工具注册表外能力、不改 `/api/ai/**` 既有返回契约、不部署。
- 混合 RAG 只使用已审核文档与已审核关系；`insufficientEvidence=true` 不得被调用方解释为“安全”；`PENDING/REJECTED` 与 `formal=false` 不得作为正式医学结论。
- 不因语义相似度高而忽略药品名/成分名精确匹配；向量阈值不得硬编码 0.5，调整后必须重跑测试集。
- 基础问答：模型不得编造证据外的成分/禁忌/过敏关系；`riskResult` 只能由规则引擎产生；LLM API Key 只经环境变量注入，不写入仓库与文档。
- 敏感信息外发：AI 助手若接入外部模型，默认只发送问题、药品知识与去标识化规则结论；不得发送姓名、手机号、档案备注或完整过敏史，具体策略待阶段一评审确认。
- BLISTER 编码规则（药片大小=地位、颜色/斜纹=状态、缺组不造假）不得为视觉效果更改。

## K. 文档索引

- 项目管理：`docs/project-management/PROJECT_OVERVIEW.md`、`PROJECT_PROGRESS.md`、`DEVELOPMENT_LOG.md`、`CURRENT_CONTEXT.md`、`DEVELOPMENT_PLAN.md`（第 7 节为名称与前端设计基线）。
- AI 助手设计（阶段一，待审核）：`docs/ai-assistant/AI_ASSISTANT_ARCHITECTURE.md`、`AI_TECH_STACK_EVALUATION.md`、`AI_MODULE_DEPENDENCIES.md`、`AI_DEVELOPMENT_PLAN.md`、`AI_DEPLOYMENT_DESIGN.md`、`ai-assistant-architecture.svg`。
- AI 知识图谱（阶段二，待验收）：`docs/ai-assistant/AI_KNOWLEDGE_GRAPH_DESIGN.md`、`AI_KNOWLEDGE_IMPORT_GUIDE.md`、`AI_KNOWLEDGE_DATA_DICTIONARY.md`、`deploy/migrations/V002__knowledge_graph.sql`、`scripts/verify_knowledge_graph.ps1`。
- AI 混合 RAG（阶段三，待审核）：`docs/ai-assistant/AI_RAG_DESIGN.md`、`AI_RAG_API.md`、`AI_RAG_EVALUATION.md`、`deploy/migrations/V003__rag_documents.sql`、`scripts/evaluate_rag.ps1`、`docs/ai-assistant/test-data/rag_testset.json`、`rag_eval_results.json`。代码位于 `backend/src/main/java/com/hnucm/allergy/rag/`，单测位于 `backend/src/test/java/com/hnucm/allergy/rag/`。
- AI 基础问答（阶段四，待审核）：`docs/ai-assistant/AI_LLM_SERVICE.md`、`AI_PROMPT_DESIGN.md`、`AI_CONVERSATION_DESIGN.md`、`deploy/migrations/V004__ai_conversation.sql`、`scripts/verify_ai_chat.ps1`、`backend/src/main/resources/prompts.yml`。代码位于 `backend/src/main/java/com/hnucm/allergy/llm|conversation|chat/`，单测位于 `backend/src/test/java/com/hnucm/allergy/llm|conversation|chat/`。
- AI 助手接力交接（阶段五入口）：`docs/ai-assistant/AI_ASSISTANT_HANDOVER.md`（项目现状 + AI 子项目进度/代码结构/接口/数据库/红线/可复用服务映射/阶段五实施要点/运行与测试基线，供接手 Agent 快速接力）。
- AI Agent（阶段五，待验收）：`docs/ai-assistant/AI_AGENT_ARCHITECTURE.md`、`AI_AGENT_TOOLS.md`、`AI_AGENT_SECURITY.md`、`deploy/migrations/V005__agent_tool_audit.sql`、`scripts/verify_agent.ps1`。代码位于 `backend/src/main/java/com/hnucm/allergy/agent/`，单测位于 `backend/src/test/java/com/hnucm/allergy/agent/`。
- 界面设计交付：`docs/interface-design/药安鉴_界面设计文档.docx`（V1.1：37 页、9 章，含 AI 助手）；截图原图 `docs/interface-design/screenshots/v3/`（19 张，1440 / 390 视口）。
- 当前视觉实现依据：`frontend/src/styles/tokens.css`、`frontend/src/styles/ledger.css`、`frontend/src/components/BlisterBoard.vue`。
- 当前设计系统：`docs/design/design-system.md`（BLISTER v5）。
- 历史设计资料（仅追溯）：`docs/design/design-direction.md`、`page-design-spec.md`、`ui-audit-report.md`、`moodboard.html`、`.trae/documents/前端按原型v1.2重建计划.md`。
- 契约与数据：`docs/design/OPENAPI.yaml`、`schema.sql`、`sample_data.sql`
- 测试报告与回归脚本：`docs/testing/TEST_REPORT.md`、`scripts/verify_system_test.ps1`
- 部署与运维（阶段八）：`docs/deployment/DEPLOYMENT_GUIDE.md`、`SERVER_OPERATIONS.md`、`DEPLOYMENT_CHECKLIST.md`、`DEPLOYMENT_ACCEPTANCE.md`、`stage8_smoke_results.json`；`deploy/`（Dockerfile、compose、迁移、种子、脚本）；公网上线冒烟 `deploy/local/smoke-test.ps1`。
- 历史归档：`docs/design/archive/`（旧 Clinical Editorial、v1.2 落地说明、旧 UI 审计与设计系统）

## L. 文档与代码差异（2026-12-03）

| 编号 | 文档表述 | 代码/实际 | 处理 |
| --- | --- | --- | --- |
| D-01 | `PROJECT_OVERVIEW.md` 主体仍为 2026-11-25 设计快照，称管理端/家属/用药/AI 未开始 | 均已实现并通过测试 | 已在概览顶部与“当前代码状态”追加现状修订；历史内容保留 |
| D-02 | `docs/design/AI_PROMPT.md` 标注“未接入真实模型” | 已有 `AssistantLlmClient` / `OpenAiCompatibleProvider`；未配置 Key，真实调用未验证 | 作为历史提示词基线；阶段四重新设计 |
| D-03 | `PROJECT_OVERVIEW.md` 称无多轮会话表 | 实际也没有；当前历史在浏览器 sessionStorage | 阶段五新增 `ai_chat_session` / `ai_chat_message` |
| D-04 | `SecurityConfig` 放行 `/actuator/health` | `pom.xml` 未引入 actuator，端点不可用 | **已解决（0.8.0）**：引入 actuator 仅暴露 health，生产探活实测 UP |
| D-05 | `application.yml` 提供 JWT 默认密钥 | 生产若漏注入会使用默认值 | **已解决（0.8.0）**：默认值已删除，密钥缺失/过短启动即失败 |
| D-06 | 约束称过敏史不得发送第三方 | 现有 AI 建议/助手在配置模型后会发送命中过敏原名称 | 阶段一已列为高优先级风险；上线前整改或单独同意 |
| D-07 | 界面设计 README 指向旧 PDF/原型 | 当前交付为 `药安鉴_界面设计文档.docx` V1.1 | 以新版 DOCX 为准，旧文件仅追溯 |
| D-08 | 历史文档多处写数据库 **36 表**（2026-12-03 阶段五口径） | V008（DEC-036）新增 `ai_web_search_usage` 后实际 **37 表**（2026-12-06 DEC-046 按 information_schema 核实） | §B 已更正为 37；历史条目保留原文不改写；ER 图按 37 表真实外键绘制 |
