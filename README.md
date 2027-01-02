# AllergyLLM · 药物过敏风险智能筛查与安全用药平台

基于大模型与过敏原知识库的药物过敏风险智能筛查与安全用药平台。面向具有明确药物过敏史的个人及其家属，提供个人过敏档案管理、家属共享、药品信息查询、成分级过敏风险筛查、AI 辅助解释与智能用药问答。

> **定位声明：本项目为演示环境，仅使用测试数据，不构成医疗服务。** 线上 HTTPS 为自签名 IP 证书（无域名，非可信 CA）；HTTP 入口对 `/yaoanjian/` 路径 301 强跳 HTTPS（DEC-076）。

> **DEC-085（2026-12-23，纯数据）**：知识图谱数据扩充——修正 5 条药品-成分错配并补充克拉维酸关联，新增并审核 29 条过敏规则（NSAIDs / 酰胺类局麻药 / 奥卡西平 / 氨曲南 / 曲马多 / 克拉维酸 / 青霉素类↔头孢菌素类交叉过敏）与 29 条成分来源核验；生产 APPROVED 规则 83→112、覆盖成分 81→90（90/290≈31.0%）。
> **DEC-110（2026-12-27）：修复家庭成员档案邀请码复用漏洞——`FamilyService.acceptInvitation` 改为条件原子消费（`accepted_at IS NULL AND revoked_at IS NULL AND expires_at > NOW()`，并发/重复提交仅 1 次成功），已为有效家庭成员时拒绝再次接受邀请码，并校验档案当前所有者不能使用自己生成的邀请码；前端两处接受入口增加防重复提交守卫；后端 454/454、前端 138/138；生产 0.12.5 实测自邀拒绝、顺序/并发重复均仅 1 次成功；版本 0.12.5。
> **DEC-109（2026-12-27）**：修复后端重启窗口内新增用药提醒偶发报错（新增 `GET /api/health` 健康探测供启动等待使用，错误方法统一返回 405 而非 500）；安卓演示包升级 **0.12.4**（versionCode 124，含 DEC-106~109 最新功能，约 30.1MB，登录页可下载）；后端 452/452、前端 138/138；版本 0.12.4。
> **DEC-108（2026-12-27）**：AI 助手流式思考过程（DeepSeek `thinking` 模式，SSE `reasoning` 事件）：思考时展开显示，开始回答自动收起，可点击「查看思考过程」展开；V020 `ai_conversation_message.reasoning_content` 落库并随历史回放；移除「当前以本地知识模式回答」横幅，过滤用药信息整理/平台确定性规则/基于本地规则等元说明；后端 451/451、前端 138/138；版本 0.12.3。
> **DEC-107（2026-12-26）**：识药页保留上次识别结果（切换页面/刷新回来不消失，随时可重新上传）、新增历史识别记录 `GET /api/drugs/recognize/history` 与列表还原、删除模板多余提示；症状追问新增否定选项（单选「没有」、多选「以上都没有」，与「不知道」/具体选项互斥）；AI 助手隐藏思考过程（提示词禁用 + 后端与前端剥离 `<think>` 段）；后端 449/449、前端 136/136；版本 0.12.2。
> **DEC-106（2026-12-26）**：用药后症状分析重构——`/scan` 下线独立症状页签，候选药品新增「服后不舒服？描述症状」→ 自动拼「我服用了「X」之后，出现了：…」跳 AI 助手自动发送；模型按需以选项追问（至多 2 轮×3 题、每题含「不知道 / 说不清」、可跳过，硬约束由代码兜底）；线索改定性档位（无百分比）；信息不足时应回答由代码追加【信息不足说明】（缺少 → 影响 → 下次建议）；V019（`clarify_json`、`agent_pending_clarify`）；后端 443/443、前端 131/131；版本 0.12.1。
> **DEC-105（2026-12-25）**：① 知识图谱布局重排（列距按标签实测文本计算、节点 408×148、行距 76、取消 150% 放大改全宽单列），标签不再压节点/被裁切；② 模块主标题 `--t-h1`/`--t-display` 缩到 3/4；③ 用药提醒：V018 加 `reminder_enabled/alarm_enabled`，新增 `GET /reminder-schedule` 与 `PUT /{planId}/reminder-preference`；Web 端到点系统通知（未授权降级页内提示）+ 保存计划后三选弹窗（设手机闹钟 / 仅应用内提醒 / 不再询问）；④ 安卓演示包（Capacitor 6，`com.allergyllm.platform` 0.12.0）：本地通知排未来 7 天、自定义 `AlarmClock` 插件一键写系统闹钟、演示包仅对 101.37.241.65 放行 TLS，登录页可下载 `download/yaoanjian-demo.apk`；构建脚本 `scripts/build-android.ps1`；版本 0.12.0。
> **DEC-104（2026-12-25）**：拍照识药（`/scan` 拍照 → 本地 OCR 候选 → 用户确认 → 药品详情/过敏原比对，风险结论仍只来自规则引擎；`POST /api/drugs/recognize`、`confirm`）与过敏症状分析（`POST /api/symptom-analysis`：紧急关键词先短路不调 LLM，普通情况 LLM 结构化输出可能过敏原/就诊建议/需补充信息，附档案交集与免责声明；AI 助手新增 SYMPTOM_ANALYSIS 工具）；V017 迁移（`drug_image_job`、`symptom_analysis`，库 46 表）；生产 OCR 由独立常驻容器 `yaoanjian-ocr`（RapidOCR）执行；版本 0.11.24。
> **DEC-103（2026-12-25）**：全站字体 ×1.5 并适配控件承载尺寸（`--fs-scale`）；统一证据链 `GET /api/screenings/{screeningId}/evidence` + `EvidenceDrawer`（结果页/助手回复/知识图谱检查器入口）；规则 AI 预审（确定性检查 + LLM 报告，AI 完成前人工审核阻断，失败可带原因强制并留痕，存量 117 条批量预审 DONE/FLAG）；V016 迁移；版本 0.11.23；存量库已执行 V016（44 表）。
> **DEC-102（2026-12-24）**：导航选中态改版为「浅纸底 + 左侧 3px 红色竖条 + 文字加粗（ink）」——用户端侧栏分组父级（当前组）、子项、独立项（知识图谱/AI 助手）、移动底部标签栏与管理端顶部导航统一该方案（替代 DEC-101 的深色实心块），编号/圆点转红色；版本 0.11.22。
> **DEC-101（2026-12-24）**：① 去除药品查询最少 2 字限制——`SearchView` 核对按钮改为非空即可点击、建议检索 1 字即触发、提交校验改「请输入药品名称」；`CandidatesView` 实时搜索与 runSearch 均去掉 2 字门槛（后端 `DrugService.search` 本就无长度限制）。② 统一导航选中态为深色（`--ink` 底 `--paper` 字）：用户端侧栏分组父级（当前组高亮）、侧栏子项、移动端底部标签栏均改为深色选中，与 AI 助手一致；管理端导航选中态深色保持并已实测。版本 0.11.21。
> **DEC-100（2026-12-24）**：知识图谱连线标签重叠修复——同目标节点（如青霉素类）的多条规则连线标签间距 < 36 时纵向错开（后一个下移 40 循环避让，最多 12 次），阿莫西林克拉维酸钾片图谱「中风险 · 交叉反应 / 低风险 · 交叉反应」不再重叠，连线标签重叠对数 1→0；版本 0.11.20。
> **DEC-099（2026-12-24）**：① **管理端新增重置密码接口** `PUT /api/admin/users/{userId}/password`（`AdminUserService.resetPassword`，BCrypt 存库，6–64 位校验，不存在用户 404）；已用它把唯一管理员 admin 与 user1、user2 的密码统一改为 `241825303`（部署前备份 `backups/allergy_llm_20261224_192637.sql.gz.enc`，三者新密码登录验证通过，旧密码失效）。② **知识图谱固定并放大字体**：移除平移拖拽与缩放（工具栏「－/＋/重置视图」替换为「固定视图」），SVG `viewBox` 1120→1260、列坐标与节点尺寸 ×1.26、节点行距加大；节点/连线文字字号整体 ×2（类型 9→18px、标题 14→28px、副标题 10→20px、规则标签 10.5→21px、辅料标签 10→20px），标签宽度与命中点同步放大，弱化态透明度 0.18/0.38→0.45/0.62 保证可读；版本 0.11.19。
> **DEC-098（2026-12-24）**：管理端「基础数据 · 成分」表格错位修复——原成分行多出一个别名单元格导致整行右移（计划/操作错位、按钮换行），现将别名并入「标准名称」列下（与药品/过敏原/来源行一致：7 列 7 格），并调整成分/过敏原/知识来源三表列宽；同时项目名称「用药安全平台」全量改为《**安全用药平台**》（用户端/管理端品牌、登录/同意/法务页、隐私政策/用户协议、导出文件名、后端 AI 提示词，共 26 处）；版本 0.11.18。
> **DEC-097（2026-12-24）**：管理端「药品」并入「基础数据」模块——原独立菜单项移除（导航 01 概览/02 用户/03 规则审核/04 基础数据/05 知识治理），`AdminDrugsPanel.vue` 作为「药品」页签成为基础数据页默认页签（药品/成分/过敏原/知识来源），支持 `?tab=drugs|ingredients|allergens|sources` 直达；原 `/admin/drugs` 页保留兼容（概览/治理页入口改指 `/admin/reference?tab=drugs` 并新增 `/admin/reference/drugs` 重定向）；版本 0.11.17。
> **DEC-096（2026-12-24）**：管理端「药品」列表与用户端本地药库（常见药品）对齐——`/api/admin/drugs` 新增 `scope`（`LOCAL` 默认：有效且带图非占位，中文/本地药品优先，与 `/api/drugs/registry` 同 SQL 同排序、含别名关键词，生产实测 138 条与用户端集合/顺序/图片完全一致；`ALL`：全部 144 条含停用/无图）；药品行新增图片缩略图（无图/占位/失效态）与编辑弹窗图片预览；`AdminStatsService` 概览药品数改与用户端同口径（138），治理页「本地药库」文案改「全部入库药品（含停用/无图）」；6 个无图 openFDA 药品（211、232–236）经管理端 API 停用（审计留痕，部署前备份）；`AdminDrugView` 补 `@JsonInclude(ALWAYS)` 返回空字段；版本 0.11.16。
> **DEC-095（2026-12-24）**：管理端用户管理集成每用户用药记录与 AI 对话——用户行保留「停用/启用」并新增「用药记录」「AI 对话」按钮，弹窗分页列表（10 条/页；AI 对话可下钻消息与工具调用审计）；后端 `/api/admin/medications`、`/api/admin/ai/conversations` 新增可选 `userId` 精确过滤；独立菜单「用药记录」「对话审计」合并移除（旧路由重定向 `/admin/users`），AI 质量统计/保留策略/过期清理迁入概览；版本 0.11.15。
> **DEC-094（2026-12-24）**：常见药品（本地药库）138 个药品图片逐张核验并替换不符项——CN 药品新增 **48 张**博查公开商品图（`cn-<id>.*`，经人工看图核对通用名/商品名/厂商），其余 28 个未找到可靠商品图保留原图（DailyMed 非本药实拍标注或占位）；US 药品按 DailyMed 品牌+厂商精确重抓 **35 张**（含 openFDA Aurobindo 布洛芬、P&L 低剂量阿司匹林）；经管理端 API 更新 48 条 `image_url`（审计留痕，部署前备份）；版本 0.11.14。
> **DEC-093（2026-12-24）**：按用户指定删除 3 处提示——查药页「你的过敏原」下「结果按当前档案比对，结果页会写明使用的档案编号与筛查时间」（并清理 `.dossier__foot` 样式）；我的档案完整度提示中「仍有记录缺严重程度、反应表现或确认状态，补全后可提升判定准确度」分支（改为空串并 `v-if` 隐藏，保留「还没有过敏记录…」「档案信息完整…」两条）；AI 助手首页输入框下「Enter 发送 · Shift+Enter 换行 · 请勿输入姓名与手机号」（会话页短提示保留）；版本 0.11.13。
> **DEC-092（2026-12-23）**：按用户第二批勾选删除 4 处小字说明——查药搜索框下「支持标准名 · 商品名 · 常见别名…」、药品详情 openFDA「以下文字来自公开药品说明书资料…」、新增用药计划弹窗底「计划内容完全由你填写…」、反应日志弹窗「反应日志只用于个人回顾…不构成诊断…」免责块（编号 12/14/16/53 已含于 DEC-091）；其余小字保留；版本 0.11.12。
> **DEC-091（2026-12-23）**：按用户勾选删除 7 处小字说明——查药页底「找不到你的药…查不到不等于安全」、筛查结果页「药片大小表示成分地位…」「数据不足时规则引擎不补齐…」「风险等级由规则引擎判定…」、AI 无建议时兜底说明、AI 来源/提示词版本行（含 `adviceSource` 死代码）、AI 助手风险卡片脚注「风险结论由规则引擎产生…」；其余小字保留；版本 0.11.11。
> **DEC-090（2026-12-23）**：家庭照护「照护动态」由「加载更早动态」追加式改为**分页列表**（每页 10 条，上一页/下一页 + 页码跳转，区块头显示总条数；切换分类/档案自动回到第 1 页）；版本 0.11.10。
> **DEC-089（2026-12-23）**：家属权限文案去掉「推荐」（只读）；邀请码有效期选项改为 5 分钟 / 1 小时 / 7 小时 / 24 小时（后端邀请接口支持 `expireMinutes`，兼容 `expireHours`）；user1/user2 补充筛查、用药计划与打卡、家庭照护权限/备注/有效期、过敏原演示数据；图谱模拟区过敏原不再显示编号占位名称；版本 0.11.9。
> **DEC-088（2026-12-23）**：移除用户端全部「Screen 0X · …」眉标，以及知识图谱、家庭照护、用药计划、复诊摘要大标题下的说明小字，界面更简洁；版本 0.11.8。
> **DEC-087（2026-12-23）**：侧边栏收窄为 174px（原 232px 的 3/4），「档案管理」上移至「知识图谱」之前（01 查药 / 02 档案管理 / 03 知识图谱 / 04 AI 助手）；清理前端重复免责声明与冗余说明（工具面板仅保留操作标题，移除每项描述、重复副标题与底部说明，移除「撤回同意」入口）；工具面板可点击行增加悬停/按下背景块反馈。版本 0.11.7。
> **DEC-086（2026-12-23）**：桌面端顶部导航改为左侧边栏（4 个一级入口：查药 / 知识图谱 / 档案管理 / AI 助手；查药含药品信息、用药记录，档案管理含我的档案、家庭照护），**常见药品并入药品信息**（页内页签、旧 `/common-drugs` 自动跳转）、**用药计划并入用药记录**（页内页签、旧 `/plans` 自动跳转）；AI 助手隐藏模型名与服务商（页头改「智能问答」、消息头仅显示「AI 助手 · 回复/生成中」）；移动端提供抽屉式侧栏与底部标签栏；版本 0.11.6。
> **DEC-084（2026-12-23）**：顶部导航改为横向滑动轮播条，一屏默认展示 4 项（左右箭头翻页、路由切换自动滚入当前项、触摸可滑动），版本 0.11.5。
> **DEC-083（2026-12-23）**：方案 2 知识图谱可视化与规则增强（`/knowledge-graph` 交互图谱、筛查命中高亮、规则来源筛选/历史对比/回滚需重审）；方案 6 管理端知识治理（`/admin/governance` 规则覆盖率与未覆盖成分、导入批次队列与失败重试、来源核验看板、药品图片完整性、审计日志检索/导出）；迁移 V015；版本 0.11.4。
> **DEC-082（2026-12-23）**：方案 1 用药计划与随访提醒（今日待办/打卡/依从性/.ics 提醒/复诊摘要打印与 Markdown 导出）与方案 4 家庭照护协同（授权有效期到期自动失效、照护动态日志、家属代录标识）；迁移 V014，本地 0.11.3，未部署生产（生产仍 0.11.2）。
> **DEC-081（2026-12-23）**：全仓移除专有名称，统一以通用描述「用药安全平台」占位；常见药品仅展示带图药品并中文优先；DEC-080 外部导入/别名/来源/NO_KNOWN_MATCH 整改详见 SRS。

