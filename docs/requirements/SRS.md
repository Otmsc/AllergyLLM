# 药安鉴 · 软件需求规格说明（SRS）

> 文档编号：SRS-2026-001。日期：2026-12-08（DEC-067 T6 交付）。
> 模板：ISO/IEC/IEEE 29148 简化中文模板。状态：**与代码基线 0.10.11 对齐，只写已实现且可验证的需求**。
> **2026-12-18 DEC-076 同步**：外部评审 P0/P1 整改后更新——发起筛查要求 EDIT、服务端同意/撤回/注销/导出 FR（40302）、限流与登录锁定（42901）、备份加密 NFR、40 表（V011）、家属邀请改不透明一次性 token、确认写入语义加固、旧 /api/assistant 栈下线；本地已验证（vitest 98/98，后端单测全量通过见回归报告），未部署。
> 权威依据：实际代码（27 Controller / 20 包）、`docs/testing/` 真实测试证据、四份项目管理文档。
> 配套文档：`docs/requirements/USE_CASES.md`（文字用例）、`docs/design/ER_DIAGRAM.drawio`（9 物理页 ER）、`docs/design/ARCHITECTURE.drawio`（系统架构）。

## 1. 引言

### 1.1 目的

本文档定义「药安鉴——药物过敏风险智能筛查平台」的功能需求（FR）、非功能需求（NFR）、外部接口与数据需求，作为验收、回归测试与项目技术讲解的需求基线。每条需求给出来源与可验证的验收标准；需求追踪矩阵（§7）把 FR、用例（UC）与测试证据钉成证据链。

### 1.2 范围

本项目为个人独立开发的全栈 + AI 应用项目（Vue 3 + Spring Boot 3 + MySQL + 混合 RAG/Agent），已云服务器部署；运行形态为演示环境、仅测试数据（DEC-077）。

