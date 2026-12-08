# 药安鉴 · 文字用例说明（USE CASES）

> 文档编号：UC-2026-001。日期：2026-12-08（DEC-067 T7 交付）。
> 配套：`docs/requirements/SRS.md`（FR/NFR 基线）、`docs/design/use-case-diagram.svg`（用例图，另有 strict 版）。
> 状态：与代码基线 0.10.11 对齐；22 个用例全部按实际实现描述，测试证据均为真实执行记录。

## 0. 阅读说明

### 0.1 参与者

| 参与者 | 说明 |
| --- | --- |
| 普通用户（USER） | 注册登录后的本人；对本人档案/过敏史/记录全权限 |
| 家属成员（VIEW / EDIT） | 凭邀请码绑定他人档案；VIEW 只读，EDIT 可编辑过敏史与记录 |
| 管理员（ADMIN） | `/api/admin/**` 全部；知识治理、对话审计、用户启停 |
| 外部服务（辅助参与者） | DeepSeek（生成）、SiliconFlow（bge-m3 向量）、Bing 网页、博查搜索 API |

### 0.2 与用例图的对应及现状标注

UC 编号与 `use-case-diagram.svg` / `use-case-diagram-strict.svg` 节点一一对应。两版图把 9 个节点标为「规划中（P4b / P5 / F08 / 管理端）」：**UC-08、UC-09、UC-16、UC-17、UC-18、UC-19、UC-20、UC-21、UC-22**。该标注是早期设计基线；截至 0.10.11 这 9 个用例已全部实现并有测试证据，本文逐条标注（SRS §9.5 已声明此差异）。图注中「AI 提示与用药记录曾规划为筛查报告的可选扩展」：现 AI 提示经 `GET/POST /api/screenings/{id}/advice` 挂接报告页，用药记录为独立入口（RecordDrawer）。

### 0.3 包含 / 扩展关系（按图基线）

| 关系 | 源用例 | 目标用例 | 语义 |
| --- | --- | --- | --- |
| include | UC-01 注册/登录 | UC-10 签署敏感信息同意书 | 进入档案采集流程前必须完成同意 |
| include | UC-03 维护过敏史 | UC-11 检索过敏原 | 添加过敏史需先检索选定过敏原 |
| include | UC-06 查看筛查报告 | UC-13 查看命中证据 | 报告必含命中证据明细 |
| include | UC-20 查看授权档案 | UC-22 校验访问权限 | 每次读取都过归属/授权校验 |
| include | UC-21 查看授权筛查记录 | UC-22 校验访问权限 | 同上 |
| extend | UC-12 查看说明书来源 | UC-04 查询药品 | 详情页可选展开来源核验 |
| extend | UC-14 查看交叉过敏链路 | UC-06 查看筛查报告 | 报告可选展开图谱链路 |
| extend | UC-15 复制复诊摘要 | UC-06 / UC-07 | 报告或记录列表可选复制摘要 |

### 0.4 全局业务规则（五条铁律，详见 SRS §2.4）

规则引擎是风险唯一权威；仅 APPROVED 知识进正式证据（外部证据永远 EXTERNAL/UNVERIFIED）；未命中不等于安全；用户数据写入两段式确认；Key 永不入 Git/前端。以下各用例的「业务规则」只列增量规则。

## 1. 用户端用例

### UC-01 注册/登录

- 状态：已实现（图基线即已实现）。
- 参与者：普通用户（家属与管理员同入口）。
- 需求追踪：FR-AUTH-01、FR-AUTH-02、FR-AUTH-03、FR-AUTH-05。
- 关联用例：include UC-10。
- 前置条件：后端与数据库可用；注册时用户名未被占用。
- 后置条件：签发 JWT；前端建立登录态并按角色分流。
- 基本流程：1) 提交用户名/密码注册（BCrypt 存储，默认角色 USER）；2) 登录 `POST /api/auth/login` 签发 JWT（JJWT 0.11.5）；3) admin 跳转 `/admin/overview`，user 跳转 `/profile`（未同意则 `/consent`）；4) `GET /api/users/me` 返回本人 userId/roleCode。
- 备选流程：已有账号直接登录；管理员账号登录进入管理端。
- 异常流程：错误凭据返回统一错误不泄露细节；禁用账号登录被拒；失效 token 清态跳转 `/login`；未登录访问受保护页重定向 `/login`；非 ADMIN 访问 `/admin` 重定向 `/profile`。
- 业务规则：无状态会话；密码不落明文；路由守卫在前端、授权校验在后端双层。
- 测试证据：mvn 认证单测；E2E `auth.spec` / `admin-guard.spec`；`regression-2026-12-07-login-401-fix`；安全评审 S01。