**当前状态：本地 = 生产 0.12.5（2026-12-27 已部署，含安卓演示包 0.12.4；含 DEC-080 外部导入默认关闭/别名与来源维护/NO_KNOWN_MATCH 统一、DEC-081 去专有名称与常见药品带图中文优先、DEC-082 用药计划/随访提醒/复诊摘要与家庭照护协同、DEC-083 知识图谱可视化/规则历史回滚/管理端知识治理、DEC-084 顶部导航一屏 4 项横向滑动、DEC-085 知识图谱数据扩充、DEC-086 左侧边栏导航/常见药品并入药品信息/用药计划并入用药记录/AI 助手隐藏模型信息、DEC-087 侧栏 174px/顺序调整/冗余文案与撤回入口清理/工具行交互反馈、DEC-088 去 Screen 眉标与标题下小字、DEC-089 家属权限文案/邀请码有效期选项/user1·user2 演示数据、DEC-090 照护动态分页列表、DEC-091 删除 7 处选定小字说明、DEC-092 第二批删除 4 处小字说明、DEC-093 再删 3 处指定提示、DEC-094 常见药品图片重新抓取核验替换、DEC-095 管理端用户管理集成用药记录/AI 对话弹窗并迁移概览统计、DEC-096 管理端本地药库与用户端一致、DEC-097 管理端药品并入基础数据页签、DEC-098 基础数据表格错位修复与更名《安全用药平台》、DEC-099 管理端重置密码接口与账号改密/知识图谱固定与字号翻倍、DEC-100 知识图谱连线标签重叠修复、DEC-101 去除药品查询 2 字限制与导航选中态统一深色、DEC-102 导航选中态改浅纸底+左红条、DEC-103 字号×1.5/统一证据链/规则 AI 预审、DEC-104 拍照识药/过敏症状分析、DEC-105 图谱布局重排/主标题缩至3/4/用药提醒与安卓演示包、DEC-106 识药后症状分析/模型按需追问/信息不足说明、DEC-107 识药持久化与历史/追问否定项/隐藏思考过程、DEC-108 思考过程折叠与清除元说明、DEC-109 修复新增用药提醒报错与安卓演示包 0.12.4；存量库已执行 V012–V020，46 表；生产知识数据 144 药品 / 290 成分 / 221 药-成分关联 / 117 规则（APPROVED 112 + PENDING 5））** 个人独立开发的全栈 + AI 应用项目（Vue 3 + Spring Boot 3 + MySQL + 混合 RAG/Agent），已云服务器部署，覆盖「设计 → 开发 → 测试 → 部署 → 运维」全流程（AI 编程助手辅助实现，已披露）。