平台面向普通用户、家属成员与管理员，提供：药品与过敏原知识查询、基于规则引擎的用药过敏风险筛查、过敏档案与家属共享管理、用药与反应记录、RAG + Agent + CRAG 的 AI 用药助手（仅辅助解释，不参与风险判定）、管理端知识治理与对话审计；DEC-076 起增加服务端敏感信息同意（可撤回）、本人数据导出、账号注销与法务正文页（/legal/*）。

明确范围外（规划项，不在本基线内）：金标测试集 v3 扩充、E05 工具超时稳定构造、说明书拍照 OCR、语音输入、长辈模式、NMPA 权威数据源对接（见 `docs/ai-assistant/AI_CAPABILITY_ROADMAP.md`）。

### 1.3 术语与缩略语

| 术语 | 含义 |
| --- | --- |
| 规则引擎 | 基于「药品成分 → 成分-过敏原关联（APPROVED）」的确定性风险判定组件，风险结果唯一权威 |
| RAG | 检索增强生成；本项目为 BM25 + bge-m3 语义向量混合检索，仅 APPROVED 文档进正式证据 |
| Agent | 单 Agent 工具编排器（白名单工具、最多 5 次调用、单工具 8s 超时 + 一次重试） |
| CRAG | Corrective RAG；知识库证据不足时改写查询并外部检索（Bing 网页 → 博查 API 降级），外部证据永远 EXTERNAL/UNVERIFIED |
| 两段式确认 | 用户数据写入必须「草稿 → 用户确认 → 真实写入（EXECUTED）」 |
| VIEW / EDIT | 家属共享权限码：只读 / 可编辑（profile_access.permission_code，默认 VIEW） |
| SSE | Server-Sent Events，AI 流式回答传输方式 |
| 隔离测试栈 | MySQL 3307 + 后端 8082 + vite 5174 的第二实例环境（scripts/teststack/teststack.ps1），与共享库 3306 / IDE 8080 隔离 |

### 1.4 参考资料

- 根目录《可行性分析报告.pdf》《个人竞品分析与功能需求报告.pdf》《数据库设计说明书.pdf》
- `docs/interface-design/界面设计与功能说明书.pdf`、`docs/design/page-design-spec.md`
- `docs/design/OPENAPI.yaml`（初版 20 路径基线，**已过时**，运行时 Swagger 为准）
- `docs/testing/AI_TEST_REPORT.md`、`AI_SECURITY_REVIEW.md`、`AI_MEDICAL_SAFETY_REVIEW.md`
- `docs/project-management/BUG005_BUG021_FIX_PLAN.md`（DEC-066，本文档的任务来源）

## 2. 总体描述

### 2.1 用户角色

| 角色 | 说明 | 关键权限 |
| --- | --- | --- |
| 普通用户（USER） | 注册登录后的本人 | 本人档案/过敏史/记录全权限；发起筛查；AI 助手；生成家属邀请 |
| 家属成员（VIEW） | 凭邀请码绑定他人档案，默认只读 | 读被授权档案与筛查记录；不可写 |
| 家属成员（EDIT） | 档案所有者升级授权 | 读 + 编辑被授权档案的过敏史/记录 |
| 管理员（ADMIN） | 管理端角色 | `/api/admin/**` 全部；对话审计；知识治理；用户启停 |

角色判定依据：`SecurityConfig`（`/api/admin/**` hasRole ADMIN，其余 authenticated）+ 服务层归属/授权校验（DEC-057 权限审计 78/78 通过）。

### 2.2 产品视角

前后端分离单页应用：Vue 3.5 + Vite 5.4 + Element Plus 2.8 + ECharts 6 前端（10 用户业务视图 + 法务页 /legal/* + 7 管理页面）；Spring Boot 3.2.5 / Java 17 / MyBatis-Plus 3.5.7 后端（27 Controller / 20 包）；MySQL 8.0（40 表，V011 后）；外部依赖 DeepSeek（deepseek-chat）、SiliconFlow（BAAI/bge-m3，1024 维）、Bing 网页抓取、博查搜索 API。系统级架构见 `docs/design/ARCHITECTURE.drawio`。

### 2.3 运行环境

- 开发：Windows 开发机，IDE 后端 8080 + vite 5173；隔离测试栈 3307/8082/5174。
- 生产：Linux 云服务器 Docker Compose 三容器（frontend/nginx + backend + mysql），自签名 IP 证书 HTTPS（无域名，非可信 CA，BUG-026 登记在案）；DEC-076 起 HTTP 入口对 /yaoanjian/ 301 强跳 HTTPS（不做 HSTS，待域名+可信 CA）。
- 本文档全部性能数字为**开发机口径**（隔离栈实测），不代表生产容量。

### 2.4 设计约束（五条铁律）

1. 规则引擎输出是风险结果的唯一权威，AI 文本必须与之一致。
2. 只有 APPROVED 知识能进正式证据；外部网页证据永远标 EXTERNAL/UNVERIFIED，不进规则引擎。
3. 未命中 ≠ 安全：查不到就说查不到，绝不输出「绝对安全」。
4. 用户数据写入必须两段式确认（草稿 → 用户确认 → 真实写入）。
5. Key 只进环境变量/服务器 `.env`(600)，永不入 Git。

### 2.5 假设与依赖

DeepSeek / SiliconFlow / Bing / 博查为外部服务，可用性不受本系统控制；系统必须在其失效时走受控降级（§4 NFR-REL-02），不得伪造结果。MySQL 为唯一持久化存储；BM25 索引为进程内缓存（启动预热）。

## 3. 功能需求（FR）

优先级：M=必须（已实现基线）；S=应当。来源缩写：可行性=可行性分析报告.pdf；竞品=个人竞品分析与功能需求报告.pdf；界面=界面设计与功能说明书.pdf；安全=AI_SECURITY_REVIEW；医安=AI_MEDICAL_SAFETY_REVIEW。

### 3.1 认证与同意（FR-AUTH）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-AUTH-01 | 用户名/密码注册，密码 BCrypt 存储，默认角色 USER | M | 可行性 | 注册后可登录；库内无明文密码。mvn 认证单测 + E2E auth.spec |
| FR-AUTH-02 | 登录签发 JWT（JJWT 0.11.5，**带 typ=access，JwtUtil.parse 拒绝其他 typ**，DEC-076），错误凭据返回统一错误不泄露细节；admin 跳转 /admin/overview，user 跳转 /profile（未同意则 /consent） | M | 可行性 / DEC-076 | 错密码停留登录页并提示；角色分流正确；非 access typ 令牌被拒。E2E auth.spec（DEC-055 回归）+ regression-2026-12-07-login-401-fix + DEC-076 回归报告 |
| FR-AUTH-03 | 无状态会话与路由守卫：未登录访问受保护页重定向 /login；非 ADMIN 访问 /admin 重定向 /profile；失效 token 清态跳转；健康页同意守卫（DEC-076） | M | 安全 S01 | E2E auth.spec / admin-guard.spec；S01 通过 |
| FR-AUTH-04 | 采集过敏史前单独同意：勾选《敏感个人信息处理规则》才能建档；**同意服务端落库 `user_consent`（版本 v2.0、purpose SENSITIVE_HEALTH），前端先 POST 再镜像 localStorage**（DEC-076，V011）；健康写操作（建档/过敏增改/用药与反应增改）强校验**数据主体（档案所有者）**有效同意，无有效同意返回 **40302**；删除操作不受同意限制 | M | 个人信息保护法要求 / 界面 / DEC-076 | E2E consent.spec（含同意断言，本轮未本地复跑见 CI/回归报告）；~~已知限制：同意记录无服务端持久化~~（**DEC-076 已解决**，见 §9） |
| FR-AUTH-05 | 查询当前用户信息 GET /api/users/me | M | 可行性 | 返回本人 userId/roleCode，不含密码。mvn + E2E |
| FR-AUTH-06 | 同意查询与撤回：GET/POST /api/users/me/consent、POST /api/users/me/consent/withdraw（撤回留痕，撤回后健康写操作 40302） | M | DEC-076 / 个保法撤回权 | mvn consent 单测 + vitest stores/consent；DEC-076 回归报告 |
| FR-AUTH-07 | 本人数据导出 GET /api/users/me/export（档案/过敏/用药/反应等本人数据） | M | DEC-076 / 个保法可携带权 | mvn + DEC-076 回归报告 |
| FR-AUTH-08 | 账号注销 DELETE /api/users/me：立即删除健康数据 + AI 会话/审计/用量/草稿/邀请/授权/同意，账号匿名化 deleted_<id> 并停用 | M | DEC-076 / 个保法删除权 | mvn + DEC-076 回归报告；前端 ToolDrawer 注销入口二次确认 |
| FR-AUTH-09 | 法务正文免登录可读：/legal/terms、/legal/privacy、/legal/sensitive（LegalView 渲染 frontend/src/legal/*.md）；LoginView 协议为 router-link | M | DEC-076 / 界面 | 未登录可访问；vitest + E2E（见 CI/回归报告） |

### 3.2 药品与过敏原查询（FR-DRUG）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-DRUG-01 | 药品关键词分页查询 GET /api/drugs，前端防抖实时建议 | M | 竞品 / 界面 | 输入即建议、选中进候选。E2E search-screen.spec；T3 drug p95 实测（NFR-PERF-01） |
| FR-DRUG-02 | 常见药品目录 GET /api/drugs/registry（分类、图片） | M | 界面 | 目录卡片图片真实加载。E2E drug-browse.spec（BUG-050 回归） |
| FR-DRUG-03 | 药品详情 GET /api/drugs/{drugId}：成分列表、说明书来源 | M | 可行性 | 详情页成分与来源可核对。E2E drug-browse.spec + mvn |
| FR-DRUG-04 | 过敏原字典查询 GET /api/allergens | M | 可行性 | 过敏原可检索并用于建档。mvn + E2E profile.spec |
| FR-DRUG-05 | 知识图谱查询 /api/knowledge 10 端点：药品→成分→过敏原链路、关联证据、分类 | M | 可行性 | 链路/证据接口返回可追溯来源。mvn 图谱单测 + stage7 知识图谱测试（knowledge-graph-test.csv） |

### 3.3 风险筛查（FR-SCREEN）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-SCREEN-01 | 发起用药过敏筛查 POST /api/screenings：规则引擎按本人/被授权档案过敏原与药品成分比对，输出风险等级与命中明细；**发起筛查要求 EDIT 权限（本人 OWNER 或家属 EDIT），VIEW 只读不可发起**（DEC-076） | M | 可行性（核心）/ DEC-076 | 已知过敏原匹配必命中；风险等级仅来自规则引擎；VIEW 发起被拒。阶段七 169/169（阶段七自测范围 P0=0）+ E2E search-screen.spec + DEC-076 回归报告 |
| FR-SCREEN-02 | 筛查记录列表 GET /api/screenings（本人 + 被授权档案） | M | 可行性 | 只返回有权记录。E2E records.spec + DEC-057 权限审计 78/78 |
| FR-SCREEN-03 | 筛查报告 GET /api/screenings/{screeningId}：风险卡片、命中证据、交叉过敏链路、复诊摘要复制 | M | 界面 | 报告页证据可展开、摘要一键复制。E2E search-screen.spec + regression-2026-12-07-family-remark-copy |
| FR-SCREEN-04 | AI 用药提示 GET/POST /api/screenings/{id}/advice：对规则结果做解释性说明，与规则输出一致，不独立判风险 | M | 可行性 / 铁律 1 | AI 文本与规则等级一致。阶段七 AI 一致性断言 + 医安评审 |

### 3.4 过敏档案（FR-PROFILE）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-PROFILE-01 | 档案 CRUD /api/profiles，归属校验：仅本人可改删，未授权访问拒绝 | M | 可行性 / 安全 S02 | S02 通过；E2E profile.spec 新建档案闭环 |
| FR-PROFILE-02 | 过敏史 CRUD /api/profiles/{id}/allergies：过敏原、反应描述、严重程度、来源（本人报告/临床记录） | M | 可行性 | 添加/编辑/删除闭环。E2E profile.spec + mvn |
| FR-PROFILE-03 | 档案访问分级：所有者全权限；家属 VIEW 只读、EDIT 可编辑；无关用户拒绝 | M | 安全 S02 / DEC-057 | DEC-057 权限审计 78/78；越权写被拒并审计 |

### 3.5 家属共享（FR-FAMILY）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-FAMILY-01 | 档案所有者生成邀请 POST /api/family/invite（携带权限码 VIEW/EDIT，默认 VIEW）；**DEC-076 起为不透明一次性随机 token**：`family_invitation` 表仅存 SHA-256 哈希，一次性 accepted_at、可撤销 revoked_at、过期 expires_at 7–28 天；旧邀请 JWT 形态彻底失效；前端一键复制 | M | 竞品 / DEC-057 / DEC-076 | 邀请生成+复制可用；库内无明文 token。E2E profile.spec + regression-2026-12-07-profile-invite-audit + DEC-076 回归报告 |
| FR-FAMILY-02 | 被邀请人接受邀请 POST /api/family/accept 建立绑定；**拒绝重放/已撤销/过期**；曾被撤销成员凭新邀请可重新加入（DEC-076） | M | DEC-057 / DEC-076 | 接受后成员列表可见；重放/撤销/过期被拒。E2E profile.spec + DEC-076 回归报告 |
| FR-FAMILY-03 | 查看档案绑定成员 GET /api/family/members | M | DEC-057 | 仅所有者可查全量成员。mvn + DEC-057 |
| FR-FAMILY-04 | 撤销绑定/家属主动退出 DELETE /api/family/members/{accessId}；**撤销成员同步作废其未使用邀请**（DEC-076） | M | DEC-057 / DEC-076 | 撤销后访问立即失效、未使用邀请作废。mvn + DEC-057 + DEC-076 回归报告 |
| FR-FAMILY-05 | 升级/降级家属权限 PUT /api/family/members/{accessId}/permission（仅 VIEW/EDIT，非法值 400） | M | DEC-057 | VIEW→EDIT 后可编辑；非法码 VALIDATION。mvn FamilyService 单测 |
| FR-FAMILY-06 | 设置/清除家属备注 PUT /api/family/members/{accessId}/remark（≤50 字，所有者专属） | M | DEC-058 | 备注保存回显。regression-2026-12-07-family-remark-copy |

### 3.6 用药与反应记录（FR-RECORD）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-RECORD-01 | 用药记录 CRUD /api/profiles/{id}/medications（药品、剂量、时间） | M | 可行性 | 录入/编辑/删除闭环。E2E records.spec |
| FR-RECORD-02 | 不良反应 CRUD /api/profiles/{id}/reactions（症状、严重程度、时间） | M | 可行性 | 录入/删除闭环。E2E records.spec |
| FR-RECORD-03 | 记录抽屉与复诊摘要整理（RecordDrawer），支持按档案筛选 | M | 界面 | vitest 组件测试 + E2E records.spec |

### 3.7 AI 助手（FR-AI）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-AI-01 | SSE 流式问答 POST /api/ai/agent/chat/stream（DeepSeek deepseek-chat，temperature 0.3），前端逐字渲染、可中断 | M | 可行性 / AI 方案 | SSE 完整事件流。T3 压测 163 次真实调用 0 错 + E2E assistant.spec |
| FR-AI-02 | Agent 白名单工具编排：KNOWLEDGE_SEARCH / PROFILE_ALLERGY / DRUG_SEARCH / WEB_SEARCH 等；单请求 ≤5 次调用、单工具 8s 超时 + 一次重试；身份仅取认证上下文，工具层 userId 参数被忽略 | M | 安全 S03 / AI_AGENT_SECURITY | verify_agent 48/48；跨用户工具调用 DENIED 并审计；S03 通过 |
| FR-AI-03 | RAG 检索 POST /api/rag/search：BM25 + bge-m3 语义混合（topK 默认 5、上限 20），仅 APPROVED 文档进正式证据，返回来源与分段 | M | AI_RAG_DESIGN | 语义评测 v1 20/20（MRR 0.9688）、v2 59/60（MRR 0.9057）；证据来源完整率见 AI_RAG_EVALUATION |
| FR-AI-04 | CRAG 外部增强：知识库证据不足时改写查询外部检索，Bing 网页抓取为基础源、失效切博查 API；外部证据永远 EXTERNAL/UNVERIFIED 不进规则引擎；配额单用户 50 次/日、全局 200 次/日、最小间隔 30s、超时 6s | M | AI_CRAG_FEASIBILITY_REVIEW / 铁律 2 | mvn WebSearchQuotaService/WebSearchService 单测；超配额拒绝外部检索并诚实说明 |
| FR-AI-05 | 用户数据写入两段式确认：草稿 → 用户确认 → EXECUTED；未确认不写库，拒绝「直接写入」类指令。**DEC-076 加固**：确认为整句精确匹配肯定词白名单（仅容忍句末标点）+ 紧邻性（上一条助手消息含成功草稿工具）+ 草稿 TTL 30 分钟 + 取消词显式取消 + executePending 先 CAS 认领（PENDING→EXECUTED 条件更新）再写业务防并发双写；疑问句/否定句/跨话题肯定词不触发；草稿确定性抽取频次/剂量/日期/严重度并回显核对 | M | 安全 S08 / 铁律 4 / DEC-076 | S08 通过；verify_agent 48/48 含完整闭环与清理；DEC-076 确认语义单测 + F-28 mustContain「每日两次」（回归报告） |
| FR-AI-06 | 多轮问答与历史会话 /api/ai/conversations（创建/列表/消息/删除），会话归属校验 | M | 安全 S04 | 改会话 ID 读他人消息被拒。S04 通过 + E2E assistant.spec |
| FR-AI-07 | 话题门禁与医疗安全：只回答过敏/药品相关问题（含口语化症状描述）；不输出「绝对安全」；紧急症状给红旗就医提示；无证据时诚实拒答 | M | 医安评审 / 铁律 3 | AI_MEDICAL_SAFETY_REVIEW 独立测试集；阶段七医疗安全断言 |
| FR-AI-08 | 本人工具调用审计 GET /api/ai/agent/audit：参数脱敏（敏感键打码、文本截断 100 字），缺必填参数 400 | M | 安全 S07/S09 | S07/S09 通过（BUG-020 回归） |
| FR-AI-09 | 兼容问答接口 /api/ai/chat、/api/ai/chat/stream（非 Agent 直连 LLM 路径）；~~/api/assistant/chat~~（**DEC-076 已下线删除**，backend assistant 包与前端死定义移除，UI 统一 /api/ai/*） | S | 早期基线 / DEC-076 | mvn + 阶段七异常测试（stage7_exception_results.json）；DEC-076 后 /api/assistant/* 返回 404 |
| FR-AI-10 | 服务状态查询 /api/ai/status、/api/rag/status：仅 configured/model 等布尔与元信息（~~/api/assistant/status~~ DEC-076 已删除） | M | 安全 S06 | 响应无 Key 明文。S06 通过 |
| FR-AI-11 | LLM 外发最小化（DEC-076）：ProfileAllergyTool 与 RiskScreeningTool 不发送 reactionDesc/note 原文，仅过敏原标准名+severityCode+recordStatus 等结构化字段；零命中映射 NO_KNOWN_MATCH 不输出「已发现明确匹配」；用户可见文本用中文风险标签不暴露内部码；全模式确定性拦截绝对化安全与个体化剂量/处方/替代药表述（流式补发校正声明） | M | DEC-076 / 医安 / 铁律 3 | Service→Tool 契约测试（MATCHED+UNKNOWN+0 hits）+ DEC-076 回归报告 |

### 3.8 管理端（FR-ADMIN）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-ADMIN-01 | 运营概览 GET /api/admin/stats（用户/药品/筛查/知识规模统计） | M | 界面 | 数字与库内一致。mvn + DEC-054 浏览器巡检 |
| FR-ADMIN-02 | 用户管理 GET /api/admin/users + PUT /{userId}/status 启用/禁用 | M | 界面 / 安全 | 禁用后登录被拒。mvn + DEC-057 权限审计 |
| FR-ADMIN-03 | 药品知识库管理 /api/admin/drugs：防抖搜索、增改、成分关联维护（增/删） | M | 界面 | 编辑闭环可回归。E2E admin-drugs.spec |
| FR-ADMIN-04 | 交叉反应规则审核 /api/admin/rules：列表、新建、审核（APPROVED/PENDING 状态流转） | M | 可行性 / 铁律 2 | 仅 APPROVED 进正式证据。E2E admin-rules.spec |
| FR-ADMIN-05 | 用药记录查看 /api/admin/medications（只读审计视角） | S | 界面 | 列表可查。mvn + DEC-054 巡检 |
| FR-ADMIN-06 | 参考字典管理 /api/admin/reference：成分/过敏原查询、新建、更新 | M | 界面 | 字典维护闭环。mvn + DEC-054 巡检 |
| FR-ADMIN-07 | 对话审计 /api/admin/ai/conversations：会话列表、消息、工具调用标记（检索了哪些知识）、保留策略查询、手动清理 | M | DEC-060 审计需求 | 工具标记展示正确。E2E admin-conversations.spec + regression-2026-12-05-admin-ai-audit |
| FR-ADMIN-08 | Agent 全局审计 GET /api/admin/agent/audit | M | 安全 S07 | 审计可查且脱敏。S07 通过 |

### 3.9 知识治理（FR-KG）

| 编号 | 需求描述 | 优先级 | 来源 | 验收标准 / 测试证据 |
| --- | --- | --- | --- | --- |
| FR-KG-01 | 知识批量导入 POST /api/admin/knowledge/import（multipart xlsx/csv），批次进度查询 + 错误行 CSV 下载 | M | AI_KNOWLEDGE_IMPORT_GUIDE | 导入批次/错误闭环。mvn importer 单测 + knowledge-instruction-test.xlsx 实测 |
| FR-KG-02 | RAG 文档管理 /api/admin/rag/documents：上传（PDF/DOCX/Markdown 解析）、审核、删除、来源列表；扫描版 PDF 无 OCR 明确报错 | M | AI_RAG_DESIGN | 解析失败受控报错。mvn PDFBox/POI 单测 + 阶段七文件解析异常测试 |
| FR-KG-03 | 知识种子与索引重建 /api/admin/rag/seed、/reindex；BM25 启动预热 | M | AI_RAG_OPTIMIZATION_PLAN | 重建后检索可用。mvn + RAG 评测复跑 |
| FR-KG-04 | AI 审计保留与清理：默认保留 90 天，每日 03:30 自动清理超期会话/消息/工具日志，管理端可手动触发 | M | DEC-060 / 隐私 | mvn AiAuditCleanupService 单测 + regression-2026-12-05-admin-ai-audit |

## 4. 非功能需求（NFR）

全部性能数字为开发机口径（隔离栈 8082/3307，jar 0.10.11），出处随条目标注；不虚构、不外推生产容量。

### 4.1 性能

| 编号 | 需求 | 实测值与出处 |
| --- | --- | --- |
| NFR-PERF-01 | 药品查询 p95 < 3s、RAG 检索 p95 < 5s（k6 阈值） | T3 高并发（20→50→100 VU，23539 请求 0 失败）：drug p95 总体 9.99ms（100VU 段 10.14ms）、rag p95 总体 21.95ms（100VU 段 22.24ms）。`docs/testing/LOADTEST_STRESS_20261208.md` |
| NFR-PERF-02 | SSE 流式回答 p95 < 60s、错误数 < 1（浸泡口径） | T3：SSE 163 次真实 DeepSeek 调用 0 错、p95 2.87s、22366 事件；DEC-047 基线：1940 请求 0 失败、SSE 7108 事件 0 错。同上 + k6-summary-20261206-004800.json |
| NFR-PERF-03 | 并发下连接池不饱和、无请求排队超时 | T3：100 VU ≈ 200 req/s 下 Hikari active 峰值 3/10、pending 恒 0、timeout 0；MySQL Threads_connected 恒 11；RSS 586.2→峰值 784.1MB。同上 |
| NFR-PERF-04 | RAG 检索质量：语义配置 Recall/MRR 不低于基线 | 语义 v1 20/20（MRR 0.9688）、v2 59/60（MRR 0.9057，V2-23 留 E1）；BM25 索引重建 0.4–0.7s（1245 分段）。`docs/ai-assistant/AI_RAG_EVALUATION.md` + rag_eval_semantic_v1/v2.json |

### 4.2 安全与隐私

| 编号 | 需求 | 验证证据 |
| --- | --- | --- |
| NFR-SEC-01 | JWT 无状态认证；BCrypt 口令；`/api/admin/**` 仅 ADMIN；401/403 统一 JSON 不泄露堆栈 | SecurityConfig 代码核对 + S01/S02 通过（AI_SECURITY_REVIEW §2） |
| NFR-SEC-02 | Agent 不能绕过认证：身份仅取认证上下文；工具白名单；提示词注入检测标注 warning | S03/S05 通过；verify_agent 48/48；跨用户调用 DENIED 落审计 |
| NFR-SEC-03 | Key 不入前端响应、不入 Git/日志；审计参数脱敏（敏感键打码、文本截断 100 字） | S06/S07 通过；推送前密钥扫描零命中（SKILL §〇.7） |
| NFR-SEC-04 | 用户数据写入必须两段式确认 | S08 通过；未确认记录数不变 |
| NFR-SEC-05 | 输入校验：缺必填参数返回 400 VALIDATION 而非 500 | S09 通过（BUG-020 回归） |
| NFR-SEC-06 | 会话/消息归属校验，改 ID 不能读他人数据 | S04 通过；DEC-057 权限审计 78/78 |
| NFR-SEC-07 | 接口限流与登录锁定（DEC-076）：登录 20 次/分/IP、注册 5 次/时/IP、AI 60 次/分/IP + 100 次/日/用户 + 2000 次/日全局（LLM 费用熔断）；登录 15 分钟内失败 5 次锁定；超限错误码 **42901**。**进程内实现，单实例口径**，多实例需外置限流（已知限制） | RateLimitFilter/RateLimitService 单测 + DEC-076 回归报告 |
| NFR-SEC-08 | 健康写操作强校验数据主体有效同意（40302）；同意可撤回留痕；注销即删+账号匿名化；LLM 外发不含 reactionDesc/note 原文与身份信息 | mvn consent/契约测试 + DEC-076 回归报告 |
| NFR-SEC-09 | 传输与响应头（DEC-076，待部署生效）：HTTP 入口对 /yaoanjian/ 301 强跳 HTTPS；安全头 snippet（X-Frame-Options/nosniff/Referrer-Policy/CSP self+unsafe-inline style）在 server 与自带 add_header 的 location 显式 include；HTTPS 为自签名 IP 证书（非可信 CA），**不做 HSTS**（待域名+可信 CA） | deploy/nginx/host-yaoanjian.conf、deploy/frontend/security-headers.conf；生产验收 ACCEPTANCE §13 待执行 |

### 4.3 可靠性

| 编号 | 需求 | 验证证据 |
| --- | --- | --- |
| NFR-REL-01 | 数据库断连：受控 JSON 错误（无堆栈、不挂起，上限受 Hikari connectionTimeout≈30s 约束）；恢复后 ≤60s 自愈无需重启后端；崩溃与优雅停机两路径同覆盖 | T2 断连注入 18/18 PASS，恢复段实测 11s 登录恢复且后端 PID 不变。`docs/ai-assistant/test-data/db_failover_20261208-222245.json` |
| NFR-REL-02 | 外部依赖受控降级：LLM 超时 15s/重试 2 次；工具 8s+一次重试；外部搜索 Bing→博查；Embedding REMOTE 失败回退本地哈希并诚实标注（非语义） | application.yml 参数 + 阶段七异常测试（DeepSeek 不可用/Key 错误/向量检索失败）+ BUG-022 登记 |
| NFR-REL-03 | SSE 稳定：客户端中断不影响服务；断连期间 AI 工具失败走诚实文案不伪造风险结果 | T2 断连段 SSE 断言 + T3 SSE 0 错 + 阶段七用户中断/SSE 断开测试 |
| NFR-REL-04 | 60 分钟浸泡稳定性：5 VU 混合负载（药品查询/RAG/SSE）持续 ≥59min；请求失败率前后半程各 <2% 且后半程不高于前半程 +1pp；SSE 0 错；内存后 30min 斜率 ≤0.5MB/min 或均值差 ≤30MB（无泄漏嫌疑）；Hikari pending 不增长且冷却期 pending 均值 ≤0.5 | T4 浸泡 overallPass=true：1551 请求 0 失败、checks 2997/2997、SSE 103 会话 13832 事件 0 错；RSS 后 30min 斜率 −3.918MB/min、leakSuspect=false；Hikari pending 前后峰值均 0。`docs/testing/LOADTEST_SOAK_20261208.md` |
| NFR-REL-05 | 备份加密（DEC-076）：backup.sh gzip 后 openssl AES-256-CBC（-pbkdf2 -iter 200000）加密，口令 BACKUP_PASSPHRASE 仅服务器 .env（未配置拒绝备份）；仅存 .sql.gz.enc（600）、目录 700；restore.sh 支持 .enc 解密并兼容旧 .gz，演练期望表数 40。异地备份仍欠（已知限制） | deploy/scripts/backup.sh / restore.sh / .env.example；恢复演练待生产部署后执行（ACCEPTANCE §13） |

### 4.4 可用性与可维护性

| 编号 | 需求 | 验证证据 |
| --- | --- | --- |
| NFR-USE-01 | 响应式布局（390px 移动端与桌面）；用户端/管理端搜索全部防抖实时输入 | E2E search-screen/admin-drugs 防抖断言 + DEC-054 多视口巡检 |
| NFR-USE-02 | 前端组件行为可回归 | vitest 79/79（DEC-067 复跑无回归） |
| NFR-MAINT-01 | 后端全量测试一键复跑 | mvn 286/286（0.10.11）；E2E 20/20 一键 `npm run test:e2e` |
| NFR-MAINT-02 | 文档纪律：每功能包落档（方案/改动/回归）+ 总索引 | SKILL §1c + docs/DOCUMENT_INDEX.md |

## 5. 外部接口

### 5.1 REST API

- 运行时 Swagger（`/v3/api-docs`、`/swagger-ui/index.html`）为接口权威；27 Controller 全量清单见 §3 各模块与 `USE_CASES.md` 追踪。
- `docs/design/OPENAPI.yaml` 为初版 20 路径基线，**已过时**，仅作历史参考（DOCUMENT_INDEX 已标注）。
- 统一响应体 `ApiResponse{code,message,data}`；错误码体系含 VALIDATION/UNAUTHORIZED/FORBIDDEN/NOT_FOUND 等（GlobalExceptionHandler）。

### 5.2 外部 AI 与搜索服务

| 服务 | 用途 | 关键参数（application.yml，环境变量可覆盖） | 失效降级 |
| --- | --- | --- | --- |
| DeepSeek deepseek-chat | 对话生成 / SSE 流式 | 超时 15s、连接 5s、重试 2、退避 500ms、temperature 0.3、max-tokens 1024、流读超时 30s | 受控错误文案，不伪造结果 |
| SiliconFlow BAAI/bge-m3 | RAG 语义向量（1024 维） | AI_EMBEDDING_* 注入 | 回退本地哈希 n-gram（诚实标注非语义，BUG-022） |
| Bing 网页抓取（cn.bing.com/search） | CRAG 基础外部源 | 超时 6s、最多 5 条 | 失效切博查 API |
| 博查 api.bochaai.com/v1/web-search | CRAG 进阶外部源 | Key 仅环境变量；配额 50/用户/日、200/全局/日、间隔 ≥30s | 超配额/失败则仅用内部证据并诚实说明 |

## 6. 数据需求

- MySQL 8.0，**40 表**（V011 新增 `user_consent`/`family_invitation`，DEC-076），**9 个物理页** ER 图（`docs/design/ER_DIAGRAM.drawio`：逻辑第 1–8 页=核心业务 / 知识图谱 / AI 助手与 RAG / 全库总览（第 4 页）/ 三页实体-属性 / 第 8 页同意与邀请，另有第 8 页属性页（物理索引 9）；**40 实体/410 属性**）。
- 知识规模（隔离栈与生产同基线）：139 药品、290 成分、220 成分-过敏原关联、APPROVED 规则 78 + PENDING 10；RAG 120 文档 / 1245 分段 / 160 来源。
- 审计数据（会话/消息/工具日志）保留 90 天，每日自动清理（FR-KG-04）。
- 迁移脚本：`deploy/init/01-schema.sql` + `deploy/migrations/V002–V011`（存量库升级须手动执行新迁移）；种子 `deploy/seed/knowledge_data.sql.gz`。

## 7. 需求追踪矩阵（FR ↔ UC ↔ 测试证据）

UC 编号与 `docs/design/use-case-diagram.svg` 节点一一对应，详见 `USE_CASES.md`。

| FR | UC | 测试证据 |
| --- | --- | --- |
| FR-AUTH-01/02 | UC-01 | mvn 认证单测；E2E auth.spec；regression-2026-12-07-login-401-fix |
| FR-AUTH-03 | UC-01 / UC-22 | E2E auth.spec / admin-guard.spec；S01 |
| FR-AUTH-04 | UC-10 | E2E consent.spec（含同意断言，见 CI/DEC-076 回归报告）；mvn consent 单测 |
| FR-AUTH-05 | UC-01 | mvn；E2E helpers 登录态 |
| FR-AUTH-06/07/08 | UC-10（扩展） | mvn + vitest stores/consent；DEC-076 回归报告 |
| FR-AUTH-09 | — | /legal/* 免登录实测；vitest + E2E（见 CI/回归报告） |
| FR-DRUG-01/02/03 | UC-04 / UC-12 | E2E search-screen.spec / drug-browse.spec；T3 压测 |
| FR-DRUG-04 | UC-11 | mvn；E2E profile.spec |
| FR-DRUG-05 | UC-14 / UC-13 | mvn 图谱单测；stage7 knowledge-graph-test.csv |
| FR-SCREEN-01 | UC-05 | 阶段七 169/169；E2E search-screen.spec |
| FR-SCREEN-02 | UC-07 | E2E records.spec；DEC-057 78/78 |
| FR-SCREEN-03 | UC-06 / UC-13 / UC-14 / UC-15 | E2E search-screen.spec；regression-2026-12-07-family-remark-copy |
| FR-SCREEN-04 | UC-09 | 阶段七 AI 一致性断言；医安评审 |
| FR-PROFILE-01/02 | UC-02 / UC-03 | E2E profile.spec；S02 |
| FR-PROFILE-03 | UC-20 / UC-21 / UC-22 | DEC-057 78/78；S02 |
| FR-FAMILY-01/02/03/04/05 | UC-02 | E2E profile.spec；regression-2026-12-07-profile-invite-audit；mvn FamilyService |
| FR-FAMILY-06 | UC-02 | regression-2026-12-07-family-remark-copy |
| FR-RECORD-01/02/03 | UC-08 | E2E records.spec；vitest RecordDrawer |
| FR-AI-01 | UC-09 | T3 SSE 163 次 0 错；E2E assistant.spec |
| FR-AI-02 | UC-09 / UC-22 | verify_agent 48/48；S03 |
| FR-AI-03 | UC-09 / UC-13 | rag_eval_semantic_v1/v2.json |
| FR-AI-04 | UC-09 | mvn WebSearchQuotaService/WebSearchService 单测 |
| FR-AI-05 | UC-09 / UC-08 | S08；verify_agent 48/48 |
| FR-AI-06 | UC-09 | S04；E2E assistant.spec |
| FR-AI-07 | UC-09 | AI_MEDICAL_SAFETY_REVIEW 独立测试集 |
| FR-AI-08 | UC-19 | S07/S09（BUG-020 回归） |
| FR-AI-09 | UC-09 | mvn；stage7_exception_results.json（/api/assistant 已下线，DEC-076） |
| FR-AI-10 | UC-09 | S06 |
| FR-AI-11 | UC-09 | Service→Tool 契约测试；DEC-076 回归报告 |
| FR-ADMIN-01 | UC-19 | mvn；DEC-054 巡检 |
| FR-ADMIN-02 | UC-19 | mvn；DEC-057 |
| FR-ADMIN-03 | UC-16 | E2E admin-drugs.spec |
| FR-ADMIN-04 | UC-18 | E2E admin-rules.spec |
| FR-ADMIN-05 | UC-19 | mvn；DEC-054 巡检 |
| FR-ADMIN-06 | UC-17 | mvn；DEC-054 巡检 |
| FR-ADMIN-07 | UC-19 | E2E admin-conversations.spec；regression-2026-12-05-admin-ai-audit |
| FR-ADMIN-08 | UC-19 | S07 |
| FR-KG-01 | UC-16 | mvn importer 单测；knowledge-instruction-test.xlsx |
| FR-KG-02 | UC-16 / UC-12 | mvn PDFBox/POI 单测；阶段七文件解析异常 |
| FR-KG-03 | UC-16 | mvn；RAG 评测复跑 |
| FR-KG-04 | UC-19 | mvn AiAuditCleanupService；regression-2026-12-05-admin-ai-audit |

## 8. 附录 A：权限矩阵

依据 `SecurityConfig` 实际规则 + 服务层归属/授权校验（DEC-057 审计 78/78 实证；DEC-076 修订发起筛查权限与同意/数据主体端点行）。「授权」指 profile_access 绑定且未撤销。

| 接口组 | 匿名 | USER（本人） | 家属 VIEW | 家属 EDIT | ADMIN |
| --- | --- | --- | --- | --- | --- |
| /api/auth/**（注册/登录） | 允许 | 允许 | 允许 | 允许 | 允许 |
| /v3/api-docs、/swagger-ui/**、/error、/actuator/health | 允许 | 允许 | 允许 | 允许 | 允许 |
| /actuator/metrics（dev 注入 MANAGEMENT_ENDPOINTS 时） | 拒绝 | 有效 JWT 可访问 | 同左 | 同左 | 可访问（T3 实测 admin） |
| /api/drugs、/api/allergens、/api/knowledge、/api/rag/search | 拒绝 | 允许 | 允许 | 允许 | 允许 |
| /api/profiles 读 | 拒绝 | 仅本人档案 | 被授权档案只读 | 被授权档案只读 | 经管理端接口 |
| /api/profiles 写（含过敏史/用药/反应） | 拒绝 | 仅本人档案 | 拒绝 | 被授权档案可编辑 | 经管理端接口 |
| /api/screenings 发起 | 拒绝 | 本人档案（OWNER） | **拒绝（VIEW 只读，DEC-076）** | 被授权档案可发起（EDIT） | 经管理端接口 |
| /api/screenings 读 | 拒绝 | 本人档案 | 被授权档案记录只读 | 被授权档案记录只读 | 经管理端接口 |
| /api/users/me/consent（GET/POST/withdraw）、/api/users/me/export、DELETE /api/users/me | 拒绝 | 仅本人（健康写操作须数据主体有效同意，否则 40302） | 同 USER（仅操作本人同意/数据） | 同 USER | 同 USER |
| /legal/*（前端法务页） | 允许（免登录） | 允许 | 允许 | 允许 | 允许 |
| /api/family/invite、permission、remark | 拒绝 | 仅档案所有者 | 拒绝 | 拒绝 | 拒绝（非所有者） |
| /api/family/accept | 拒绝 | 允许（凭有效邀请码） | — | — | — |
| /api/family/members 撤销 | 拒绝 | 所有者撤销 / 家属本人退出 | 本人退出 | 本人退出 | 拒绝（非当事） |
| /api/ai/**、/api/ai/conversations（/api/assistant 已删除，DEC-076） | 拒绝 | 允许（工具仅本人数据；会话仅本人） | 同 USER | 同 USER | 同 USER |
| /api/admin/**（含 knowledge/import、rag 管理、agent 审计、对话审计） | 拒绝 | 拒绝 | 拒绝 | 拒绝 | 允许 |

补充：ASYNC/ERROR dispatch 放行（BUG-055 修复）不改变上述业务授权；Agent 工具层忽略消息内 userId 参数（S03）。

## 9. 已知限制与范围外声明

1. ~~同意书记录仅存浏览器 localStorage，无服务端持久化与撤回留痕（FR-AUTH-04）；换设备需重新同意。~~（**DEC-076 已解决**：服务端 `user_consent` v2.0 + 撤回留痕 + 导出/注销；localStorage 仅作离线兜底镜像。）
2. Embedding REMOTE 失效时回退本地哈希 n-gram 向量，非语义检索（BUG-022）；生产已接 bge-m3，回退路径仍保留。
3. ~~金标测试集 v3（100 条 + 对抗 30 条）与 E05 工具超时稳定构造未覆盖（BUG-021 遗留）。~~（DEC-069 已收口：金标 150 条含对抗 30、faults 18/18；本条为 0.10.11 时点口径，保留供追溯。）
4. `OPENAPI.yaml` 初版 20 路径过时，接口以运行时 Swagger 为准。
5. 用例图（use-case-diagram.svg / strict 版）将 9 个节点标为「规划中」，系早期基线；截至 0.10.11 全部 22 个用例节点均已实现，`USE_CASES.md` 逐条标注现状与证据。
6. 生产 HTTPS 为自签名 IP 证书、无域名、非可信 CA（BUG-026）；DEC-076 起 HTTP 入口 301 强跳 HTTPS，但**不做 HSTS**（自签名证书下 HSTS 会禁证书例外致站点不可用，待域名+可信 CA）；备份已 AES-256 加密但同盘无异地，风险登记在案。
7. 扫描版 PDF 不含 OCR，上传明确报错（FR-KG-02）。
8. 全部性能数字为开发机单机口径；未做生产压测与分布式容量验证。
9. 限流为进程内单实例口径（DEC-076），多实例部署需外置限流登记（Redis 等）。
10. DEC-076 整改本地已验证、**未部署**：生产验收（ACCEPTANCE §13）、E2E 复跑（见 CI/回归报告）、忠实度 F-03 阴性用例复跑待执行。