### UC-02 管理家庭档案

- 状态：已实现。
- 参与者：普通用户（档案所有者）、家属成员。
- 需求追踪：FR-PROFILE-01、FR-FAMILY-01～06。
- 前置条件：已登录；邀请/权限/备注操作要求档案所有者身份。
- 后置条件：档案与授权绑定关系落库；撤销后访问立即失效。
- 基本流程：1) `POST /api/profiles` 新建档案；2) `POST /api/family/invite` 生成邀请码（权限码 VIEW/EDIT，默认 VIEW）；3) 前端一键复制邀请码；4) 被邀请人 `POST /api/family/accept` 建立绑定；5) `GET /api/family/members` 查看成员；6) `PUT /api/family/members/{accessId}/permission` 升降权限；7) `PUT /api/family/members/{accessId}/remark` 设置备注（≤50 字）。
- 备选流程：家属主动退出与所有者撤销共用 `DELETE /api/family/members/{accessId}`。
- 异常流程：非法权限码返回 400 VALIDATION；备注超 50 字被拒；非所有者调用邀请/权限/备注接口被拒；无效邀请码接受失败。
- 业务规则：permissionCode 仅 VIEW/EDIT；备注为所有者专属；撤销即时生效。
- 测试证据：E2E `profile.spec`；`regression-2026-12-07-profile-invite-audit`；`regression-2026-12-07-family-remark-copy`；mvn FamilyService 单测；DEC-057 权限审计 78/78。

### UC-03 维护过敏史

- 状态：已实现。
- 参与者：档案所有者、家属 EDIT。
- 需求追踪：FR-PROFILE-02、FR-DRUG-04。
- 关联用例：include UC-11。
- 前置条件：已登录且对目标档案有写权限（OWNER/EDIT）；已完成 UC-10 同意。
- 后置条件：过敏史记录落库，可被规则引擎与 AI 工具读取。
- 基本流程：1) 选择档案；2) 检索过敏原字典（UC-11）；3) `POST /api/profiles/{id}/allergies` 添加（过敏原、反应描述、严重程度、来源：本人报告/临床记录）；4) 编辑/删除既有记录。
- 备选流程：从 AI 助手草稿经两段式确认写入（见 UC-09）。
- 异常流程：家属 VIEW 写被拒；无关用户访问被拒；缺必填字段 400 VALIDATION。
- 业务规则：来源字段区分本人报告与临床记录；AI 路径写入必须用户确认。
- 测试证据：E2E `profile.spec`；安全评审 S02；DEC-057 78/78。

### UC-04 查询药品

- 状态：已实现。
- 参与者：登录用户（USER/家属/ADMIN）。
- 需求追踪：FR-DRUG-01、FR-DRUG-02、FR-DRUG-03。
- 关联用例：extend ← UC-12。
- 前置条件：已登录；本地药品库有数据（139 药基线）。
- 后置条件：无写操作；查询行为不落业务库。
- 基本流程：1) 输入关键词，前端防抖实时建议 `GET /api/drugs`；2) 选中进入候选/详情 `GET /api/drugs/{drugId}`（成分列表、说明书来源）；3) 或浏览常见药品目录 `GET /api/drugs/registry`（分类、图片）。
- 备选流程：从目录卡片直接进详情。
- 异常流程：无结果返回诚实空态；未登录 401。
- 业务规则：查询只走本地库，不触发外部抓取路径。
- 测试证据：E2E `search-screen.spec` / `drug-browse.spec`（BUG-050 图片回归）；T3 压测 drug p95 9.99ms（23539 请求 0 失败）。

### UC-05 发起用药过敏筛查