## 核心原则

- 风险判定由**规则引擎**完成，大模型只负责辅助解释与信息整理，**不参与风险等级判定**。
- 筛查结果必须可追溯到具体药品成分、过敏原规则与知识来源。
- 未命中已知规则不等于安全；数据缺失需明确提示。零命中一律映射「未命中已知规则」（NO_KNOWN_MATCH），不输出「已发现明确匹配」（DEC-076）。
- 大模型请求只发送必要的结构化字段（过敏原标准名、严重程度码、记录状态等），不发送姓名、手机号等身份信息，也不发送过敏反应描述/备注原文（DEC-076 外发最小化）。
- 健康数据写操作（建档/过敏与用药记录增改）须数据主体（档案所有者）的有效服务端同意（v2.0，可撤回，错误码 40302，DEC-076）。

## 功能总览

**用户端（10 个业务页面 + 法务页 `/legal/*`）**

- 左侧边栏导航（174px，桌面固定 / 移动端抽屉）：**查药**（药品信息 / 用药记录）、**档案管理**（我的档案 / 家庭照护）、**知识图谱**、**AI 助手**；底部当前档案切换、工具面板、管理端入口；桌面端可收起侧栏
- 注册 / 登录（JWT，登录令牌带 `typ=access`）、知情同意（服务端 `user_consent`，可撤回）、健康档案与过敏记录管理
- 用药记录与不良反应记录、家属邀请（不透明一次性随机 token，可撤销/过期 7–28 天）与档案共享授权
- 用药计划与随访提醒：今日待办与打卡（已服/跳过/撤销）、按日切换与漏服区分、近 7 天依从性、`.ics` 日历提醒导出、复诊摘要打印与 Markdown 导出（并入用药记录页签 `/records?tab=plans`，复诊摘要 `/follow-up`；旧 `/plans` 自动重定向）
- 家庭照护协同（`/family`）：档案所有者/可编辑照护者/只读亲属角色、授权有效期到期自动失效、照护动态日志（分页列表，每页 10 条，谁在何时改了什么）、今日照护待办、代家属发起筛查留操作人
- 本人数据导出（`GET /api/users/me/export`）与账号注销（`DELETE /api/users/me`，健康数据立即删除、账号匿名化停用）；用户协议 / 隐私政策 / 敏感信息处理规则三份法务正文（`frontend/src/legal/`，免登录可读）
- 药品搜索 / 详情 / 常用药、成分级过敏风险筛查（规则引擎，结果可溯源；发起筛查要求 EDIT 权限，VIEW 只读）
- 常见药品目录（已并入「药品信息」页签 `/search?tab=common`，旧 `/common-drugs` 自动重定向）：仅展示带药品图片的有效药品（无图/占位图药品不展示，图片失效自动移出）；中文/本地药品优先展示
- 知识图谱 `/knowledge-graph`：药品→成分（有效/辅料）→过敏原可交互图谱，点击节点/规则查看审核状态与来源证据；可按当前档案过敏原模拟并高亮命中路径；从筛查结果页可高亮本次命中路径（仅 APPROVED 规则入结论）。当前生产知识数据：290 成分、221 药-成分关联、117 条规则（APPROVED 112 / PENDING 5，覆盖 90 个成分），常见药默认图谱展示 5 个节点、4–5 条边（含交叉过敏与证据）
- AI 助手「小医仙」：SSE 流式问答、多轮会话、单 Agent 工具调度（查档案 / 查药品 / 筛查 / RAG 检索 / 知识图谱 / 联网搜索）、筛查报告 AI 解释；确认写入为整句白名单 + 紧邻草稿 + 30 分钟 TTL + CAS 防并发双写（DEC-076）
- 旧版 `/api/assistant/status|chat` 接口已下线删除（DEC-076），当前 UI 统一走 `/api/ai/*`

**管理端（5 个页面）**

- 总览统计（含 AI 质量统计、审计保留策略与清理过期数据，DEC-095 自对话审计迁入）、用户管理、基础数据（**药品 / 成分 / 过敏原 / 知识来源** 四个页签，DEC-097 药品由独立页并入）、规则审核、知识治理
- 用户管理每行保留「停用/启用」，新增「用药记录」「AI 对话」按钮：弹窗分页列表（10 条/页）查看该用户名下档案的用药记录与 AI 对话历史（AI 对话可下钻消息与工具调用审计）；独立「用药记录」「对话审计」菜单已合并移除，旧 `/admin/medications`、`/admin/conversations` 重定向 `/admin/users`
- 规则审核（引用来源须先在该成分来源关联核验为 VERIFIED）
- 外部候选药品（openFDA）仅管理端显式预览与导入，默认关闭（`EXTERNAL_DRUG_IMPORT_ENABLED=false`）；导入药品为待审停用状态并写审计，用户查询链路不做任何外部抓取
- 知识治理工作台（`/admin/governance`）：规则覆盖率与未覆盖成分、导入批次队列（错误明细/CSV/失败重试）、来源核验看板、药品图片完整性（缺图/占位图）、审计日志检索与 CSV 导出；规则审核页支持来源核验状态筛选、历史版本差异对比与回滚（回滚一律重置为待审核）