- 状态：已实现。
- 参与者：普通用户（本人档案）。
- 需求追踪：FR-SCREEN-01。
- 前置条件：已登录；档案含过敏史；药品在本地库。
- 后置条件：`screening_record` + `screening_detail` 落库，输出风险等级与命中明细。
- 基本流程：1) 选择档案与药品；2) `POST /api/screenings`；3) 规则引擎按「药品成分 → 成分-过敏原关联（APPROVED）」与档案过敏原比对；4) 返回风险等级与命中明细，进入报告（UC-06）。
- 备选流程：多成分药品逐一比对；成分信息不完整时如实标注不完整。
- 异常流程：未授权档案 403；药品未收录时诚实返回未命中（未命中不等于安全）。
- 业务规则：风险等级仅来自规则引擎；AI 不参与判定（铁律 1）。
- 测试证据：阶段七 169/169（P0=0）；E2E `search-screen.spec`；医疗安全评审独立测试集。

### UC-06 查看筛查报告

- 状态：已实现。
- 参与者：档案所有者、被授权家属（只读）。
- 需求追踪：FR-SCREEN-03。
- 关联用例：include UC-13；extend ← UC-14、UC-15。
- 前置条件：筛查记录存在且当前用户有权读取。
- 后置条件：无写操作。
- 基本流程：1) `GET /api/screenings/{screeningId}`；2) 展示风险卡片；3) 展开命中证据（UC-13）；4) 可选查看交叉过敏链路（UC-14）或复制复诊摘要（UC-15）。
- 备选流程：从记录列表（UC-07）进入。
- 异常流程：修改 screeningId 读他人记录被拒（归属校验）。
- 业务规则：报告风险展示与规则引擎输出一致；AI 提示（UC-09）仅作解释。
- 测试证据：E2E `search-screen.spec`；`regression-2026-12-07-family-remark-copy`；DEC-057 78/78。

### UC-07 查看筛查记录

- 状态：已实现。
- 参与者：普通用户、被授权家属。
- 需求追踪：FR-SCREEN-02。
- 关联用例：extend ← UC-15。
- 前置条件：已登录。
- 后置条件：无写操作。
- 基本流程：1) `GET /api/screenings` 返回本人 + 被授权档案的记录；2) 选择进入报告（UC-06）。
- 异常流程：越权 ID 访问被拒并落审计。
- 业务规则：列表范围 = 本人档案 ∪ 有效授权档案。
- 测试证据：E2E `records.spec`；DEC-057 权限审计 78/78。

### UC-08 记录用药与反应

- 状态：已实现（早期图标「规划中」，P4b 批次落地）。
- 参与者：档案所有者、家属 EDIT。
- 需求追踪：FR-RECORD-01、FR-RECORD-02、FR-RECORD-03。
- 前置条件：对目标档案有写权限。
- 后置条件：`medication_record` / `adverse_reaction` 落库。
- 基本流程：1) 打开记录抽屉 RecordDrawer；2) `POST /api/profiles/{id}/medications` 录入用药（药品、剂量、时间）；3) `POST /api/profiles/{id}/reactions` 录入不良反应（症状、严重程度、时间）；4) 按档案筛选、编辑、删除。
- 备选流程：AI 助手草稿经确认后写入（UC-09 两段式）。
- 异常流程：VIEW 写被拒；缺必填字段 400。
- 业务规则：记录与筛查独立，不自动触发风险判定。
- 测试证据：E2E `records.spec`；vitest RecordDrawer 组件测试（79/79 基线内）。

### UC-09 获取 AI 用药提示