**AI 技术要点**

- 零命中口径：规则引擎未命中任何已审核规则时 `matchStatus=NO_KNOWN_MATCH`（历史数据经 V012 回填），不写 `MATCHED`
- 混合 RAG：BM25 + 向量（bge-m3 1024 维）RRF 融合，进程内检索，无独立向量服务；150 条金标 × 3 通道消融实验（见 [AI_RAG_EVALUATION_V3.md](docs/ai-assistant/AI_RAG_EVALUATION_V3.md)）

![RAG 消融实验通过率](docs/ai-assistant/rag-ablation-chart.svg)
- 单 Agent 工具调度：工具调用审计、高风险写操作二次确认（整句精确匹配 + 紧邻性 + TTL + CAS 认领）、轮次 / 超时限制
- CRAG 联网检索（博查）+ 配额限流；忠实度双轨评测 36/36 通过（DEC-069 run2；F-03 归因已更正为引擎映射缺陷，DEC-076 已修，改阴性用例待复跑）
- LLM 用量与成本落库（`ai_llm_usage`），审计日志定时清理；接口限流（登录 20 次/分/IP、注册 5 次/时/IP、AI 60 次/分/IP + 100 次/日/用户 + 2000 次/日全局费用熔断，进程内单实例口径，DEC-076）

## 技术栈

| 分类 | 技术 |
| --- | --- |
| 前端 | Vue 3 + Vite + Element Plus + ECharts（vitest 单测 + Playwright E2E） |
| 后端 | Java 17 + Spring Boot 3.2.5 + Spring Security / JWT |
| 持久层 | MyBatis-Plus 3.5.7 + MySQL 8.0（utf8mb4，40 张表，V002–V011 版本化迁移） |
| AI | DeepSeek Chat（OpenAI 兼容接口）+ SiliconFlow bge-m3 Embedding + 博查联网搜索 |
| 接口 | RESTful API + SpringDoc OpenAPI（Swagger UI） |
| 部署 | Docker Compose（MySQL / 后端 / Nginx 三容器）+ 云服务器宿主 Nginx 反代 |

## 系统架构

![系统架构总览](docs/design/architecture-page1-overview.png)

- 三容器部署：MySQL（仅内部网络，不暴露公网）→ Spring Boot 后端 → Nginx（前端静态资源 + `/api` 反代，仅绑定 127.0.0.1:8090，由宿主 Nginx 以 `/yaoanjian/` 子路径对外提供 HTTPS；HTTP 入口对该路径 301 强跳 HTTPS，HTTPS 为自签名 IP 证书、非可信 CA，暂不启用 HSTS）。
- RAG 检索为 Java 进程内 BM25 倒排索引 + 库内向量余弦相似度，RRF 融合排序；无 Redis、无独立向量数据库。
- 全库 ER 图：[ER_DIAGRAM.drawio](docs/design/ER_DIAGRAM.drawio) **9 个物理页 / 40 实体 / 410 属性**（逻辑第 1–8 页，总览为第 4 页，第 8 页=同意与邀请；DEC-076 重生成，避障路由 11 条零穿框）。
- 模块划分详见 [architecture-page2-modules.png](docs/design/architecture-page2-modules.png)，AI 子系统详见 [AI 助手架构文档](docs/ai-assistant/AI_ASSISTANT_ARCHITECTURE.md)。

## 界面截图