- 状态：已实现（早期图标「规划中」，P5/F08 批次落地）。
- 参与者：普通用户；辅助参与者：DeepSeek、SiliconFlow、Bing、博查。
- 需求追踪：FR-AI-01～10、FR-SCREEN-04。
- 前置条件：已登录；LLM Key 经环境变量配置。
- 后置条件：会话/消息/工具日志落库（保留 90 天）；用户数据写入仅经两段式确认。
- 基本流程（助手形态）：1) `POST /api/ai/agent/chat/stream` 输入问题；2) 输入守卫与话题门禁（过敏/药品相关，含口语化症状）；3) Agent 编排白名单工具（KNOWLEDGE_SEARCH / PROFILE_ALLERGY / DRUG_SEARCH / WEB_SEARCH 等，单请求 ≤5 次、单工具 8s 超时 + 一次重试）；4) RAG 混合检索（BM25 + bge-m3，topK 默认 5 上限 20，仅 APPROVED 进正式证据）；5) 证据不足时 CRAG 改写查询外部检索（Bing 基础 → 博查降级；配额 50/用户/日、200/全局/日、间隔 ≥30s、超时 6s、最多 5 条）；6) DeepSeek 流式生成（temperature 0.3，超时 15s 重试 2）；7) 输出守卫校验风险一致性、禁「绝对安全」、紧急症状红旗提示；8) SSE 逐字渲染，会话与工具调用落审计。
- 备选流程（报告形态）：`GET/POST /api/screenings/{id}/advice` 对既有规则结果做解释性说明；兼容路径 `/api/ai/chat`、`/api/assistant/chat`。
- 异常流程：用户主动中断不影响服务；LLM 不可用受控错误文案不伪造结果；Embedding REMOTE 失败回退本地哈希并诚实标注非语义；超配额拒绝外部检索并诚实说明；工具超时重试后仍失败则如实说明；提示词注入标注 warning；跨用户工具调用 DENIED 并落审计。
- 业务规则：身份仅取认证上下文（工具层 userId 参数被忽略）；写操作必须「草稿 → 用户确认 → EXECUTED」；外部证据永远 EXTERNAL/UNVERIFIED 不进规则引擎；无证据诚实拒答。
- 测试证据：`verify_agent` 48/48；安全评审 S03/S04/S06/S08；T3 压测 SSE 163 次真实调用 0 错（p95 2.87s、22366 事件）；医疗安全评审独立测试集；E2E `assistant.spec`；mvn WebSearchQuotaService/WebSearchService 单测。

### UC-10 签署敏感信息同意书

- 状态：已实现。
- 参与者：普通用户。
- 需求追踪：FR-AUTH-04。
- 关联用例：被 UC-01 include。
- 前置条件：已登录且浏览器无同意标记。
- 后置条件：localStorage 写入 `allergy.consent.v1`，放行建档。
- 基本流程：1) 首次进入档案流程跳转 `/consent`；2) 阅读《敏感个人信息处理规则》并勾选同意；3) 标记写入浏览器 localStorage；4) 工具抽屉 ToolDrawer 可查同意状态。
- 异常流程：未勾选同意不能进入建档。
- 业务规则：采集过敏史前单独同意（个人信息保护法要求）。**已知限制：同意记录无服务端持久化，换设备需重新同意**（SRS §9.1）。
- 测试证据：E2E `consent.spec`。

### UC-11 检索过敏原

- 状态：已实现。
- 参与者：登录用户。
- 需求追踪：FR-DRUG-04。
- 关联用例：被 UC-03 include。
- 前置条件：已登录；过敏原字典有数据。
- 后置条件：无写操作。
- 基本流程：1) `GET /api/allergens` 关键词检索；2) 选定过敏原用于建档或查询。
- 异常流程：无结果诚实空态。
- 测试证据：mvn；E2E `profile.spec`。

### UC-12 查看说明书来源

- 状态：已实现。
- 参与者：登录用户。
- 需求追踪：FR-DRUG-03、FR-KG-02。
- 关联用例：extend UC-04。
- 前置条件：药品详情存在来源记录。
- 后置条件：无写操作。
- 基本流程：1) 药品详情页展开来源列表；2) 核对来源标题、发布方、版本日期。
- 异常流程：来源缺失时如实标注。
- 业务规则：来源可追溯是正式证据的前提（铁律 2）。
- 测试证据：E2E `drug-browse.spec`；mvn。

### UC-13 查看命中证据

- 状态：已实现。
- 参与者：档案所有者、被授权家属。
- 需求追踪：FR-SCREEN-03、FR-DRUG-05。
- 关联用例：被 UC-06 include。
- 前置条件：筛查报告存在命中明细。
- 后置条件：无写操作。
- 基本流程：1) 报告页展开命中证据；2) 查看成分、过敏原、匹配类型与匹配说明。
- 异常流程：无命中时如实展示「未命中不等于安全」。
- 测试证据：E2E `search-screen.spec`；阶段七 `knowledge-graph-test.csv`。