| 筛查结果（可溯源） | AI 助手回答 |
| --- | --- |
| ![筛查结果](docs/interface-design/screenshots/v3/user-result.png) | ![AI 助手](docs/interface-design/screenshots/v3/assistant-answer.png) |

| 药品搜索 | 管理端总览 |
| --- | --- |
| ![药品搜索](docs/interface-design/screenshots/v3/user-search.png) | ![管理端总览](docs/interface-design/screenshots/v3/admin-overview.png) |

更多截图见 [docs/interface-design/screenshots/v3/](docs/interface-design/screenshots/v3/)。

## 目录结构

```text
.
├── backend/                  # Spring Boot 后端（27 个 Controller，0.11.5）
├── frontend/                 # Vue 3 前端（用户端 10 业务视图 + 法务页 /legal/* + 管理端 6 页面）
├── deploy/                   # 生产部署：compose、迁移、种子数据、运维脚本
├── docs/
│   ├── design/               # 数据库 DDL、ER 图、架构图、UML、接口契约
│   ├── deployment/           # 部署指南 / 清单 / 验收 / 服务器运维
│   ├── testing/              # 测试报告（单测 / E2E / k6 压测 / 浸泡 / 回归）
│   ├── ai-assistant/         # AI 子系统设计与评测（RAG / Agent / CRAG）
│   ├── career/               # 简历描述、面试问答、技术面试 100 问
│   └── project-management/   # 概览 / 进度 / 日志 / 上下文 / 计划 / BUG 跟踪
├── scripts/                  # 数据富化、评测、压测、验收脚本
├── 选题.txt                        # 项目前期调研资料（需求与范围说明）
├── 个人竞品分析与功能需求报告.pdf    # 项目前期调研资料（竞品分析）
├── 可行性分析报告.pdf               # 项目前期调研资料（可行性分析）
└── 数据库设计说明书.pdf             # 项目前期调研资料（数据库设计）
```

## 快速开始（本地开发）

环境要求：JDK 17、Maven 3.9+、Node.js 18+、MySQL 8.0。

### 1. 初始化数据库（40 张表 + 正式知识数据）

```bash
mysql -u root -p < docs/design/schema.sql                 # 基线 20 张表
for f in deploy/migrations/V*.sql; do                     # V002–V011 建表迁移 + V012 零命中状态回填
  mysql -u root -p allergy_llm < "$f"
done
gunzip < deploy/seed/knowledge_data.sql.gz | mysql -u root -p allergy_llm   # 知识种子数据（不含用户数据）
```

> 存量库升级须**手动执行新迁移**：V011（新增 `user_consent`、`family_invitation` 两表）与 V012（零命中状态回填 `NO_KNOWN_MATCH`）；`02-migrations.sh` 仅空库首次初始化自动执行。

### 2. 启动后端

```bash
cd backend
# 必填环境变量：DB_PASSWORD、JWT_SECRET（至少 32 字符）
# 可选（AI 功能）：LLM_API_KEY（DeepSeek）、AI_EMBEDDING_API_KEY（SiliconFlow）、WEB_SEARCH_API_KEY（博查）
mvn clean package
java -jar target/allergy-platform-0.11.5.jar
```

- 接口文档：`http://localhost:8080/swagger-ui.html`
- 健康检查：`GET http://localhost:8080/actuator/health`
- 未配置 LLM Key 时规则筛查等核心功能可用，AI 问答按降级策略提示。

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173，/api 自动代理到 127.0.0.1:8080
```

生产构建（子路径部署时）：`VITE_BASE=/yaoanjian/ npm run build`。

### 4. 运行测试

```bash
cd backend  && mvn test          # 后端单测全量通过（DEC-076 总数见回归报告）
cd frontend && npm run test      # vitest 98 个（16 文件）
cd frontend && npm run test:e2e  # Playwright E2E 20 个（含同意断言；2026-12-18 本地隔离栈复跑 20/20 通过，见回归报告；需先起隔离测试栈，见 scripts/teststack/）
```

## 生产部署

生产形态为云服务器 Docker Compose（MySQL + 后端 + Nginx 三容器），完整流程见 **[部署指南](docs/deployment/DEPLOYMENT_GUIDE.md)**：

1. 本地构建：`mvn clean package` + `VITE_BASE=/yaoanjian/ npm run build`，经 `deploy/local/upload.ps1` 上传产物。
2. 服务器配置 `deploy/.env`（参考 [.env.example](deploy/.env.example)，密钥 `openssl rand` 生成，权限 600；**须配置 `BACKUP_PASSPHRASE`，未配置时 backup.sh 拒绝备份**）。
3. 存量库手动执行新迁移（当前为 V011）；宿主 nginx 按部署指南接入 301 跳转与 `security-headers.conf` snippet。
4. `./deploy/scripts/deploy.sh up`：自动预备份 → 构建镜像 → 滚动启动；`deploy.sh rollback <version>` 一键回滚。
5. 首次部署后执行 RAG reindex 与 [部署清单](docs/deployment/DEPLOYMENT_CHECKLIST.md) 验收；每日 3:30 自动备份（`backup.sh` gzip 后 AES-256-CBC 加密，仅存 `.sql.gz.enc`；`restore.sh` 支持解密与旧 `.gz` 兼容）。

## 质量与测试证据

| 项目 | 结果 | 报告 |
| --- | --- | --- |
| 后端单测 | DEC-069 基线 337/337；DEC-076 **356/356** | [DEC-069 质量回归](docs/testing/regression-2026-12-10-dec069-quality.md)、[DEC-076 回归](docs/testing/regression-2026-12-18-dec076.md) |
| 前端单测 / E2E | vitest 98/98（16 文件）；Playwright 20 个（含同意断言，2026-12-18 本地隔离栈复跑 20/20 通过，见回归报告） | [E2E 回归](docs/testing/E2E_REGRESSION_20261208.md) |
| k6 高并发压测 | 100 VU 阶梯，23539 请求 0 失败，断言 100% | [压测报告](docs/testing/LOADTEST_STRESS_20261208.md) |
| 60 分钟浸泡 | 1551 请求 0 失败，RSS 无泄漏趋势 | [浸泡报告](docs/testing/LOADTEST_SOAK_20261208.md) |
| RAG 消融评测 | 150 条金标 × BM25 / 向量 / 混合 9 组矩阵 | [RAG 评测 V3](docs/ai-assistant/AI_RAG_EVALUATION_V3.md) |
| 忠实度评测 | 36/36 通过，hardFail 0（DEC-069 run2；F-03 改阴性用例待复跑） | 同上 §7/§8.4 |
| 生产验收 | 公网冒烟 21/21 + 管理端 10/10（DEC-070 版本；DEC-076 待部署后验收） | [部署验收](docs/deployment/DEPLOYMENT_ACCEPTANCE.md) |

## 文档入口

- 文档总索引：[DOCUMENT_INDEX.md](docs/DOCUMENT_INDEX.md)
- 学习指南（源码对照）：[LEARNING_GUIDE.md](docs/LEARNING_GUIDE.md)
- 项目总体认知：[PROJECT_OVERVIEW.md](docs/project-management/PROJECT_OVERVIEW.md)
- 进度与验收：[PROJECT_PROGRESS.md](docs/project-management/PROJECT_PROGRESS.md)
- 问题与决策记录：[DEVELOPMENT_LOG.md](docs/project-management/DEVELOPMENT_LOG.md)
- 当前断点与交接：[CURRENT_CONTEXT.md](docs/project-management/CURRENT_CONTEXT.md)
- 部署指南：[DEPLOYMENT_GUIDE.md](docs/deployment/DEPLOYMENT_GUIDE.md)
- 法务正文（用户协议 / 隐私政策 / 敏感信息处理规则）：[frontend/src/legal/](frontend/src/legal/)（线上 `/legal/*` 免登录可读）
- DEC-076 外部评审整改回归报告：[regression-2026-12-18-dec076.md](docs/testing/regression-2026-12-18-dec076.md)
- 面试问答 / 项目深挖：[docs/career/](docs/career/)（含 [技术难点与解决路径](docs/career/TECHNICAL_CHALLENGES.md)）

## 安全约定

- 仓库不保存任何密码、Token、API Key；`.env`、证书、日志、构建产物均不提交。
- 生产环境关闭 Swagger / api-docs；MySQL 不暴露公网；Nginx 容器仅绑定回环地址；安全响应头经 `security-headers.conf` snippet 在 server 与自带 `add_header` 的 location 显式 include（DEC-076）。
- JWT 密钥缺失或过短时后端拒绝启动；登录 JWT 带 `typ=access`，其他 typ 一律拒绝；家属邀请为不透明随机 token（库内仅存 SHA-256 哈希，一次性、可撤销、7–28 天过期）。
- LLM 请求不携带身份信息，也不外发过敏反应描述/备注原文；AI 对话与工具调用全量审计（保留 90 天）。
- 健康写操作强校验数据主体有效同意（40302）；支持本人数据导出与注销即删；接口限流与登录失败锁定（15 分钟内失败 5 次，错误码 42901）。
- 备份 gzip 后 AES-256-CBC（pbkdf2，200000 轮）加密，口令仅服务器 `.env`；已知限制：备份同盘无异地、限流为进程内单实例口径、自签名证书下不启用 HSTS（待域名 + 可信 CA）。