### UC-14 查看交叉过敏链路

- 状态：已实现。
- 参与者：登录用户。
- 需求追踪：FR-DRUG-05。
- 关联用例：extend UC-06。
- 前置条件：图谱存在 APPROVED 关联。
- 后置条件：无写操作。
- 基本流程：1) 报告或图谱页查看「药品 → 成分 → 过敏原」链路（`/api/knowledge` 10 端点）；2) 展开关联证据与来源。
- 异常流程：PENDING 关联不作为正式结论展示。
- 业务规则：仅 APPROVED 规则进正式证据。
- 测试证据：mvn 图谱单测；阶段七 `knowledge-graph-test.csv`。

### UC-15 复制复诊摘要

- 状态：已实现。
- 参与者：档案所有者、被授权家属。
- 需求追踪：FR-SCREEN-03。
- 关联用例：extend UC-06、UC-07。
- 前置条件：报告或记录可读。
- 后置条件：摘要进入剪贴板，无库写。
- 基本流程：1) 报告页/记录页点击一键复制；2) 整理后的复诊摘要写入剪贴板。
- 异常流程：剪贴板 API 不可用时降级为可选中文本。
- 测试证据：`regression-2026-12-07-family-remark-copy`；E2E `search-screen.spec`。

## 2. 管理端用例

### UC-16 管理药品知识库

- 状态：已实现（早期图标「规划中」，管理端批次落地）。
- 参与者：管理员。
- 需求追踪：FR-ADMIN-03、FR-KG-01、FR-KG-02、FR-KG-03。
- 前置条件：ADMIN 角色登录。
- 后置条件：药品/成分关联/知识文档变更落库并留审计；索引可重建。
- 基本流程：1) `/api/admin/drugs` 防抖搜索、新增、编辑药品；2) 维护成分关联（增/删）；3) `POST /api/admin/knowledge/import` 批量导入 xlsx/csv，查询批次进度、下载错误行 CSV；4) `/api/admin/rag/documents` 上传 PDF/DOCX/Markdown（解析 → 审核 → 发布），维护来源列表；5) `/api/admin/rag/seed`、`/reindex` 重建种子与索引（BM25 启动预热）。
- 异常流程：扫描版 PDF 无 OCR 明确报错；解析失败受控报错；导入错误行可下载修正后重传。
- 业务规则：仅 APPROVED 文档进正式证据；导入幂等（file_hash 去重）。
- 测试证据：E2E `admin-drugs.spec`；mvn importer / PDFBox / POI 单测；`knowledge-instruction-test.xlsx` 实测；阶段七文件解析异常测试。

### UC-17 管理过敏原字典

- 状态：已实现（早期图标「规划中」，管理端批次落地）。
- 参与者：管理员。
- 需求追踪：FR-ADMIN-06。
- 前置条件：ADMIN 角色登录。
- 后置条件：成分/过敏原字典变更落库。
- 基本流程：1) `/api/admin/reference` 查询成分/过敏原；2) 新建条目；3) 更新既有条目。
- 异常流程：缺必填字段 400 VALIDATION。
- 测试证据：mvn；DEC-054 浏览器巡检。

### UC-18 审核交叉反应规则

- 状态：已实现（早期图标「规划中」，管理端批次落地）。
- 参与者：管理员。
- 需求追踪：FR-ADMIN-04。
- 前置条件：ADMIN 角色登录。
- 后置条件：规则状态流转（APPROVED/PENDING）落库并留审计。
- 基本流程：1) `/api/admin/rules` 列表查看；2) 新建规则；3) 审核通过（APPROVED）或保持待审（PENDING）。
- 异常流程：非法状态值被拒。
- 业务规则：仅 APPROVED 进规则引擎与正式证据（当前基线 APPROVED 78 + PENDING 10）。
- 测试证据：E2E `admin-rules.spec`。

### UC-19 查看操作日志

- 状态：已实现（早期图标「规划中」，管理端批次落地）。
- 参与者：管理员（全量审计）；普通用户（仅本人工具调用审计）。
- 需求追踪：FR-ADMIN-01、FR-ADMIN-02、FR-ADMIN-05、FR-ADMIN-07、FR-ADMIN-08、FR-AI-08、FR-KG-04。
- 前置条件：ADMIN 角色（管理端接口）；本人登录（个人审计接口）。
- 后置条件：清理操作删除超期审计数据。
- 基本流程：1) `GET /api/admin/stats` 运营概览；2) `/api/admin/users` 用户管理与启停；3) `/api/admin/medications` 用药只读审计；4) `/api/admin/ai/conversations` 对话审计（会话、消息、工具调用标记：检索了哪些知识）；5) `GET /api/admin/agent/audit` Agent 全局审计；6) 本人 `GET /api/ai/agent/audit` 查看自己的工具调用；7) 保留策略查询与 `POST /api/admin/ai/cleanup` 手动清理。
- 异常流程：非 ADMIN 访问管理端审计被拒；缺必填参数 400。
- 业务规则：审计参数脱敏（敏感键打码、文本截断 100 字）；保留 90 天，每日 03:30 自动清理超期会话/消息/工具日志。
- 测试证据：E2E `admin-conversations.spec`；`regression-2026-12-05-admin-ai-audit`；安全评审 S07/S09（BUG-020 回归）；mvn AiAuditCleanupService 单测；DEC-054 巡检。

## 3. 授权与系统用例

### UC-20 查看授权档案（只读）

- 状态：已实现（早期图标「规划中」，DEC-057 批次落地）。
- 参与者：家属成员（VIEW/EDIT）。
- 需求追踪：FR-PROFILE-03。
- 关联用例：include UC-22。
- 前置条件：存在有效 profile_access 绑定。
- 后置条件：无写操作。
- 基本流程：1) 家属登录；2) 读取被授权档案与过敏史（只读视图）。
- 异常流程：绑定被撤销后访问立即失效；无关用户 403。
- 业务规则：VIEW 只读；EDIT 的写路径走 UC-03/UC-08。
- 测试证据：DEC-057 权限审计 78/78；安全评审 S02。

### UC-21 查看授权筛查记录

- 状态：已实现（早期图标「规划中」，DEC-057 批次落地）。
- 参与者：家属成员（VIEW/EDIT）。
- 需求追踪：FR-PROFILE-03、FR-SCREEN-02。
- 关联用例：include UC-22。
- 前置条件：存在有效授权绑定。
- 后置条件：无写操作。
- 基本流程：1) `GET /api/screenings` 列表含被授权档案记录；2) 只读打开报告。
- 异常流程：越权 ID 被拒并落审计。
- 测试证据：DEC-057 78/78；E2E `records.spec`。

### UC-22 校验访问权限

- 状态：已实现（早期图标「规划中」；作为横切系统用例随 DEC-057 审计固化）。
- 参与者：系统（被 UC-20/UC-21 include；实际覆盖全部受保护接口与 Agent 工具）。
- 需求追踪：FR-AUTH-03、FR-PROFILE-03、FR-AI-02。
- 前置条件：请求携带 JWT（或匿名访问白名单路径）。
- 后置条件：放行或 401/403 统一 JSON；越权尝试落审计。
- 基本流程：1) JwtAuthFilter 解析 JWT 与账号状态；2) SecurityConfig 角色规则（`/api/admin/**` hasRole ADMIN）；3) 服务层归属/授权校验（OWNER/EDIT/VIEW）；4) Agent 工具层再次校验身份（仅取认证上下文，忽略消息内 userId）。
- 异常流程：失效 token 401；越权 403；提示词注入标注 warning 不越权。
- 业务规则：工具内部必须重新校验权限，不能只依赖 Controller（AI_MODULE_DEPENDENCIES §8.1）。
- 测试证据：安全评审 S01/S02/S03；DEC-057 权限审计 78/78；`verify_agent` 48/48（跨用户 DENIED）。

## 4. 覆盖核对

- 22/22 用例均有实现与测试证据；SRS §7 追踪矩阵中每个 FR 至少映射到一个 UC，无空行。
- 早期「规划中」9 节点全部闭环；剩余规划项（金标 v3、E05、OCR、语音、长辈模式、NMPA 对接）不在用例图节点内，见 `docs/ai-assistant/AI_CAPABILITY_ROADMAP.md`。
