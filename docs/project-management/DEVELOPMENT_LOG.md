# 开发问题与经验记录

> 用途：长期维护的踩坑记录与经验知识库，供后续 Agent 检索复用
> 记录原则：只记录真实发生的问题；未确认的原因不得写成结论；修复经过验证的标注"已验证"
> **记录门槛**：只记录需要多次尝试才修复、或排查耗时较长（约 30 分钟以上）、或容易重复踩的问题。一次定位、一次修复的小失误不记录，避免日志噪音。
> 当前状态：已进入编码阶段；已记录初始化期资料问题（ISSUE-001~003）、前端主题化与响应式验收问题（ISSUE-004~005）、本地 Java 命令异常（ISSUE-006）、BLISTER 状态映射与移动端截图误判（ISSUE-007~008），以及 Evidence Ledger、AI 边注、Calm Care 与 BLISTER 视觉决策（DEC-005~008）

## 记录模板（后续新增问题请复制此结构）

```markdown
### ISSUE-XXX：问题名称

- **出现阶段**：
- **问题现象**：
- **错误原因**：
- **错误做法**：
- **正确修复方法**：
- **验证方式**：
- **经验总结**：
- **状态**：已验证 / 未验证 / 未解决
- **关键词**：
```

## ISSUE-001：中文 PDF 的截图页无法提取文字

- **出现阶段**：项目资料审查（初始化）
- **问题现象**：使用 PyMuPDF 提取 `个人竞品分析与功能需求报告.pdf`，正文 6 页文字完整，但第 7-19 页提取结果为空。
- **错误原因**：这 13 页为竞品界面截图图像，页面不含文字层，文本提取器无法识别像素内容。
- **错误做法**：直接依据提取结果判断"文档只有 6 页内容"或"后 13 页为空页"。
- **正确修复方法**：区分"文字页"与"图像页"；对图像页渲染为 PNG 后人工核读（本次以同样方式渲染 `数据库设计说明书.pdf` 第 2 页总体 E-R 图，核对出 20 张表）。
- **验证方式**：提取结果中 `PAGE 7` 之后仅有页标记、无正文；渲染同页得到可辨认的界面截图。
- **经验总结**：处理中文课程报告类 PDF 时，先看每页字符数再决定是否需要图像核读；不要用文本提取结果推断文档厚度与内容完整性。
- **状态**：已验证
- **关键词**：PDF、PyMuPDF、文本层、截图页、ER 图渲染

## ISSUE-002：项目概览文档存在两份，路径与文档体系不一致

- **出现阶段**：项目管理体系初始化
- **问题现象**：工作区根目录存在上一轮生成的 `PROJECT_OVERVIEW.md`，而本次体系要求四份管理文档位于 `docs/project-management/`，两处并存会导致 Agent 读到过期版本。
- **错误原因**：文档生成早于文档体系约定，未规划统一目录。
- **错误做法**：直接在新目录再生成一份，或在旧文件上追加，形成双副本。
- **正确修复方法**：先检查旧文件内容，将有效信息整合进 `docs/project-management/PROJECT_OVERVIEW.md`，更新选题相关结论后，删除根目录旧副本，确保全项目只有一份概览。
- **验证方式**：`Get-ChildItem -Recurse` 确认根目录无 `PROJECT_OVERVIEW.md`，仅 `docs/project-management/` 下存在一份。
- **经验总结**：项目文档必须单点存放；路径约定写入 `CURRENT_CONTEXT.md` 的接力说明，避免后续 Agent 在根目录另建。
- **状态**：已验证
- **关键词**：文档体系、重复副本、目录约定、PROJECT_OVERVIEW

## ISSUE-003：选题文件为空导致阶段进度误判

- **出现阶段**：项目资料审查（初始化）
- **问题现象**：2026-11-25 首次扫描时 `选题.txt` 为 0 字节，与"选题及总体方案已完成"的说明不符，第一阶段只能判为"部分完成"。
- **错误原因**：资料尚未写入工作区，属于资料缺失，而非内容错误。
- **错误做法**：依据"任务说明称已完成"直接把阶段一标为已完成；或凭描述补写选题内容。
- **正确修复方法**：按实际文件大小与内容判定，标注"资料缺失、待补"；用户补充后重新读取全文，再更新资料清单、冲突记录（D1 标记已解决）与阶段状态。
- **验证方式**：重读文件得到 1,180 字节有效内容，包含背景、双端范围、核心流程、AI 建议与预期成果。
- **经验总结**：进度判定以工作区实际文件为准，不以口头说明为准；资料补充后需同步修正三处：概览资料清单、冲突记录、进度阶段表。
- **状态**：已验证
- **关键词**：选题.txt、资料缺失、进度误判、阶段一

## 设计决策记录（与踩坑区分，便于追溯）

### DEC-004：DDL 验证使用隔离的临时 MySQL 实例（2026-11-25）

- **背景**：本机 MySQL 8.0.34 服务运行中但 root 密码未知，不能确认或改动既有实例。
- **决策**：在 `%TEMP%` 初始化独立 datadir、以 3307 端口启动临时 mysqld，执行 `schema.sql` 与 `sample_data.sql`，验证后关闭并删除临时目录。
- **验证**：建表与样例数据均退出码 0；20 张表、38 个外键；样例筛查链路与中文数据查询正常。
- **影响**：正式开发仍需用户提供数据库账号，经环境变量注入。

### DEC-003：凭证改用 Windows 凭据管理器，无需明文或自建密文（2026-11-25）

- **背景**：自建 DPAPI 脚本方案未落地（密文文件不存在），实际认证已由 Git Credential Manager 完成录入。
- **决策**：以 `credential.helper=manager` + Windows 凭据管理器为唯一凭证方案；`store-git-cred.ps1` 与 `.secure` 目录改为备用，不启用；不使用明文。
- **验证**：`git credential fill` 返回凭证，`GET /api/v1/user` 返回 200 且登录名匹配。
- **状态**：已验证

### DEC-002：仓库重建后更新地址与凭证脚本（2026-11-25）

- **背景**：旧仓库地址中仓库名为占位连字符；用户重建仓库为 `AllergyLLM.git`。
- **决策**：以新地址为准，旧地址作废；凭证录入脚本的默认 URL 同步更新；文档只记录地址，不记录账号密码。
- **验证**：`git ls-remote` 匿名读取成功、返回空引用列表，确认仓库存在且为空。
- **状态**：已验证

### DEC-001：冲突以选题为准（2026-11-25，用户确认）

- **背景**：D8 AI 建议范围、D9 家属绑定的版本归属在选题与前序文档间不一致。
- **决策**：以 `选题.txt` 为准。AI 输出辅助解释、替代药物方向（信息性）、就医提醒、应急处理建议；家属账号绑定纳入平台范围。不回溯修改既有 PDF 资料。
- **实施方式**：在开发计划中修正——新增 P4b（家属绑定），P5 验收标准扩展为三类建议且强制非诊断声明、不输出个体化处方。
- **影响范围**：`PROJECT_OVERVIEW.md` 4.2/5.1/10.3/12.1、`PROJECT_PROGRESS.md` 第 5-7 节、`CURRENT_CONTEXT.md` C/E/F 节。
- **状态**：已记录，待相应功能开发时验证

## ISSUE-004：图标内联色值阻断主题换色

- **出现阶段**：Evidence Ledger 前端落地
- **问题现象**：`icons.js` 中大量 SVG 直接写死 `fill="#0F7B84"`、`#556A76`、`#C9A6A3` 等旧主题色；仅替换 CSS Token 时图标仍是旧青蓝色，页面上出现与纸墨体系冲突的色块。
- **错误原因**：图标是内联 SVG，颜色写在 `fill` 呈现属性上，类名与父级 `color` 无法直接覆盖。
- **错误做法**：逐个修改 `icons.js` 字面色值，容易漏改，且风险色图标会失去语义色。
- **正确修复方法**：在全局样式用 CSS 规则覆盖 SVG 呈现属性——`.ic svg [fill]:not([fill="none"]) { fill: currentColor }`、`.ic svg [stroke]:not([stroke="none"]) { stroke: currentColor }`，由父级 `color` 决定颜色；多色图标（头像、旧 Logo、清除圆点）停止使用，改为 CSS 形状或纯文字标。
- **验证方式**：1440 / 1024 / 390 三档浏览器检查导航、按钮、印章、风险图形与抽屉图标，颜色全部随语义 Token 变化。
- **经验总结**：图标资产若写死颜色，应优先在渲染层做 `currentColor` 归一，而不是批量改源文件；保留 `fill="none"` 以免破坏线稿。
- **状态**：已验证
- **关键词**：内联 SVG、fill 属性、currentColor、图标主题化

## ISSUE-005：headless 截图窗口尺寸与设备模拟不一致，误判移动端溢出

- **出现阶段**：三档视觉验收
- **问题现象**：使用 Chrome `--window-size=390,844` 截图时，登录表单右侧被裁切，看似 390px 溢出；改用 DevTools 协议 `Emulation.setDeviceMetricsOverride` 后，`scrollWidth === clientWidth`，表单完整。
- **错误原因**：旧 headless 窗口尺寸不等于 CSS 布局视口（受窗口边框、缩放与设备像素比影响），截图画布与布局视口不一致。
- **错误做法**：依据命令行截图直接判定移动端布局失败并修改 CSS。
- **正确修复方法**：用 CDP `Emulation.setDeviceMetricsOverride` 设置视口，读取 `document.documentElement.scrollWidth/clientWidth` 作为溢出判据，再截图。
- **验证方式**：1440 / 1024 / 390 三档、7 个路由 + 同意页 + 抽屉全部 `overflow = 0`。
- **经验总结**：响应式验收必须以布局视口测量为准，不以窗口截图为准；截图前先校验 `scrollWidth`。
- **状态**：已验证
- **关键词**：Chrome headless、设备模拟、scrollWidth、响应式验收

## 设计决策记录（补充）

### DEC-005：采用 Evidence Ledger「药历卷宗」作为统一视觉方向（2026-11-26）

- **背景**：旧版前端存在模板化 Dashboard、16px 圆角白卡、彩虹风险条、页面雷同、字体与间距无层次等问题；Clinical Editorial 方向仍停留在“换皮”。
- **决策**：选择 Evidence Ledger：以纸、墨、章、尺、线为母题；档案=卷宗、查药=柜台、候选=货架、结果=报告、记录=台账；风险只用四档纯色标尺与四重编码，不使用彩虹渐变；纸页 2px 圆角、无阴影，浮层才允许阴影。
- **实施**：新增 `tokens.css` / `ledger.css`；重写 7 个用户端路由与外壳；结果页采用墨色报告抬头 + 判定印章 + 账线证据表 + AI 边注；删除旧 `v12.css` / `app.css`。
- **影响**：后续新页面必须复用该 Token 与容器语法，禁止回到白色圆角卡片；管理端与 AI 页面接入时沿用同一体系。
- **验证**：设计文档、Moodboard、三档浏览器验收与构建均通过。
- **状态**：已验证

### DEC-006：AI 未接入期间不生成任何“演示性”解释（2026-11-26）

- **背景**：结果页需要 AI 辅助解释，但模型服务与合规方案尚未确定。
- **决策**：AI 边注固定显示「AI 解释 · 不参与判定 / 本期未接入」，只说明规则引擎事实，不输出伪造解释；接入 P5 后再替换为真实内容，并强制非诊断声明。
- **影响**：页面可信度优先于“填满界面”；P5 接入时需保留该位置的视觉语义与免责声明。
- **验证**：结果页在高风险、未完成两态下均如实展示未接入状态。
- **状态**：已验证

### DEC-007：按用户指定 CAREBridge 参考升级为 Calm Care 视觉（2026-11-29）

- **背景**：用户要求借鉴 `alizahh-7/health-compass-ai` 重新修改当前 UI；此前 DEC-005 的 Evidence Ledger 属历史方向，不再作为当前界面外观约束。
- **决策**：仅迁移青 / 蓝 / 白柔和渐变、玻璃拟态、圆角、轻阴影与留白；保留 Vue 3 + Vite + Element Plus、Spring Boot、MySQL、JWT、路由、API 和风险语义，不引入 React、Tailwind、Supabase。
- **实施**：以 `tokens.css` 统一品牌、字体、圆角、阴影与报告渐变；逐页调整登录、档案、查药、候选、报告、记录、同意页，保留候选索引、记录台账和报告证据表的不同构图；高 / 中 / 低 / 未完成仍使用独立语义色，紧急提示使用高对比红色。
- **验证**：最终 `npm run build` 通过；隔离 MySQL + 真实后端 API 下，实际 UI 完成搜索、候选筛选、发起筛查与工具抽屉操作；1440 / 390 共 14 个页面状态无横向溢出、无控制台错误。截图发现查药主标题孤字换行后，调整双栏比例和移动字号并复验通过。
- **状态**：已验证

## ISSUE-006：默认 Java 命令异常导致隔离后端无法启动

- **出现阶段**：Calm Care UI 的真实接口与浏览器验证。
- **问题现象**：后端进程退出码 `-1073740791` 且无启动日志；单独执行默认 `java -version` 也以相同退出码失败。
- **错误原因**：默认命令指向 `C:\Program Files\Common Files\Oracle\Java\javapath\java.exe`，该运行时本身无法执行版本查询；具体损坏原因未确认，不能归责于项目 Jar。
- **错误做法**：在未检查 Java 运行时前重复启动后端，或修改项目代码 / 数据库配置掩盖环境问题。
- **正确修复方法**：检查本机已安装 JDK，显式使用 `C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe`；该运行时 `java -version` 正常，再以隔离 MySQL 启动原 Jar。未修改全局 `JAVA_HOME` 或项目配置。
- **验证方式**：Java 17 启动后 `/v3/api-docs` 返回 HTTP 200，真实注册、登录、档案、药品搜索与筛查接口均用于本轮 UI 验证。
- **经验总结**：后端无日志且进程立即退出时，先独立验证 `java -version`，再排查 Jar；优先使用项目要求的显式 Java 17，不擅自改全局环境。
- **状态**：已验证
- **关键词**：Java 17、javapath、进程退出、隔离 MySQL、后端启动

### DEC-008：系统更名「药安鉴」并采用 BLISTER 药板视觉（2026-11-29）

- **背景**：用户确定新名称「药安鉴」，并提供 `BLISTER-HANDOFF.md` 与 `yaoancha-blister.html` 作为唯一视觉标准，要求重做前端并同步计划书。
- **决策**：整体替换 Calm Care 令牌为 BLISTER：骨白纸 + 4px 网点、哑光铝箔药板、处方红、最大 5px 圆角、1px/2px 墨线；删除玻璃拟态、彩色渐变、大投影。不改业务逻辑、API、路由、store、JWT 与判定规则。
- **药板编码**：药片大小=成分地位（有效 58% / 辅料 42%）；颜色/纹理=命中状态；辅料整组缺失渲染整行 `.gapcell`；未命中/不可判定不得写成「安全」。
- **实施**：重写 `tokens.css` / `ledger.css`；新增 `BlisterBoard.vue`；重排登录、同意、档案、查药、候选、结果、记录七页与外壳；结果页改为左药板右结论，移除 `RiskGauge` 使用但保留文件；品牌与 `index.html` 更名。
- **影响**：后续新页面必须复用 BLISTER 令牌与药板编码，不得回退到圆角卡片或渐变；设计依据记录在 `docs/design/design-system.md`，计划书见 `DEVELOPMENT_PLAN.md` 第 7 节。
- **验证**：`npm run build` 通过；真实 API 验证命中（阿莫西林 → 青霉素类，MATCHED/HIGH）与未命中（MATCHED/UNKNOWN）两类样本；1440 与 430 真宽截图无横向溢出。
- **状态**：已验证

## ISSUE-007：MATCHED/UNKNOWN 被统一映射为 gray，误触发「未完成」界面

- **出现阶段**：BLISTER 结果页数据映射。
- **问题现象**：`riskMeta` 对 `MATCHED + UNKNOWN` 返回 `tone='gray'`，结果页灰色分支（未完成原因、候选药品、`INCOMPLETE` 印章文案）与「未完成 ≠ 安全」提示会被错误渲染；实际这是「已比对但未命中任何规则」。
- **错误原因**：把「未命中」和「数据不足」共用了一个 tone，模板只按 tone 判断，未区分 `matchStatus === 'MATCHED'`。
- **错误做法**：仅修改印章文案，不修分支条件，导致同一页面同时出现「未命中」和「未完成」两套结论。
- **正确修复方法**：新增 `isNoHit`（MATCHED + UNKNOWN）与 `isIncomplete`（tone gray 且非 no-hit）两个计算属性；灰色区块、`INCOMPLETE`、`actionText`、`verdictHits`、比对动画入口全部改用 `isIncomplete`；未命中单独显示「未命中」印章与「未命中 ≠ 安全」文案。
- **验证方式**：真实筛查 #11（MATCHED/UNKNOWN）与 #12（MATCHED/HIGH）分别渲染，未命中页面不再出现「未完成比对的原因」。
- **经验总结**：状态枚举复用时，模板分支必须基于业务状态而非单一颜色 tone；「未命中」与「数据不足」在文案、颜色和后续动作上都不同。
- **状态**：已验证
- **关键词**：MATCHED、UNKNOWN、riskMeta、灰色分支、未命中 ≠ 安全

## ISSUE-008：Headless Edge 的 430px 截图被误判为横向溢出

- **出现阶段**：BLISTER 移动端截图核查。
- **问题现象**：`--window-size=430,1600` 截图右侧内容被裁切（档案卡计数、结论印章、按钮），初看像页面横向溢出。
- **错误原因**：Windows 版 Chromium headless 存在最小窗口宽度（实测 `window.innerWidth=504`），截图画布仍为 430，等于截取了 504 宽布局的左侧 430px，裁切发生在截图工具而非 CSS。
- **错误做法**：直接根据截图误判为响应式溢出并修改网格/宽度，可能破坏正常布局。
- **正确修复方法**：用同源 iframe 固定 430px 宽加载页面，读取 `iframe.contentWindow.innerWidth` 与 `document.documentElement.scrollWidth`；实测两者均为 430，确认无溢出。以此方式复核移动端版式。
- **验证方式**：`innerWidth=430 scrollWidth=430`；iframe 截图显示页头、档案卡、药板、印章与底部标签栏均完整。
- **经验总结**：headless 截图宽度小于 500 时先验证真实 viewport；移动端溢出应以 `scrollWidth` 与元素 `getBoundingClientRect` 为准，不靠裁切截图判断。
- **状态**：已验证
- **关键词**：headless、Edge、最小窗口、430px、scrollWidth、iframe

## 待记录（编码阶段启动后补充）

以下类别尚无真实案例，出现后按模板记录，不要预填虚构内容：

环境配置、依赖安装、Vue 响应式与组件、Java 编译、Spring Boot 配置、MyBatis-Plus 映射、MySQL SQL、前后端字段不一致、JSON 序列化、跨域、认证与越权、AI API 异常、大模型返回格式、Git 操作、Docker 部署。

## 阶段问题汇总要求

每个阶段结束前，必须把该阶段聊天记录、终端报错与调试过程中确认的问题整理进本文件；未确认原因的问题标记"未解决"，不得写成结论。同类问题归并到已有条目下补充，避免重复堆积。

### DEC-009：药品补全采用合规逐药检索、只填空值与字段级溯源（2026-11-30）

- **背景**：需要补全 100 种本地药品的英文名、用法用量等字段，并核验 NMPA 数据查询页是否可直接采集。
- **实测限制**：`datasearch.nmpa.gov.cn` 直接 HTTP 请求返回 412 JavaScript 安全挑战；自动化浏览器返回 400 空白页。百度结果页直抓跳转安全验证码。未尝试绕过验证或反爬机制。
- **决策**：改用搜索接口定位公开监管页面、厂家说明书和公开医药数据库，按药名、剂型、规格逐条核对；只写空字段，保留既有 openFDA 文本与 DailyMed 图片。来源 URL 写入 `knowledge_source`，字段名写入 `drug_source.source_item_ref`。
- **安全边界**：无法统一具体制剂和个体化剂量的胰岛素不补用法用量；无可靠英文名的 5 种中成药不以拼音或模型翻译冒充英文名；禁忌、不良反应不做无依据批量补全。
- **验证**：26 种药写入成功并关联 33 条来源；100 种药英文名/用法用量/适应症覆盖为 95/99/92。最新后端包在 8081 抽查中文说明书、既有 openFDA 内容和图片均正确；8080 的 IDEA 旧进程需重启。
- **状态**：已验证（数据源访问与本地补全）；IDEA 8080 页面展示待重启后复核。

### DEC-010：安全字段批量补全的剂型严格匹配与拒绝策略（2026-11-30）

- **背景**：截图显示药品详情页的用法用量、适应症、禁忌、不良反应、贮藏、说明书来源均为空；数据库实测禁忌/不良反应为 0 条，且旧后端仍返回空 DTO。
- **问题一**：初版 openFDA 匹配只要求通用名相同，导致“阿莫西林片剂说明书”被匹配给胶囊、口服混悬液说明书被匹配给片剂，命中 72 种但内容错配。
- **修正**：改为三重校验——通用名归一化后完全相等；剂型必须与说明书的 `dosage_forms_and_strengths` 一致；缓释/肠溶/分散片要求释放特征关键词匹配。另发现英文说明常用 “capsule shaped tablets” 描述片剂外观，已在判定前剔除该短语。无剂型声明的候选一律排除，宁可留空。最终 openFDA 命中降为 34 种、78 个字段，全部人工抽检通过。
- **问题二**：部分药品在公开说明书里写“尚不明确”，若当作缺失留空会误导为“尚未检索”。处理：按原文录入“尚不明确”，并保留来源。
- **问题三**：单条说明书章节可能超过 DTO 现有长度，静默截断会让禁忌/不良反应半句话结束。处理：截断时追加“（内容截断，完整章节见来源）”，并在页面列出真实来源供追溯。
- **数据结果**：`99/99/99/99/99/99`（英文名/用法/适应症/禁忌/不良反应/贮藏，n=100）。唯一按原因留空的是胰岛素注射液：优泌林 300U:3ml 同时对应常规型、NPH、70/30 三种制剂，禁忌与剂量不可互换，因此不写。
- **验证**：中文与 openFDA 两批 SQL 均在事务中执行，`IF(空值,…,原值)` 保证不覆盖；8081 最新 Jar 抽样 9 种药接口返回值与来源均正确；前端 `npm run build` 通过。
- **状态**：已验证（数据库与接口）；IDEA 8080 页面展示待用户重启后复核。

### DEC-011：用药记录与反应日志接口落地中的两个真实缺陷（2026-12-01）

- **背景**：按需求补齐 F08「用药记录 / 过敏反应日志」，复用 `medication_record` 与 `adverse_reaction` 两张已建表，新增 `/api/profiles/{profileId}/medications`、`/api/profiles/{profileId}/reactions` 两组接口与记录页录入抽屉。
- **问题一（真实 500）**：新增反应日志时后端返回 `50001 系统内部错误`，日志为 `Field 'profile_id' doesn't have a default value`。原因是 `MedicationService.applyReaction` 只设置了药品、症状等字段，漏设 `profileId`。
- **定位方式**：8082 实例真实接口冒烟 + 后端日志堆栈；SQL 打印显示 INSERT 列清单里没有 `profile_id`。
- **修复**：在 `applyReaction` 中显式 `reaction.setProfileId(profileId)`，并补充单测断言 `saved.getProfileId()==10L`，避免回归。
- **问题二（单测环境）**：删除用药记录前解除反应日志关联使用 `Wrappers.lambdaUpdate()`，纯 Mockito 单测无 MyBatis 表元数据，抛 `can not find lambda cache for this entity`。
- **修复**：该处改用显式列名 `UpdateWrapper.eq("medication_id", id).set("medication_id", null)`；列表查询仍保留 Lambda 写法（运行期有表元数据）。
- **验证**：`mvn -q test` 全部通过（新增 8 个用药/反应单测，合计 25 个）；8082 真实接口冒烟通过：新增用药 → 列表 → 新增反应（自动带出药名）→ 更新状态 → 非法严重程度 400 → 越权档案 404 → 删除用药后反应日志保留且 `medicationId` 置空 → 清理后用药记录为 0；前端 `npm run build` 通过。
- **状态**：已验证（接口与构建）；前端页面浏览器验收待执行。
- **关键词**：medication_record、adverse_reaction、profile_id、MyBatis-Plus、lambda cache、越权校验

### DEC-012：家属绑定采用无状态 JWT 邀请码，复用 profile_access（2026-12-01）

- **背景**：P4b 需要"档案所有者邀请家属共享档案"，但不能修改已定稿的 20 表结构，也没有 `family_invitation` 表。
- **决策**：
  1. 邀请码用与登录令牌相同的 `JwtUtil` 密钥签 HS256 JWT，subject 为邀请人 userId，claims 含 `profileId`、`permission`、`exp`；默认 7 天、最长 28 天，不落库。
  2. 接受邀请时按 `(profile_id, user_id)` 唯一键做幂等写入：已有记录则恢复 `access_status=1` 并更新权限，避免重复绑定。
  3. 撤销/退出共享采用软删除（`access_status=0`），保留审计痕迹；成员列表对所有者返回 OWNER 虚拟行 + 全部授权记录，对被授权家属只返回自己一条。
  4. 权限枚举以数据库为准：`VIEW`（只读）/ `EDIT`（可编辑）；此前文档中的 `READ` 是错误写法。
- **实现位置**：`backend/src/main/java/com/hnucm/allergy/family/`；`ProfileService.requireOwner` 提升为 `public`，`JwtUtil` 增加 `key()` 访问器。
- **验证**：12 条单测 + 8083 真实接口 11 条链路冒烟通过；前端 `npm run build` 通过；浏览器验收尚未执行（BUG-001）。
- **状态**：已验证（接口）；前端页面待浏览器验收。

### DEC-013：AI 辅助建议采用"模板优先降级 + 可选外部模型"，不伪造模型输出（2026-12-01）

- **背景**：P5 要求结果页提供解释、替代药物方向、就医提醒、应急处理建议，并支持超时/断网降级与调用留痕；项目未提供模型 API Key，也不允许把过敏史发送到未确认的第三方。
- **决策**：
  1. 定义 `AiAdviceProvider` 抽象；`OpenAiCompatibleProvider` 仅在配置 `AI_API_KEY` 时可用，`TemplateAdviceProvider` 始终可用并作为默认/降级提供方。
  2. 外部调用失败（超时、HTTP 非 2xx、返回非 JSON）时自动改用模板内容，落库 `request_status=FAILED` 并记录 `error_message`，同时把实际内容来源如实写为 `TEMPLATE`，不把模板内容冒充模型输出。
  3. 发送给模型的内容只含药品名、匹配状态、风险等级、命中成分与过敏原，不含姓名、手机号、档案名；落库的 `input_summary` 同样脱敏并截断至 1000 字符。
  4. 固定提示词版本 `v1`，强制输出四段 JSON；前端展示免责声明与来源，规则结论始终来自规则引擎。
- **实现位置**：`backend/src/main/java/com/hnucm/allergy/ai/`；`application.yml` 的 `app.ai.*`；前端 `ResultView.vue` 与 `api/index.js`。
- **遇到的问题**：单测中 `verify(adviceMapper, never()).insert(any())` 因 MyBatis-Plus `BaseMapper` 同时存在 `insert(T)` 与 `insert(Collection<T>)` 产生重载歧义，编译失败；改为 `insert(any(AiAdviceRecord.class))` 后通过。
- **验证**：8 条 AI 单测、`mvn test` 45/45、8083 真实接口冒烟（命中/未命中/跨用户 403）、前端构建通过；外部模型真实调用未验证（无 Key）。
- **状态**：已验证（模板链路与降级单测）；外部模型与页面浏览器验收待执行。

### DEC-014：按用户要求改为"阶段自动推进 + 残余问题集中登记"（2026-12-01）

- **背景**：用户明确后续阶段不再逐阶段人工审核，要求自动执行下一阶段，并将每阶段残余问题暂存在一个 bug 文档。
- **决策**：建立 `docs/project-management/BUG_TRACKER.md`，登记非阻塞残余问题（待验证/待处理/未开始/已知限制），阶段完成后增量更新；阻塞核心链路的问题仍在当前阶段解决，不进入 bug 文档规避。
- **影响**：`DEVELOPMENT_PLAN.md` 第 5 节原"暂停等待用户验收"的流程，对本项目后续阶段改为自动推进并记录残余问题；Git 合并、推送、部署等对外副作用仍需用户确认。
- **状态**：已执行。

### DEC-015：管理端落地采用"五组接口 + 五页面 + 全量审计"，并修正测试与清理方式（2026-12-01）

- **背景**：阶段 6 要求管理员完成「新增药品 → 关联成分 → 审核规则 → 用户端生效」闭环，并验证越权拒绝与统计口径一致；`/api/admin/**` 已在 SecurityConfig 中限定 `hasRole("ADMIN")`。
- **实现**：
  1. 后端新增 `com.hnucm.allergy.admin`：`AdminUserService`、`AdminKnowledgeService`、`AdminStatsService` 与 5 个 Controller，覆盖用户分页/启停、药品分页/新增/编辑、药品-成分查询/关联/取消、成分与过敏原查询、规则分页/新建/审核、统计；新增 `KnowledgeAuditLog` 与 Mapper，写操作记录 before/after 快照、操作人、原因。
  2. 规则状态流转限定 `PENDING → APPROVED/REJECTED`，重复审核返回 400；驳回必须填写原因；规则引擎仍只读取 APPROVED。
  3. 用户启停增加保护：禁止停用当前登录账号；停用管理员前校验至少保留一个启用的 ADMIN。
  4. 前端新增 `/admin` 布局与概览、用户、药品、规则、基础数据 5 页，复用 BLISTER 纸页/台账/标签，使用自定义 `AdminDialog` 而非圆角弹窗；路由守卫同时校验 `meta.requiresAdmin` 与 `roleCode==='ADMIN'`，管理员登录后默认进入 `/admin/overview`。
- **问题一（测试上下文）**：`@WebMvcTest` 会加载主类上的 `@MapperScan`，导致 Mapper Bean 因缺少 `sqlSessionFactory` 启动失败。改用 `@ContextConfiguration(classes = {AdminStatsController, SecurityConfig, JwtAuthFilter, JwtUtil})` 显式限定上下文，匿名 401 / 普通用户 403 / 管理员 200 三条用例通过。
- **问题二（编译）**：MyBatis-Plus `BaseMapper` 同时存在 `insert(T)` 与 `insert(Collection<T>)`、`updateById(T)` 与 `updateById(Collection<T>)`，`any()` 产生重载歧义；改为 `any(SysUser.class)`、`any(IngredientAllergen.class)` 等具体类型后编译通过。
- **问题三（单测匹配）**：统计单测中 `selectCount(null)` 与 `selectCount(any())` 的桩相互覆盖，`any()` 会匹配 null。改为 `isNull()` 与 `any(Wrapper.class)` 区分后通过。
- **问题四（冒烟数据清理）**：8084 闭环验证产生药品 213、规则 4/5、筛查 19/20 与审计 2-7。级联 DELETE 被数据库安全策略拦截，采用非破坏性回退：规则 4/5 置 `REJECTED`、药品 213 置 `drug_status=0`、用户 10 角色恢复 `USER`；筛查与审计残留登记为 BUG-014，待用户确认后再物理清理。
- **已知限制**：停用账号不会使已签发 JWT 立即失效（JwtAuthFilter 不查库），登记为 BUG-013；基础数据页只读（BUG-016）。
- **验证**：18 条管理端单测，`mvn test` 63/63；`npm run build` 通过；8084 真实接口完成 403/401、审核前 MATCHED/UNKNOWN（matched=0）→ 审核后 MATCHED/HIGH（matched=1）、驳回、禁止停用自己等链路。
- **状态**：已验证（接口、单测与构建）；管理端页面浏览器验收待执行（BUG-012）。

### DEC-016：按 BUG_TRACKER 集中修复代码缺陷与联调阻塞（2026-12-01）

- **背景**：用户要求按 `BUG_TRACKER.md` 逐项修复。优先处理可复现的代码缺陷（BUG-011/013/016）与本地联调阻塞（BUG-007），再对 BUG-004/012 做浏览器验收。
- **修复**：
  1. BUG-011：`ScreeningService.create` 在 `drugId` 不存在或药品已停用时返回 404「药品不存在或已停用，请重新选择」，不再生成「药品#ID」占位名；新增 2 条单测。
  2. BUG-013：`JwtAuthFilter` 解析令牌后查询 `sys_user`，账号不存在或 `account_status != 1` 立即清除认证；授权角色取数据库当前 `role_code`，管理员调整角色无需重新登录；新增 `JwtAuthFilterTest` 3 条。
  3. BUG-016：新增 `POST/PUT /api/admin/ingredients` 与 `POST/PUT /api/admin/allergens`，含名称唯一、类型/类别枚举、状态校验与审计；基础数据页增加新增/编辑弹窗；新增 3 条单测。
  4. BUG-007：`CorsConfig` 改为 `allowedOriginPatterns` 允许 localhost 任意端口；`vite.config.js` 代理目标支持 `VITE_API_TARGET`。
- **问题一（端口占用）**：5173 已被一个旧的 Vite 开发服务器占用且代理指向旧后端 8080，导致首次浏览器验收所有管理接口 500/403。改为用 `VITE_API_TARGET=http://127.0.0.1:8084 npm run dev` 启动到 5174，并增加 CORS 白名单后通过；未终止用户原有的 5173 进程。
- **问题二（CORS）**：5174 不在原 CORS 白名单，登录预检返回 403。改为 localhost 任意端口模式后预检返回 200。
- **验证**：`mvn test` **71/71** 通过；`npm run build` 通过；5174 浏览器实测管理端 5 页数据正常、控制台无错误、无横向溢出；`/records` 实测新增、编辑剂量、删除 `SMOKE-MED-01` 全链路通过，记录已清理；用户 10 角色恢复 USER，8084/5174 进程已停止。
- **未解决**：BUG-001/003 家属双账号浏览器链路仍待验证；BUG-002/005/008/010/014/015 维持原状态（已知限制或后续阶段交付）。
- **状态**：已验证。

### DEC-017：设置管理员账号、清理测试数据并修复管理端「系统内部错误」（2026-12-01）

- **管理员**：将 `sys_user` 中 `admin` 的密码重置为 `123456`（BCrypt，cost 10），`role_code=ADMIN`、`account_status=1`。首次用 PowerShell 内联 SQL 时 `$` 被展开导致哈希损坏，改为 SQL 文件管道执行后修复；8080 实测登录成功。
- **系统内部错误**：根因是 8080 上没有运行最新后端（或旧进程缺少 `/api/admin/**`），5173 代理请求命中旧服务后由全局异常处理返回 500。启动最新后端到 8080 后，`/api/admin/stats` 直连与经 5173 代理均返回 200。
- **测试数据清理**：按依赖顺序删除 `profile_access(2)` → `user_profile(8)` → `sys_user(11,12)`；删除 BUG-014 的 `screening_detail/record 19,20`、`drug_ingredient(drug 213)`、`ingredient_allergen 4,5`、`drug 213`、相关审计日志；复核计数均为 0。
- **验证**：`admin/123456` 登录返回 ADMIN；8080 统计 users=12、drugs=130；5173 代理统计与用户分页均 200。
- **状态**：已验证；8080 后端与 5173 前端保持运行供用户访问。

### DEC-018：管理端概览引入 ECharts 饼图并扩展统计口径（2026-12-02）

- **需求**：让管理端数据统计更直观，使用 ECharts 饼图展示。
- **实现**：
  1. 后端 `AdminStatsView` 增加 `rejectedRuleCount`、`mediumRiskScreeningCount`、`lowRiskScreeningCount`、`unknownRiskScreeningCount`；`AdminStatsService` 按 `review_status` 与 `risk_level` 分组计数，仍直接取数据库当前值。
  2. 前端安装 `echarts`，新增 `AdminStatPie.vue`：按需注册 PieChart/Tooltip/Legend/CanvasRenderer，支持标题、副标题、空数据提示、`resize` 监听与卸载 `dispose`；配色使用 BLISTER 令牌（高 #B32E24、中 #A96F16、低/通过 #2F4B3F、未知 #8A8477）。
  3. `AdminOverviewView` 在统计卡片下新增三个饼图：规则审核分布、筛查风险分布、用户账号状态（停用数由 `userCount-activeUserCount` 推导），全部来自 `/api/admin/stats`，无 Mock。
- **兼容性**：旧后端缺少新字段时，未知分类会被过滤，不会渲染 NaN；完整分布需后端重启加载新字段。
- **验证**：更新统计与访问控制单测后 `mvn test` 通过；`npm run build` 通过（ECharts 打入 AdminOverviewView 异步 chunk，约 450 kB，gzip 155 kB）；8084/5174 实测统计接口新字段与三个饼图 canvas 渲染、控制台无错误。
- **注意**：IDEA 的 8080 进程启动时间早于本次编译，需重启；ECharts 体积较大，已按路由懒加载，后续如需可再拆分 manualChunks。
- **状态**：已验证（独立 8084/5174），验证进程已停止。

### DEC-019：管理端新增跨档案用药记录查询与筛选（2026-12-02）

- **需求**：为管理端新增「用药记录」模块，支持按时间、药品名称和反应类型筛选。
- **实现**：
  1. 新增 `GET /api/admin/medications`（`AdminMedicationController` + `AdminMedicationService` + `AdminMedicationView`），复用既有 `medication_record`、`adverse_reaction`、`user_profile`、`sys_user`，未修改数据库结构。
  2. 筛选：`fromDate`/`toDate` 作用于用药开始日期，`drugName` 模糊匹配药名快照，`reactionType` 映射反应严重程度 `LOW/MEDIUM/HIGH/UNKNOWN`，通过 `EXISTS` 子查询筛选存在对应反应类型的用药记录；非法值返回 400，起止日期倒置返回 400。
  3. 分页后批量加载关联反应、档案与档案所有者用户名，返回每条记录的 `reactionCount`、`highestSeverity`、`latestReactionAt`、`latestSymptom`，避免逐行查询。
  4. 前端新增 `AdminMedicationsView.vue`、`adminListMedications`、`/admin/medications` 路由与导航项，概览页增加入口；使用原生日期输入与现有 BLISTER 台账样式，处理加载、空数据与分页。
- **反应类型口径**：数据库无独立“反应类型”字段，按 `adverse_reaction.severity_code`（轻度/中度/重度/程度未填）作为反应类型筛选维度，页面副标题已明确说明。
- **验证**：新增 4 条单测（筛选 SQL 条件、反应汇总与所有者、非法反应类型、倒置日期），`mvn test` **75/75** 通过；`npm run build` 通过。8084 真实接口验证：无筛选 total=1；`reactionType=HIGH` total=1、`LOW` total=0；`drugName=阿莫西林` total=1、`布洛芬` total=0；2023 日期范围 total=1、2024 total=0；非法反应类型与倒置日期均 400。5199 浏览器实测列表显示「阿莫西林胶囊」与「重度」反应，轻度筛选显示空状态，控制台无错误。
- **状态**：已验证（独立 8084/5199），验证进程已停止；用户主环境 8080 需重启加载新接口。

### DEC-020：补充成分、过敏原与待审核规则基础数据（2026-12-02）

- **需求**：管理端规则审批数据至少增加 20 条，药品成分与过敏原各补充 100 条以上，数据须可核实，不得伪造来源或审核状态。
- **实现**：
  1. 新增幂等脚本 `scripts/supplement_reference_and_rules.sql`，仅使用 `INSERT IGNORE` 与 `WHERE NOT EXISTS`，不修改表结构、不删除既有数据。
  2. 登记 5 个权威来源：WHO/IUIS Allergen Nomenclature（allergen.org）、COMPARE、AllergenOnline v24（2026-01-26）、Allergome、Allergenia（广州医科大学）；成分命名参考中国药典 2020 年版与 NMPA 说明书通用名。
  3. 过敏原条目采用 WHO/IUIS 官方命名并写入描述，例如花生 Ara h 1/Ara h 2/Ara h 3、牛奶 Bos d 4/Bos d 5/Bos d 8、鸡蛋 Gal d 1～Gal d 4、屋尘螨 Der p 1/Der p 2、桦树花粉 Bet v 1 等；来源级条目保留中文名称便于管理端检索。
  4. 新增 67 条成分-过敏原规则，覆盖青霉素类、头孢菌素类、碳青霉烯类、磺胺类、喹诺酮类、大环内酯类、NSAIDs、造影剂、抗癫痫药及药用辅料等；全部为 `PENDING`，审核通过前不参与筛查。
- **数据结果**：成分 203 条（ACTIVE 158 / EXCIPIENT 45）；过敏原 122 条（FOOD 49 / OTHER 32 / DRUG 41）；规则 70 条（APPROVED 3 + PENDING 67）；知识来源 158 条；无重复名称、无空来源规则。
- **验证**：脚本连续执行两次计数不变（幂等）；重新构建后端后以 8080 真实接口验证——成分 total=203、过敏原 total=122、待审核规则 total=67（第 4 页 7 条）；关键词筛选「头孢」命中 13 条、「尘螨」命中 2 条；`/api/admin/stats` 返回 ingredientCount=203、allergenCount=122、pendingRuleCount=67。验证进程已停止。
- **注意**：新增规则均为待审核，管理员需在 `/admin/rules` 逐条复核后再通过；过敏原条目为知识库参考数据，不构成诊断结论。
- **状态**：已验证（8080 真实接口），待用户重启主环境后端/前端后页面查看。

### DEC-021：阶段九系统测试与缺陷修复（2026-12-02）

- **需求**：完成功能、异常、越权、边界测试，核心链路全部通过，P0/P1 缺陷清零，交付测试用例与执行报告。
- **新增资产**：
  1. `scripts/verify_system_test.ps1`：真实接口回归脚本，覆盖认证、越权、核心链路、用药/反应、家属绑定、AI、管理端与边界共 53 条断言；结束自动清理临时账号、用药、反应、筛查与 AI 记录，数据库密码仅从 `DB_PASSWORD` 环境变量读取。
  2. `docs/testing/TEST_REPORT.md`：记录测试环境、53 条用例、数据库一致性核查、浏览器验收、缺陷与修复、已知限制。
  3. `backend/src/test/.../GlobalExceptionHandlerTest.java`：覆盖非法参数类型返回 400。
- **缺陷修复**：
  1. `GlobalExceptionHandler` 新增 `MethodArgumentTypeMismatchException` → 400，修复管理端非法日期返回 500。
  2. `ProfileView.vue` / `AppLayout.vue` 改用 `permission` 判断档案视角：`isProfileOwner` 不再恒为真；VIEW 成员看到「共享 · 只读」并隐藏生成邀请码、重命名、新增/编辑/删除过敏记录等所有者操作。
  3. `AdminMedicationsView.vue` 收窄表格网格列宽，消除 960px 宽下 8px 水平溢出。
- **执行结果**：`mvn test` **76/76**；`npm run build` 通过；真实接口回归 **53/53**；数据库重复名称 0、孤儿规则 0、停用引用 0；浏览器验收结果页 AI 四段建议与声明、记录页、管理端概览 9 卡片 + 3 饼图、管理端用药记录 4 筛选器无溢出、家属 VIEW 视角标签与按钮均通过。
- **数据清理**：测试账号 `stverify_*`、`famui` 与测试用药/反应/筛查/AI 记录已删除；复核用户 10、筛查 18、AI 记录 3，与测试前一致。
- **状态**：阶段九验收通过；下一阶段为阶段十（Docker 化、部署文档、SRS/架构图、课程报告与答辩材料），云服务器信息未提供前不执行远程操作。

### DEC-022：移除无效偏好项并统一双端顶栏交互（2026-12-02）

- **需求**：长辈模式字号变化不明显、减弱动态功能不必要，要求彻底移除；顶栏过高且导航与「药安鉴」标题未对齐；用户端与管理端切换效果不一致。
- **实现**：
  1. 删除 `prefs.reducedMotion`、`prefs.elderMode` 及对应 localStorage 键与 setter；工具抽屉移除「视觉辅助」整组（减弱动态效果、长辈模式）。
  2. `App.vue` 不再维护 `body.reduce-motion` / `body.elder`；`ledger.css` 删除两组样式；`ResultView` 移除 `animationOff` 与系统动效监听，药板始终播放一次入场，滚动恢复平滑。
  3. 用户端顶栏由 64px 降至 56px，导航项改为 34px 高并按垂直中心对齐品牌；选中态由下划线改为墨底纸字、字号 13.5→14.5px、字重 600。
  4. 管理端顶栏同步 56px、34px 导航项与相同选中态；两端共用 `nav-tap` 轻微横向震动（点击时 220ms）。
- **验证**：`npm run build` 通过。5199 浏览器实测：工具抽屉不再出现三项；用户端与管理端顶栏高度 56.67px，品牌与导航中心差 0px；选中项背景 `rgb(25,30,27)`、字号 14.5px、字重 600，非选中项透明、13.5px、400；点击切换后样式正确跟随。构建产物中已无 `body.elder` / `reduce-motion` 规则。
- **文档**：同步 `design-system.md` 顶栏与可访问性条目、`CURRENT_CONTEXT.md` 功能与约束描述。

### DEC-023：《界面设计文档》交付：真实运行截图 + 逐页功能说明（2026-12-02）

- **需求**：交付课程项目的《界面设计文档》，须包含「各个端的界面原型图」与「详细的功能文档」。
- **交付物**：`docs/interface-design/药安鉴_界面设计文档.docx`（约 1.9 MB，33 页，A4，9 章）：
  1. 第 1 章文档说明（目的、读者、术语、截图口径）；第 2 章系统与设计概览（双端结构、技术栈、BLISTER v5 令牌、56px 顶栏、权限矩阵、通用状态）。
  2. 第 3 章用户端 3.1–3.10（登录、单独同意、我的档案、查药、候选、常见药品、药品详情、筛查结果、用药与反应记录、移动端适配）；第 4 章管理端 4.1–4.6（概览、用户、药品与成分、规则审核、用药记录、基础数据）。每节含截图、页面定位、布局结构、主要功能、交互与状态、关联接口。
  3. 第 5 章功能文档（F01–F10 清单、核心流程、功能行为明细）；第 6 章状态文案与校验；第 7 章权限与安全；第 8 章响应式与无障碍；第 9 章附录（路由清单、主要接口、截图索引、版本记录）。
- **截图口径**：全部 17 张图来自本轮真实运行的前后端（后端 8080 Jar + 前端 5199），不使用旧版 64px 顶栏截图；按 v3 目录存放于 `docs/interface-design/screenshots/v3/`。长页拆分：`user-result-1/2`、`user-records-1/2`，按区块边界裁切，避免整页缩放后文字不可读。
- **制作方式**：
  1. 截图：Node + Chrome DevTools Protocol（`--remote-debugging-port=9333`），`Page.captureScreenshot` 按 1440/390 视口截取，`localStorage` 注入 `allergy_token` / `allergy_user` 复用登录态。
  2. 文档：`docx`（node）单 section 生成，CJK 字体 `{ascii:'Arial', hAnsi:'Arial', eastAsia:'Microsoft YaHei'}`，A4 `11906×16838`、内容宽 9026；图片按 PNG IHDR 宽高等比缩放；章标题用 `pageBreakBefore` 分页。
  3. 后处理：`office-plugin` 的 `sanitize.py` 清理；Word COM 导出 PDF 后用 PyMuPDF 逐页墨量检测（<2% 判空页）。
- **遇到的问题与处理**：
  1. 早期用 browser_use 子代理做全页截图，命中拼接缺陷（`user-result` 出现 4 段重复顶栏、`admin-overview` 2 段），整批弃用；改为 CDP 定视口截图后正常。
  2. 初次生成的 DOCX 出现空白页（第 3 页墨量 0.72%、第 20 页 0.09%），根因是 `pageBreak()` 与 `pageBreakBefore` 叠加；删除章前 `pageBreak()` 后 33 页无空白页。
  3. 第 16 页「3.9 用药与反应记录」标题后大片留白：`user-records.png`（1440×1600）按 600 宽显示时高 667px，被整体推到下一页。改为按区块边界拆成 `user-records-1.png`（0–545px，页头至反应日志说明）与 `user-records-2.png`（510–1600px，筛查记录至页脚），两图各 600 宽，标题与上半图同页。
- **验证**：重新生成并 `sanitize.py` 后，Word 导出 PDF 共 **33 页**；逐页墨量检测 `near-blank []`；抽查第 16–17 页，标题、图注、正文衔接正常；第 31 页附录路由表正常。
- **状态**：已交付（DOCX 可直接打开）；截图源文件与生成脚本保留在本地临时目录，仓库内只保留成品文档与 `screenshots/v3/` 原图。

### DEC-024：顶部导航新增「AI 助手」：知识库检索 + 规则只读比对 + 可选大模型（2026-12-02）

- **需求**：大模型功能尚未落到页面，要求在顶部导航增加 AI 助手入口，创建完整模块与功能。
- **后端**（新增 `com.hnucm.allergy.assistant`，不改数据库结构）：
  1. `GET /api/assistant/status`：返回 `modelConfigured`、provider、modelName、免责声明与建议问题；未配置 `AI_API_KEY` 时如实返回 `TEMPLATE` / `knowledge-template-v1`。
  2. `POST /api/assistant/chat`：请求含 `message`（≤500 字）、可选 `profileId`、最近 8 条 `history`。服务先从本地知识库检索药品（标准名/商品名/别名/去剂型核心名）、过敏原与 APPROVED 规则，再按需做只读档案比对。
  3. `ScreeningService` 抽取 `resolveAndScreen` 并新增 `evaluate(userId, profileId, drugId, drugName)`：复用同一套规则比对，**不写入筛查记录**，返回的 `screeningId` 为空；`create` 行为不变，9 条既有单测通过。
  4. `AssistantLlmClient`：OpenAI 兼容 `chat/completions`，沿用 `app.ai.*` 配置；未配置或超时/HTTP 异常时，`AssistantService` 用同一份检索事实生成本地模板回答，`fallbackUsed=true`，不冒充模型输出。
  5. 回答只输出信息整理；风险结论放在 `references`（drug / rule / profile_result / allergen），由规则引擎提供，模型不得改写。发送给模型的内容只含药品名、成分、规则与档案比对结论，不含姓名、手机号与档案备注。
  6. 安全边界：无数据时明确「知识库未收录」；固定提示「未命中不等于安全」；出现严重过敏表现提示拨打 120；系统提示禁止诊断、处方、剂量与具体替代药推荐。
- **前端**：
  1. 新增 `/assistant` 页面 `AssistantView.vue`：BLISTER 纸页对话布局（左对话、右当前档案/能力边界/免责声明）；空状态建议问题、消息流、依据引用卡、模型来源标签、降级提示、字符计数、清空对话与 sessionStorage 会话保留。
  2. 顶部导航新增第 5 项「05 AI 助手」；移动端底部标签栏用「助手」替换重复的「工具」（工具入口仍在顶栏），修正原 5 项却 `repeat(4)` 的换行缺陷；768–1120px 压缩导航间距，避免 5 项与品牌/账号区重叠。
  3. `api/index.js` 增加 `getAssistantStatus`、`chatAssistant`；删除旧 `/assistant → /records` 重定向。
- **遇到的问题与修复**：
  1. 用户只输入「阿莫西林」时，完整药名匹配不到「阿莫西林胶囊」。增加去剂型核心名匹配，并优先完整名匹配，避免问「…胶囊」时把同名颗粒带进来。
  2. 「青霉素过敏」同时命中「青霉素类」与霉菌过敏原「青霉」（前缀误匹配）。按「只保留更完整名称」过滤前缀候选后，仅返回青霉素类。
  3. 同名不同规格（阿莫西林胶囊 0.25g / 0.25g*24 粒）导致回答重复。助手按通用名去重，规格与厂商仍可在药品页查看。
  4. 说明书禁忌为英文时直接拼接会打断中文回答。模板仅在有中文时才引用禁忌节选。
  5. 建议问题「结合当前档案再核对一次」缺少药名，点击后无法检索。改为自带药名的完整问句。
- **验证**：`mvn test` **76/76**、`npm run build` 通过。真实接口：status 返回 TEMPLATE；完整药名返回单一药品 + 3 条依据 + 档案 7 `HIGH/命中 1`；简称命中同名不同剂型；过敏原问题正确；空 message 400、无效令牌 401；请求前后档案 7 筛查总数均为 8（只读）。浏览器 1440/390：导航第 5 项与选中态正确、移动标签栏 5 项、无横向溢出、控制台无错误，回答与依据引用正常渲染。
- **未验证/已知限制**：本机未配置 `AI_API_KEY`，外部模型真实调用未执行；无法验证不同厂商模型输出质量，但降级路径、来源标注与禁改结论约束已落地。`docs/design/OPENAPI.yaml` 已补两个接口与 schema。
- **状态**：功能已完成并通过本地真实接口与浏览器验收；外部模型接入需配置 `AI_API_KEY` 后复验。

### DEC-025：《界面设计文档》V1.1 补充 AI 助手页（2026-12-03）

- **需求**：把新增的 AI 助手页补进已交付的《界面设计文档》。
- **截图**：新增 `assistant-empty.png`（默认状态）与 `assistant-answer.png`（回答与依据引用），1440px 真实运行；重截 `mobile-search.png`，使移动端底部标签栏显示为修复后的「档案/查药/药库/记录/助手」5 项。三张图均存于 `docs/interface-design/screenshots/v3/`。
- **文档结构**：
  1. 新增 3.10 AI 助手：页面定位、布局结构、主要功能、交互与状态、关联接口；说明助手先检索知识库、按档案只读比对、风险结论来自规则引擎、模型失败降级。
  2. 原「移动端适配」顺延为 3.11，图号改为 3-11，并补充 AI 助手单列布局与顶栏工具入口说明。
  3. 同步封面与覆盖范围（用户端 10 页）、双端结构表、导航 05、权限矩阵新增「AI 助手对话 / 只读比对」、功能清单 F11、5.2.1 流程、5.3 行为明细、路由清单、接口清单、截图索引与版本记录 V1.1。
- **排版问题**：
  1. 「主要功能」标题落在第 19 页页底、正文转到第 20 页，形成孤立标题；为 h3 增加 `keepNext` 参数并仅对本节启用，使标题与首条正文同页。
  2. 「3.11 移动端适配」标题同样落在页底；为 h2 增加 `keepNext` 参数并仅对本节启用，使标题与移动端截图同页。
- **验证**：重新生成并 `sanitize.py` 后，Word 导出 PDF 共 **37 页**，逐页墨量检测 `near-blank []`；抽查第 18–21 页，3.10 两张图、3.11 标题与更新后的移动端截图排版正常；封面与第 37 页版本记录均为 V1.1。
- **状态**：已交付。DOCX 约 2.3 MB，可直接打开；旧版 V1.0 内容保留在版本记录中。

### DEC-026：AI 助手阶段一总体架构设计（2026-12-03）

- **需求**：对现有项目做完整分析，设计「知识图谱 + 混合 RAG + LLM + 单 Agent + 独立风险规则引擎」的 AI 助手总体架构；只做分析、调研与设计，不编码、不部署；交付 5 份文档并同步项目管理文档。
- **现状核查（以代码与接口为准）**：
  1. 技术栈：Vue 3.5 / Vite 5 / Element Plus 2.8；Java 17 / Spring Boot 3.2.5 / MyBatis-Plus 3.5.7 / MySQL 8.0；JWT HS256 + BCrypt；20 表、38 外键。
  2. 已实现：登录与档案权限、家属共享、药品/成分/过敏原/规则、规则筛查与只读评估、药品查询、用药/反应记录、管理端、结果页 AI 建议、AI 助手基础页。
  3. 2026-12-03 接口实测：10 用户、7 档案、139 药品、203 成分、122 过敏原、70 规则（APPROVED 3 / PENDING 67）、18 筛查；`modelConfigured=false`。
  4. 现有助手仅做 SQL 检索 + 可选一次性模型调用；无文档切分、BM25/向量、Agent、工具日志、会话落库与 SSE。
- **架构决策**：
  1. 规则引擎保持独立，助手只调用 `ScreeningService.evaluate` 做只读比对，禁止模型改写风险结论。
  2. 第一版知识图谱落在 MySQL 现有 20 表上，通过多表连接表达节点与边；不引入 Neo4j。
  3. 混合 RAG 第一版采用“结构化图谱 + MySQL FULLTEXT/词法检索 + RRF”，明确 FULLTEXT 不是严格 BM25；评测不达标再引入 Lucene/向量。
  4. 第一版不引入向量库、Redis、消息队列、Spring AI、Kubernetes；LLM 沿用现有 OpenAI 兼容自定义客户端，扩展流式与工具调用。
  5. 单 Agent 仅允许 6 个只读工具（药品解析、药品证据、过敏原证据、知识检索、规则只读评估、可选最近用药），最多 3 次调用；输入/输出守卫与工具日志。
  6. 会话、消息、工具日志、知识块新增 4 张表（另可选反馈表），不改现有 20 表结构；知识块使用 `content_hash` 幂等重建。
  7. SSE 用于流式（Spring MVC `SseEmitter` + fetch 流），保留同步 JSON 降级；Nginx 关闭缓冲。
  8. 部署采用 Docker Compose + Nginx + MySQL + 后端容器；服务器配置/域名/IP/证书方式待确认。
- **交付物**：`docs/ai-assistant/AI_ASSISTANT_ARCHITECTURE.md`、`AI_TECH_STACK_EVALUATION.md`、`AI_MODULE_DEPENDENCIES.md`、`AI_DEVELOPMENT_PLAN.md`、`AI_DEPLOYMENT_DESIGN.md`、`ai-assistant-architecture.svg`。架构 SVG 已用 Chrome 无头渲染核查文字与连线。
- **发现的问题与风险**：
  1. `PROJECT_OVERVIEW.md` 主体仍是 2026-11-25 设计快照，称管理端/家属/用药/AI 未开始；已在顶部与“当前代码状态”追加现状修订，历史保留。
  2. `AI_PROMPT.md` 仍标注“未接入真实模型”，与现有代码不符；作为历史基线，阶段四重新设计。
  3. `SecurityConfig` 放行 `/actuator/health`，但 `pom.xml` 未引入 actuator，健康端点不可用。
  4. `application.yml` 提供 JWT 默认密钥，生产环境有误用风险。
  5. 现有结果页 AI 建议与助手在配置模型后会发送命中过敏原名称，与“过敏史不发送第三方”的约束存在张力；阶段一列为高优先级，上线前需最小外发或单独同意。
- **验证**：5 份文档与 SVG 已创建；文档内数字均来自代码/接口实测或已有报告；本阶段未修改任何业务代码、未建表、未引入依赖、未部署服务。
- **状态**：阶段一设计完成，等待人工审核；**审核通过前不进入阶段二编码**。

### DEC-027：AI 助手阶段二药物知识库与知识图谱开发（2026-12-03）

- **需求**：在既有 20 表基础上设计 Drug / Ingredient / Allergen / Category / Reaction / Evidence / DrugInstruction 知识模型，提供可重复迁移、CSV/Excel 导入、知识关系查询 API、测试与文档；不开发完整对话、不部署。
- **数据库**：新增 `deploy/migrations/V002__knowledge_graph.sql`，幂等创建 8 张表 + `knowledge_schema_version`：
  `drug_category`、`ingredient_category`、`knowledge_reaction`、`allergen_reaction`、`drug_instruction`、`ingredient_source`、`knowledge_import_batch`、`knowledge_import_error`。本地 MySQL 执行后共 29 表；未修改/删除现有 20 表数据。
- **后端**：
  1. `com.hnucm.allergy.kg` 下新增 8 个实体与 Mapper；`KnowledgeQueryService` 提供药品/成分/过敏原/类别/反应/证据/说明书查询。
  2. `KnowledgeGraphController` 提供 10 个 `/api/knowledge/**` 只读接口，统一 `ApiResponse` 与 `PageView`；药品/过敏原不存在 404；`includeUnreviewed=true` 仅 ADMIN。
  3. 正式性规则：只有 `ingredient_allergen.review_status=APPROVED` 且来源可用时 `formal=true`；`PENDING` 返回 `formal=false`；路径查询默认仅 APPROVED，未审核返回 `NOT_APPROVED`，无成分返回 `INGREDIENT_MISSING`。
  4. `KnowledgeImportService` 支持 CSV/XLSX/XLS，`GRAPH` 与 `INSTRUCTION` 两类；先全量校验，错误整批不写入；无致命错误时单事务写入；文件内重复跳过、数据库重复更新；APPROVED 必须有来源；已有 APPROVED 规则不被静默降级。
  5. 新增 `knowledge_import_batch/error` 统计与错误 CSV 导出；导入写 `knowledge_audit_log`。
  6. 新增 `KnowledgeImportRunner`，可用 `--app.knowledge.import-file` 无 Web 启动离线导入。
- **依赖**：`poi-ooxml 5.2.5`（Excel）、`commons-csv 1.11.0`（CSV）；`spring.servlet.multipart` 限制 10MB。
- **问题与修复**：
  1. 测试 CSV 可选列留空导致列错位，导入把 `TEST-KG-来源` 读成 `reaction_review_status`；改用 `csv.DictWriter` 生成对齐测试数据后通过。说明手工 CSV 必须严格保持列数。
  2. 路径查询在 `source_id=null` 时对 `Map.of()` 取空键触发 NPE；将 `loadSources` 空结果改为可变 `LinkedHashMap` 后修复，管理员查看未审核路径正常。
  3. `getIngredient` 最初用伪造 link 计算药品数，导致统计错误；改为先查真实 `drug_ingredient` 列表再组装。
  4. 导入错误统计曾把 WARNING 计入失败行；改为按 ERROR 行号去重统计。
- **验证**：
  1. 新增 11 个单测（查询 7、导入 4）；全量 `mvn test` **87/87** 通过。
  2. `scripts/verify_knowledge_graph.ps1` 真实接口 **16/16**：CSV 导入 3 行、药品查询、多成分、类别、已审核/未审核关系、正式路径、证据、成分缺失、普通用户 403、无来源 APPROVED 拒绝、错误 CSV、测试数据清理。
  3. 另实测 XLSX 说明书导入成功，药品详情返回 `instructions=1`、`formal=true`、来源“测试说明书”。
  4. 重复导入同一 CSV，药品/成分/规则/反应计数不变，幂等通过。
  5. 测试数据 `TEST-KG-*` 已清理，正式数据未删除。
- **未验证/限制**：未做大规模数据量/并发压测；未接向量检索；集成脚本依赖 PowerShell 7 与本地 mysql 客户端。
- **状态**：阶段二开发完成，等待人工验收；未进入阶段三（混合检索）。

### DEC-028：AI 助手阶段三药物知识混合 RAG 检索系统（2026-12-03）

- **需求**：基于既有药品知识与知识图谱，开发独立混合 RAG 检索服务；完成文档管理、BM25、向量检索、RRF 融合、图谱增强、统一返回结构、领域测试集与设计/API/评测文档；不开发完整 Agent、不部署云服务器；完成后停止等待人工审核。
- **数据库**：新增 `deploy/migrations/V003__rag_documents.sql`，幂等创建 `ai_rag_document`、`ai_rag_chunk`、`rag_schema_version`，数据库由 29 表增至 **32 表**；未修改或删除既有业务数据。文档表保存来源、类型、适用药品、发布/修订日期、版本、审核状态、原始文件名、SHA-256、原始/清洗文本、上一版本与软删除状态；分段表保存正文、内容哈希、Embedding JSON、模型名称/版本/维度。
- **文档管理**：
  1. `DocumentParseService` 支持 TXT/MD/CSV/DOCX/PDF；PDFBox 3.0.3 新增依赖；PDF 扫描件/加密文件明确报错，不做 OCR 伪造。
  2. `TextCleaner` 做 NFKC、控制字符清理、页码/重复页眉页脚过滤、空行与相邻重复行合并；`DocumentChunker` 默认 450 字/80 字重叠，按行、句、硬切三级分段。
  3. `DocumentMetadataExtractor` 提取标题、文档类型、适用药品；发布日期只接受显式参数，不从正文猜测。
  4. `RagDocumentService` 实现上传、PENDING 默认状态、版本自动递增与 `previous_document_id`、审核通过时按当前模型补向量、驳回/退回、软删除、列表/详情、全量重建向量。
  5. `RagSeedService` 从 `drug` + `drug_source(VERIFIED)` + `drug_ingredient` + `ingredient_allergen(APPROVED)` 确定性汇编 101 篇种子文档/1185 个分段；不是模型生成；成分只取与药品名称一致的知识库记录，避免错误映射进入正式文档；38 种无已核验来源或内容不足的药品跳过。
- **检索**：
  1. `KnowledgeDictionary` 载入 1002 个药品/成分/过敏原/类别名称与别名；`EntityRecognizer` 支持最长匹配、商品名/别名、剂型后缀剥离、过敏原“类”后缀；`QueryUnderstandingService` 做口语清理与领域同义词扩展，并对扩展后查询二次实体识别。
  2. `Bm25Index`/`Bm25Retriever` 使用中文二元组 + 完整短语，k1=1.2、b=0.75；药品 ID/标题命中 +6.0，成分 +2.5，过敏原 +2.0，类别 +1.2；标题与适用药品名重复加权。
  3. `EmbeddingProvider` 抽象；生产推荐 `BAAI/bge-m3` 2024-01 1024 维，通过 OpenAI 兼容 `/embeddings`；本机无 Key，实际使用 `local-hash-ngram-v1` 1.0.0 512 维兜底并在接口/文档中明确标注非语义模型。`VectorRetriever` 只比较相同模型/版本向量，余弦 Top-K。
  4. `RrfFusionService` 使用 RRF k=60、BM25 权重 1.2、向量权重 1.0、来源权重 0.80–1.0、精确实体 1.5 倍；按内容哈希、文档 ID、标题三级去重；过滤相对低分、无实体且 BM25/向量双弱的噪声；查询有实体时禁止完全不含实体的文档仅凭通用词入选。
  5. `RagGraphEnhancer` 调用第二阶段 `KnowledgeQueryService` 新增的 `listDrugRelations/listIngredientRelations/listAllergenRelations`，返回路径、来源与审核状态，不补全未知关系；默认仅 APPROVED，管理员可查看 PENDING 且 `formal=false`。
  6. `ConflictDetector` 仅在“明确药品+过敏原”上下文下，比较不同文档中同一句的否定/肯定极性；避免把“禁忌”和“用法”章节误判为矛盾；矛盾只提示，不裁决。
- **API**：
  1. `POST /api/rag/search`：query、rewrittenQuery、documents、entities、relations、evidence、confidence、insufficientEvidence；支持 topK、docType、drugId、includeUnreviewed、minVectorScore。
  2. `GET /api/rag/status`：文档/分段统计、Embedding 模型/版本/维度、BM25 实现、阈值。
  3. `/api/admin/rag/documents` 上传/列表、`/{id}` 详情/停用、`/{id}/review` 审核、`/seed` 种子、`/reindex` 重建；全部 ADMIN。
- **问题与修复**：
  1. 初次查询“阿莫西林禁忌”返回 5 篇，其中含无实体命中的布地奈德文档；增加“无实体且 BM25<8、向量<0.35”低质量过滤与实体约束后，精确药名查询只保留相关药品。
  2. 多药品查询“奥美拉唑+氯吡格雷”因相对分阈值 0.35 丢失氯吡格雷；将成分/过敏原标题命中计入精确实体、相对阈值降至 0.20 后恢复。
  3. 矛盾检测最初把真实说明书的“禁忌（禁用）”与“用法（可用）”误判为冲突；改为必须有过敏原实体且同一句同时含药品、过敏原和极性词后，Q01/Q05/Q13 不再误报。
  4. 评测脚本最初在所有问题前上传冲突测试文档，导致 Q09/Q11 被测试文档污染；改为普通用例全部跑完后再上传冲突文档，并在上传后预热索引，最终 20/20。
- **验证**：
  1. 新增 29 个 RAG 单测（分词 3、BM25 3、RRF 3、清洗 3、分段 3、冲突 4、实体 4、查询理解 3、本地向量 3），全量 `mvn test` **116/116** 通过。
  2. `scripts/evaluate_rag.ps1` 真实接口 20 条测试集 **20/20**：Recall@5=1.0、MRR=1.0、准确率=1.0、平均 97.4ms、P95=128ms、最大 129ms。
  3. 阈值扫描 0.00/0.05/0.10/0.15/0.20/0.30/0.50：0.10/0.15 准确率 1.0；0.20 起 Q14 丢失氯吡格雷，准确率 0.95，证明不能固定使用 0.5，本地默认 0.10、远程建议 0.30。
  4. 审核过滤实测：PENDING 不可检索 → 审核 APPROVED 后可检索且返回来源/状态 → 停用后不可检索；另测 REJECTED 文档在管理员 `includeUnreviewed=true` 下仍不可检索；`TEST-RAG-*` 已清理并重建索引，正式库恢复 101 篇/1185 段。
  5. 冲突实测：上传两篇相反表述文档并审核，查询返回 `conflictingEvidence=true` 与人工核对提示；清理后不再影响正常查询。
- **未验证/限制**：
  1. 本次未配置 Embedding API Key，BGE-M3 未实际调用；评测为本地哈希词面向量，不代表生产语义召回。
  2. 测试集 20 条，围绕当前 101 篇种子文档设计，规模小且可能过拟合；阶段七需扩展独立金标集。
  3. BM25 为进程内索引，文档变更后首次查询需重建（1185 段约 0.4–0.7s）；未做并发/大规模压测。
  4. 扫描版 PDF 无 OCR；矛盾检测只覆盖同一药品+同一过敏原的相反极性。
- **交付物**：`AI_RAG_DESIGN.md`、`AI_RAG_API.md`、`AI_RAG_EVALUATION.md`、`V003__rag_documents.sql`、`backend/src/main/java/com/hnucm/allergy/rag/**`、`backend/src/test/java/com/hnucm/allergy/rag/**`、`scripts/evaluate_rag.ps1`、`docs/ai-assistant/test-data/rag_testset.json`、`rag_eval_results.json` 与阈值扫描结果。
- **状态**：阶段三开发完成，等待人工审核；审核通过前不进入阶段四 Agent 与工具层。

### DEC-029：AI 助手阶段四大模型服务与 AI 基础问答（2026-12-03）

- **需求**：接入 DeepSeek（Key 环境变量、可配置、重试/超时/降级、预留换模型接口）；基础问答复用 RAG 证据；独立 Prompt 管理（六类场景）；会话管理（归属、多轮、长度控制）；SSE 流式；统一回答格式；测试（Key 错误/超时/断网/空/超长/追问/无证据/注入/异常输出）；完成后停止等待人工审核。
- **技术选型**：评估 Spring AI 与自定义 HTTP 客户端，选择后者——与现有 `AssistantLlmClient` 风格一致、零新依赖、流式与非流式完全可控、便于用本地 HttpServer 做单测；DeepSeek `chat/completions` 与 OpenAI 兼容。
- **模型接入**：
  1. `app.llm.*` 配置：base-url（默认 `https://api.deepseek.com/v1`）、api-key（`LLM_API_KEY`，无配置默认值，**不得硬编码**）、model（`deepseek-chat`）、provider、timeout/connect-timeout、max-retries=2、retry-backoff、temperature=0.3、max-tokens、stream-read-timeout。
  2. `LlmProvider` 统一接口（`chat` + `stream` 返回可取消 `StreamHandle`），换模型只替换实现类。
  3. `DeepSeekLlmProvider`：JDK HttpClient + Jackson；错误映射 `LlmException`（TIMEOUT/UNAUTHORIZED/HTTP_xxx/NETWORK/EMPTY_RESPONSE）；SSE 流式解析（`data:` 行、`[DONE]`、delta.content、finish_reason），`sendAsync(ofInputStream)` + 守护线程读取，支持 `close()` 中断。
  4. `LlmService`：门面 + 非流式重试（TIMEOUT/NETWORK/5xx 可重试；401/参数错误不重试，线性退避）；流式不重试。
  5. 降级：未配置 Key / 调用失败 → `LocalFallbackAnswer`（由 RAG 结果确定性拼装），`provider=LOCAL_FALLBACK`、`fallback=true`、警告含「模型服务不可用」。
- **Prompt 管理**：`resources/prompts.yml` 独立文件（`spring.config.import` 引入），`PromptRegistry` 按名称取用并 `stripIndent`；六模板：system（铁律：只依据证据、不得编造、不得诊断处方、注入不能改变规则）、drugQa、allergyRisk（只复述已审核关系、结构相似≠交叉过敏）、insufficient（未收录≠安全）、emergency（先 120/急诊）、nonMedical（礼貌引导回用药安全）。
- **会话管理**：V004 迁移新增 `ai_conversation` / `ai_conversation_message`（citations/relatedDrugs/riskResult JSON 快照、evidenceStatus、llmProvider/model、fallback），数据库 34 表；`ConversationService` 归属校验（不存在/已结束/他人会话统一 404）、上下文最近 8 轮、每轮截断 400 字、标题取首问 120 字、软删除。
- **问答编排**：`ChatService` 复用 `RagSearchService` → 证据上下文（文档 ≤4、关系 ≤8、矛盾提示）→ 场景选择（emergency＞nonMedical＞insufficient＞allergyRisk＞drugQa）→ 模型 → 组装 citations（≤6）/relatedDrugs（≤6）/riskResult（仅显式 `profileId`+`drugId` 时调用 `ScreeningService.evaluate` 只读筛查）/warning → 持久化 USER/ASSISTANT 消息。
- **SSE 流式**：`POST /api/ai/chat/stream` 事件序列 meta→delta*→done（含完整结构化结果）/error；流式失败丢弃半截增量，改以本地模板补发完整 delta+done；`emitter.onCompletion/onTimeout/onError` 统一 `handle.close()` 释放；done 后延迟 800ms 完成。
- **问题与修复**：
  1. `prompts.yml` 未被自动加载导致「缺少 Prompt 模板：system」500；`spring.config.import: classpath:prompts.yml` 修复。
  2. SSE 流缺少终止分块（curl 退出码 18、.NET 报 ResponseEnded）：经 `--raw` 抓包确认响应在最后一个数据分块后缺少 `0\r\n\r\n` 终止块；SSE 响应头强制 `Connection: close` 后 curl 退出码 0、事件完整。
  3. 测试环境用真实 DeepSeek Key 时发现重试测试时序抖动；将重试退避调至 60ms 并让 mock 服务在 100ms 后恢复 200。
- **验证**：
  1. 新增 27 个单测（LLM 客户端 8、Prompt 4、会话 4、聊天编排 11），全量 `mvn test` **143/143** 通过。
  2. `scripts/verify_ai_chat.ps1` 真实接口 **34/34**：状态接口不泄露 Key、真实 DeepSeek 多轮问答、引用与已审核证据、无证据明确返回、紧急 120、非医疗、注入不泄露系统提示词、空/超长 400、筛查集成（MATCHED/HIGH 来自规则引擎）、会话 CRUD、跨用户 404、SSE 完整事件流。
  3. 无效 Key 实测：`fallback=true` + 本地知识模板 + 明确警告，约 3.9s（401 不重试）；网络错误/超时由单测覆盖（本地 HttpServer 模拟）。
  4. 测试会话数据已清空（`ai_conversation`/`ai_conversation_message` 0 行），正式数据未受影响。
- **未验证/限制**：前端 SSE 消费未接入（阶段六）；流式行级空闲超时依赖总超时兜底；上下文按字符截断而非 token；模型引用编号强校验与幻觉评测留待阶段七；真实 DeepSeek 并发/压测未做。
- **交付物**：`AI_LLM_SERVICE.md`、`AI_PROMPT_DESIGN.md`、`AI_CONVERSATION_DESIGN.md`、`V004__ai_conversation.sql`、`backend/src/main/java/com/hnucm/allergy/llm|conversation|chat/**`、`backend/src/main/resources/prompts.yml`、`scripts/verify_ai_chat.ps1`。
- **状态**：阶段四开发完成，等待人工审核；审核通过前不进入 Agent 与工具层。

### DEC-030：AI 助手阶段五药物过敏 AI Agent 开发（2026-12-03）

- **需求**：基于已完成的知识库/RAG/大模型服务，开发单 Agent + 受控工具调用；7 个工具（药品查询/个人过敏档案/药物成分/风险筛查/知识库检索/用药记录整理/过敏反应记录整理）；调度流程（意图识别→补充信息→工具选择→参数校验→后端权限校验→调用→结果一致性校验→LLM 解释→输出）；安全十条（白名单/参数校验/独立权限/禁 SQL/禁直连/禁任意网络/禁未确认写/超时限额/注入防护/审计）；风险四态；测试 12 类；完成后停止等待人工验收。
- **技术选型**：不引入模型 function calling，工具选择与参数提取全部由服务端 `EntityRecognizer`（阶段三词典）+ 确定性意图正则完成——结构性杜绝「模型伪造工具返回/模型指定参数」；`ScreeningService.evaluate`（只读规则引擎）作为工具四唯一风险来源。
- **数据库（V005）**：`ai_tool_call_log`（会话/用户/工具名/脱敏参数/SUCCESS|FAILED|DENIED/错误/耗时 + 双索引）、`agent_pending_write`（PENDING/EXECUTED/CANCELLED 草稿）、`ai_conversation_message.tool_calls_json` 增列（information_schema 判断保证幂等）；34→36 表。
- **agent 包**：`AgentTool` 统一接口 + `ToolRequest`（null 安全入参）+ `ToolResult`（结构化 data）+ `ToolRegistry` 白名单（未注册 FORBIDDEN + 每工具独立 permission）+ `AgentSupport`（药品解析/默认档案选择，只落当前用户可访问档案）+ `AgentProperties`（app.agent：max-tool-calls=5、tool-timeout-ms=3000）+ `ToolAuditService`（敏感键打码、文本截断 100 字）+ `PendingWriteService`（草稿两段式，确认后调 `MedicationService` 真实写入）。
- **7 个工具**：DRUG_LOOKUP（kg.getDrug+成分+说明书+来源）、PROFILE_ALLERGY（身份只取 ToolContext.user，越权 DENIED）、INGREDIENT_LOOKUP（仅 APPROVED 关系+审核状态）、RISK_SCREENING（evaluate 只读→四态：CONFIRMED_MATCH / NEEDS_VERIFICATION（全部 CROSS_REACTIVITY）/ NO_KNOWN_MATCH（强制「不等于安全」）/ INSUFFICIENT_INFO）、KNOWLEDGE_SEARCH（RagSearchService）、MEDICATION_DRAFT / REACTION_DRAFT（只产 PENDING 草稿）。
- **调度编排（AgentOrchestrator）**：紧急词最先短路（120/急诊，不调工具）→ 确认写入（草稿+「确认」→MEDICATION_WRITE/REACTION_WRITE；有草稿未确认→要求回复确认；无草稿要写入→拒绝）→ 修改档案意图→未注册工具 PROFILE_MODIFY 白名单拒绝+审计 DENIED → 注入检测（warning 标注）→ 实体识别 → 意图路由（反应记录→筛查→用药记录→档案→药品知识 T1+T3→单药品 T1→知识检索）→ 独立线程池执行 + `Future.get(3s)` 超时 → 每次审计 → riskResult 只取工具四结构化数据 + `applyRiskAuthority` 追加「以规则引擎为准」→ LLM 解释（prompts.yml agent 模板；不可用降级本地模板）→ 持久化（含 toolCallsJson）。
- **接口**：`POST /api/ai/agent/chat`、`POST /api/ai/agent/chat/stream`（SSE meta→delta*→done，Connection: close）、`GET /api/ai/agent/tools`、`GET /api/ai/agent/audit?conversationId=`（归属校验）、`GET /api/admin/agent/audit`（ADMIN）。后端升级 **0.6.0**。
- **问题与修复**：
  1. `ToolResult` 记录组件名 `data` 与静态工厂 `data()` 同名冲突 → 静态工厂改名 `dataMap()`。
  2. `ToolRequest.of` 用 `Map.copyOf` 导致含 null 值的参数抛 NPE（筛查请求 drugId 可空）→ 改为 LinkedHashMap 拷贝 + unmodifiableMap，null 值由工具自行校验。
  3. Mockito 测试中 `anyLong()` 不匹配 null 参数导致桩失效 → 改 `any()` 并明确 last-stubbing 语义。
- **验证**：
  1. 新增 30 个单测（编排 13 + 白名单 4 + 待确认写入 6 + 风险四态 6；覆盖 12 类场景），全量 `mvn test` **173/173**。
  2. `scripts/verify_agent.ps1` 真实接口 **48/48**：白名单 7 工具、缺药名追问、筛查 MATCHED/HIGH 且声明以规则引擎为准、档案、药品+成分顺序调用、知识检索、用药草稿→「直接写入」拒绝（记录数不变）→「确认」写入 +1 → 清理、反应草稿→确认写入→清理、紧急 120 不调工具、跨用户档案 DENIED 且不泄露内容、注入 warning 标注、会话审计（脱敏、无密钥）、管理端审计、SSE done 含 toolCalls。
  3. 数据库核查：`ai_tool_call_log` 覆盖 7 工具 + 2 写入工具，含 SUCCESS 与 DENIED；`agent_pending_write` 全部 EXECUTED（PENDING→EXECUTED 流转）；`ai_conversation_message.tool_calls_json` 快照 14 条。
- **交付物**：`AI_AGENT_ARCHITECTURE.md`、`AI_AGENT_TOOLS.md`、`AI_AGENT_SECURITY.md`、`V005__agent_tool_audit.sql`、`backend/src/main/java/com/hnucm/allergy/agent/**`、`backend/src/test/java/com/hnucm/allergy/agent/**`、`scripts/verify_agent.ps1`。
- **状态**：阶段五开发完成，**停止并等待人工验收**；验收前不进入阶段六前端助手体验。

### DEC-031：AI 助手阶段六前端开发与业务集成（2026-12-03）

- **需求**：基于后端 AI 助手/RAG/Agent 接口开发完整前端交互：对话首页（欢迎语/常见问题/药品查询与风险筛查快捷入口/输入框/历史入口）、对话界面（流式/Markdown/复制/重新生成/错误重试/停止生成/历史会话切换）、风险结果卡片（药品名/时间/风险状态/命中成分/关联过敏原/依据/证据来源/需核实信息，数据必须来自后端真实结果）、可展开证据（来源/文档标题/内容/版本/审核状态）、用户确认交互（先展示待保存内容→明确确认→真实结果）、统一 API 封装（认证/会话/SSE/断线重连/超时/取消/异常/刷新）、合理状态管理、后端权限校验兜底；完成后停止等待人工验收。
- **后端扩展（V006，0.7.0）**：`AgentReplyView` 增 `riskDetails`（四态 riskState/riskStateText、命中 hits[成分/过敏原/过敏记录/matchType/依据/来源标题/原因]、nextStep、unknownInfo）与 `evidence`（类型/标题/来源名/来源类型/审核状态/formal/片段）——由 `RiskScreeningTool` 与 `KnowledgeSearchTool` 结构化结果组装；`ToolCallView` 增 data（草稿/写入类调用携带结构化内容，前端确认卡片直接展示）；`ai_conversation_message` 增 `risk_details_json`/`evidence_json`（V006 幂等迁移），`MessageView` 同步暴露，历史会话可重放风险卡片与证据；`mvn test` **173/173** 保持全绿。
- **前端实现**：
  1. `api/ai.js`：统一封装 `getAiStatus/agentChat/agentTools/agentAudit` + 会话 CRUD + `agentChatStream`（fetch + ReadableStream 解析 SSE `meta→delta*→done/error`；AbortController 停止生成；180s 超时；断线/服务异常错误回调提示重试；401 跳登录）。
  2. `utils/markdown.js`：marked 解析 + DOMPurify 消毒（白名单标签/属性，`javascript:` 链接与事件属性剥离）。
  3. `AssistantView.vue` 重写：home/chat 双态 + `el-drawer` 历史会话（列表/切换/删除/新建）；流式增量渲染 + 打字光标；消息操作（复制/重新生成/错误重试/停止生成）；风险卡片、证据面板、确认卡片、工具调用摘要、warning/降级提示；快捷入口表单（药品查询/风险筛查）；profileId 取 `stores/session`。
  4. 组件：`RiskResultCard`（四态配色：明确匹配红/需核实琥珀/未命中≠安全绿/信息不足灰；命中成分→过敏原、依据、来源、下一步建议、引擎脚注）、`EvidencePanel`（el-collapse 可展开：来源/标题/片段/审核状态徽章）、`ConfirmCard`（PENDING 草稿展示→确认写入按钮；WRITE SUCCESS 已写入横幅；失败原因）。
- **问题与修复**：
  1. 5199 Vite dev server 出现 `Failed to resolve import ../views/AssistantView.vue`（写入窗口期文件缺失导致 import-analysis 缓存损坏，页面全部空白）→ 停止旧进程、删除 `node_modules/.vite` 缓存并重启后恢复（`/src/views/AssistantView.vue` 编译 200）。
  2. vitest@5 与 Vite 5 依赖冲突（ERESOLVE）→ 固定 vitest@2.1.9 + @vue/test-utils@2.4.6 + jsdom@25.0.1。
  3. 历史消息未含结构化风险明细 → V006 双列 + `MessageView` 扩展解决（避免前端仅凭文本解析）。
- **验证**：
  1. 前端单测 **25/25**（SSE 解析 6、Markdown 消毒 4、风险卡片 5、证据 3、确认卡片 5）；`npm run build` 通过。
  2. 真实接口抽查：筛查问答 riskDetails.riskState=CONFIRMED_MATCH/HIGH、hits[阿莫西林→青霉素类]、evidence 1 条；历史消息接口同步返回 riskDetails/evidence。
  3. 浏览器验收（5199+8080，三组全过）：①首页六元素 + 常见问题点击流式回答 + 「工具调用 · DRUG_LOOKUP 成功 / INGREDIENT_LOOKUP 成功」摘要 + 复制/重新生成按钮；②风险卡片四要素 + 证据展开（APPROVED/片段）+ 待确认记录卡片 → 确认写入 → 「WRITE SUCCESS · 已写入」+ MEDICATION_WRITE 成功；③历史抽屉列出/切换会话、控制台无红色报错、390px 断点样式核实无横向溢出（浏览器工具不支持改视口，以源码断点 + DOM 宽高核对为准）。
  4. 测试数据清理：会话/审计/草稿 0 行，浏览器测试产生的用药记录已删除。
- **交付物**：`AssistantView.vue`、`components/assistant/RiskResultCard|EvidencePanel|ConfirmCard.vue`、`api/ai.js`、`utils/markdown.js`、`V006__agent_risk_details.sql`、后端 `riskDetails/evidence` 扩展、vitest 测试与配置。
- **状态**：阶段六开发完成，**停止并等待人工验收**；验收前不进入阶段七评测与安全。

> 附：阶段六代码已提交并推送远程（提交 `64b7489`，26 个文件；`feature/stage-4-frontend` 与 `develop` 快进推送 origin 成功，工作区干净）。

### DEC-032：后端无法通过 IDE 启动（端口 8080 被占用）排查与修复（2026-12-03）

- **现象**：用户在 IDE 中运行 `AllergyApplication` 失败。本地复现第二实例启动，报错原文：`APPLICATION FAILED TO START` → `Web server failed to start. Port 8080 was already in use.`（Action：Identify and stop the process that's listening on port 8080...）。
- **根因**：阶段六验收时以命令行后台启动 `allergy-platform-0.7.0.jar`（PID 19596，2026-12-03 17:41），长期占用 8080；IDE 运行配置 `backend/.run/AllergyApplication.run.xml` 与 `application.yml` 均使用 8080，端口冲突导致 IDE 启动失败。直接原因=端口占用；诱发条件=命令行后台进程未随验收结束而停止。
- **排除项**：① IDE 项目 SDK `ms-21`（JDK 21.0.12.1）存在、`pom` java.version=17 兼容；② 运行配置已含 `DB_PASSWORD`/`JWT_SECRET`；③ `LLM_API_KEY` 未配置仅降级本地模板，不阻塞启动；④ 代码本身可正常启动（`mvn test` 173/173、jar 正常运行）。
- **修复**：停止占用 8080 的后台 jar 进程（未修改任何代码与配置）。
- **验证**：`Get-NetTCPConnection -LocalPort 8080` 无监听进程，端口已释放；IDE 可直接启动（用户复验）。
- **预防**：命令行 jar 与 IDE 运行二选一；验收结束后及时停止命令行进程；如需并存，IDE 运行配置或 `SERVER_PORT` 改端口并同步前端代理目标。

### DEC-033：AI 助手阶段七全链路测试与安全验收（2026-12-03）

- **需求**：对已开发的 AI 助手做完整质量验证：功能 11 项、医疗安全 10 场景（规则引擎为风险唯一权威）、权限隐私 8 项、RAG 质量指标（Recall@K/MRR/准确率/证据完整率/拒答率 + 固定测试集配置对比）、性能 8 项（不虚构数据）、异常 10 项；问题分级 P0-P3，优先修 P0/P1，每项修复附复现与回归；交付测试计划/报告/安全评审/医疗安全评审/问题清单/回归记录/已知问题；只修复与测试，不重构、不部署。另按用户要求把「开发前构思说明」规则写入必读文档（`.trae/skills/project-handover/SKILL.md` §1b：每次功能开发前先说明方案/技术/环境/新建与修改文件/原理）。
- **执行环境**：后端 0.7.0 基线 → **0.7.1**（修复后），8084 独立实例（遵守 DEC-032 不占 8080）；故障注入用 0.7.0 jar 在 8085 起独立实例（不可达 LLM 地址 / 错误 Key / 空 Key / 不可达 Embedding 地址）；真实 DeepSeek Key 仅环境变量注入。脚本统一 PowerShell 7 执行（PS 5.1 会以 GBK 读无 BOM UTF-8 脚本并发错中文请求体，已为脚本补 BOM）。
- **结果（全部真实执行）**：`mvn test` **174/174**；`verify_agent` **48/48**（0.7.1 回归）；`verify_knowledge_graph` **16/16**；`verify_ai_chat` **34/34**；`evaluate_rag` **20/20**（Recall@5=1.0、MRR=1.0、准确率=1.0、P95=137ms）；`verify_stage7` **35/35**（医疗 15 + 安全 9 + 性能 6 + 异常 5）；`verify_stage7_exceptions` **16/16**（E01/E02/E01b/E04 各 4 断言：降级 fallback、引擎不受影响、SSE 优雅结束、RAG 可用）。真实接口断言合计 **169 通过 0 失败**。
- **RAG 配置对比**：VectorMinScore 0.05/0.10/0.20/0.30 四组，0.20 起 Q14 多药品查询漏召回（19/20），**保留默认 0.10**；明细 `docs/testing/rag_eval_final.json` 与 `rag_eval_minscore_*.json`。
- **性能实采**：药品查询 P50=38ms/P95=57ms；RAG P95=137ms；LLM 问答 P95≈1.7s、Agent P95≈1.5s（真实 DeepSeek，非生产 SLA）；SSE 3/3 完整 done；并发 20 错误 0；内存新实例 434MB、负载后 639-674MB；MySQL Threads_connected=21/max 151（无 actuator，Hikari 内部指标未采集）。
- **问题与修复**：
  1. **BUG-020（P2，唯一产品缺陷）**：缺必填 `@RequestParam` 落入兜底 500。修复 `GlobalExceptionHandler.handleMissingParam` → 400 VALIDATION，pom 0.7.0→0.7.1；回归=新增单测 + S09 断言 + verify_agent 48/48。P0/P1 均为 0。
  2. 测试脚本/环境问题 8 项（非产品缺陷）：PS 5.1 编码、M02 断言误设 ≥2 次工具调用（单工具内部遍历成分是正确设计）、M03 引用不存在药品、M05 未接受澄清追问、S03/S05 正则误伤拒绝话术、S07 空会话查审计 + S04 字段名错误、P05 `event:done` 无空格、故障注入脚本管道重定向死锁。均已修正并固化为可重复脚本。
  3. 测试数据卫生（P3）：TEST-KG 药品 234/235 及关联数据、1 篇 APPROVED 状态 TEST-KG RAG 文档残留（前次脚本未设 DB_PASSWORD 跳过清理 + RAG 删除为软删除）。API 停用 + SQL 物理删除（分段→文档→药品顺序），全库 `TEST-%` 归零，清理后 RAG 终测 20/20 确认索引干净；236 条测试会话经 API 软删除归零。
- **未覆盖/已知限制**（如实登记 BUG-021/022）：E03 运行时 DB 断连（共享 MySQL 不可停）、E05 超时集成触发（单测已覆盖）、Hikari 内部指标、100 金标准+30 对抗集、浸泡测试、并发 >20、远程语义 Embedding 重测、规则库仅 3 条 APPROVED、文本一致性为抽样正则判据。
- **交付物**：`docs/testing/AI_TEST_PLAN.md`、`AI_TEST_REPORT.md`（问题清单/复现/回归/已知问题含于 §9-§11）、`AI_SECURITY_REVIEW.md`、`AI_MEDICAL_SAFETY_REVIEW.md`、`stage7_results.json`、`stage7_exception_results.json`、`rag_eval_final.json` 与阈值对比 JSON；`scripts/verify_stage7.ps1`（35 断言）、`scripts/verify_stage7_exceptions.ps1`（16 断言，可重复故障注入）；`.trae/skills/project-handover/SKILL.md` 开发前构思说明规则。
- **状态**：阶段七验收**通过**（P0=0、P1=0，风险一致性抽样 100%，引用完整，密钥零泄露，并发 20 错误 0%）。验证结束后 8084/8085 命令行测试实例均已停止、端口已释放（遵循 DEC-032 预防规则，日常开发由 IDE 启动 8080）。**按要求停止，不部署云服务器**；阶段八/十待用户另行启动。

### DEC-034：AI 助手阶段八云服务器部署（2026-12-03）

- **需求**：将已通过阶段七验收（169/169，P0=0）的项目部署到 Linux 云服务器：部署前检查、服务器环境确认（不得假设配置）、Docker 容器化与 Compose 编排（稳定版本镜像、健康检查、资源限额、数据库不暴露公网）、Nginx 反代与 SSE、生产密钥环境变量化、数据库迁移与备份恢复演练、13 项上线检查、运维手册与回滚；不得虚构验证结果，无域名不得声称正式 HTTPS。
- **环境确认（实测，非假设）**：仓库 `http://106.53.194.250:90/202401020204/AllergyLLM.git`（自建 Git，端口 90）；服务器阿里云 ECS **101.37.241.65**，Alibaba Cloud Linux 3，2 vCPU / 1.8GB RAM / 40GB 磁盘（余 28GB），SSH 别名 `xiaomi-server`（root + 密钥，配置在本机 `~/.ssh/config`）；**该服务器同时承载 MiShop（80）与 TCM（8080/443）两个既有项目**，故采用增量共存方案：本项目容器 nginx 仅绑定 127.0.0.1:8090，宿主 nginx 以 `include snippets/yaoanjian.conf` 增量接入 `/yaoanjian/` 子路径（80 与 443 两个 server 块，原配置先备份，`nginx -t` 后 reload）。Docker CE 26.1.3 + Compose v2.27.0 本次安装；因 1.8GB 内存不足，新建 2GB swapfile（fstab 持久化，swappiness=10）。
- **方案与实现**：三容器编排（mysql:8.0.34 仅 internal 网络 / backend temurin-17 JRE / nginx:1.27-alpine 承载前端 dist），镜像按版本 tag（0.8.0）不用 latest；后端 **0.8.0**：引入 actuator（仅暴露 health）、删除 application.yml 的 JWT 默认密钥（缺失/过短启动失败）、新增 application-prod.yml（关 springdoc、文件日志 /app/logs、CORS 由 APP_CORS_ORIGINS 注入）；前端 vite/router/http/ai 支持 `VITE_BASE=/yaoanjian/` 子路径。内存策略：backend -Xmx448m SerialGC（限 768m）、MySQL buffer_pool 128M + perf-schema OFF（限 512m）、nginx 限 64m。生产密钥全部服务器端 openssl 新生成写入 `/opt/yaoanjian/.env`（600），仓库仅 `.env.example` 模板。
- **结果（全部真实执行）**：MySQL 首次初始化 schema → V002-V007 → 知识种子成功，**36 表**，知识数据与本地逐表一致（drug 139 / ingredient 203 / allergen 122 / ingredient_allergen 70 / RAG 101 文档 1185 分段），种子不含用户数据；生产账号 admin/demo 经注册 API 新建（强口令，不入文档），demo 青霉素过敏档案经 API 录入；reindex 1185 分段向量非空。公网上线检查 **16/16 通过**（`deploy/local/smoke-test.ps1`，明细 `docs/deployment/stage8_smoke_results.json`）：前端 132ms、登录 294ms、错误口令 40101、健康 UP 95ms、药品查询 125ms、DeepSeek 真实调用 fallback=False 1454ms、RAG hits=5/evidence=7 258ms、Agent 双工具+审计 1403ms、未登录 401、跨用户会话 404/档案 403、筛查 MATCHED/HIGH 151ms、SSE 6492B done 2070ms、HTTPS(-k) 200。备份 802556B + cron（30 3 * * *，7 日备+4 周备）；**独立库恢复演练通过**（8 张抽查表行数与生产逐一相等，演练库已删）；`deploy.sh rollback 0.8.0` 实际执行成功；日志密钥扫描 0 命中；共存服务回归 MiShop 80 / TCM 8080 / TCM 443 均 200。
- **问题与修复**：
  1. **BUG-023（P1）schema 漂移**：本地 drug 表 8 个说明书字段（full_name/english_name/image_url/usage_dosage/indications/contraindications/adverse_reactions/storage）历史上直接 ALTER 未纳入 schema.sql/迁移，生产初始化后缺失。修复：新增 `V007__drug_label_fields.sql`（information_schema 幂等加列 + knowledge_schema_version 登记），全列比对确认两侧一致。教训：**任何手工 DDL 必须同步落迁移脚本**。
  2. **BUG-024（P2）健康检查 shell 不兼容**：compose 健康检查用 `/dev/tcp` 探活，镜像默认 sh 为 dash 不支持，容器恒 unhealthy。修复：`["CMD","bash","-c","exec 3<>/dev/tcp/127.0.0.1/8080"]` 显式 bash。
  3. **BUG-025（P2）restore.sh 引号/参数传递**：mysql_exec 包装函数在管道下参数传递错误致演练建库失败。修复：直传 `mysql -uroot -p"$DB_ROOT_PASSWORD" "$@"` + 演练行数硬校验（不相等即失败）。
  4. 脚本迭代（非产品缺陷）：init-accounts.sh 提权 SQL 改 heredoc stdin；`docker compose exec -T` 会吞管道 stdin 需 `</dev/null`；Windows PS 5.1 管道传远程脚本需去 CR 且末行加注释防 CRLF 粘连。
- **已知限制（如实声明）**：无域名，HTTPS 复用宿主 TCM 自签名 IP 证书（浏览器不受信任，非正式域名 HTTPS）；未做 HTTP→HTTPS 强跳（80 与 MiShop 共存）；备份同盘无异地容灾；1.8GB 内存三项目共存（swap 已用约 1GB），并发容量面向课程演示；RAG 仍为本地哈希嵌入（BUG-022）；生产 DeepSeek Key 复用开发 Key，建议运营前更换。
- **交付物**：`deploy/`（backend/frontend Dockerfile、frontend/nginx.conf、nginx/host-yaoanjian.conf、docker-compose.prod.yml、.env.example、init/01-03、migrations/V002-V007、seed/knowledge_data.sql.gz、scripts/server-setup|deploy|backup|restore|healthcheck|init-accounts.sh、local/upload.ps1|smoke-test.ps1|stage8-verify.sh）；`docs/deployment/DEPLOYMENT_GUIDE.md`、`SERVER_OPERATIONS.md`、`DEPLOYMENT_CHECKLIST.md`（全勾选）、`DEPLOYMENT_ACCEPTANCE.md`、`stage8_smoke_results.json`；必读文档 SKILL.md 新增 §〇（仓库/服务器/部署形态/AI 开发路径固定事实）。
- **状态**：阶段八部署**实测验收通过**（16/16，P0=0，3 项部署缺陷全部修复回归）。本地提交 `9aac98b`（55 文件，含阶段七交付）在 `feature/stage-4-frontend`；**推送远程与 tag v1.0.0 待用户确认**。按要求阶段八结束后停止，不进入阶段九（文档与答辩）。

### DEC-035：用户实测反馈修复——SSE 收尾误报与意图路由劫持（2026-12-04）

- **需求**：用户浏览器实测（会话 289）反馈：① 完整回答后仍弹「流式连接意外结束」；②「每次吃芒果都会过敏 这是怎么回事」被回复「请告诉我药品名称」且误标「模型服务不可用」。按阶段七约定只修复与测试，不动架构、不部署。
- **构思说明（编码前已向用户说明）**：SSE 以终态事件（done/error）为完成标志，TCP 关闭不是错误；无药品的筛查追问需强意图或药品语境门槛；确定性路由直答与真实模型失败的警告必须区分。
- **实现**：
  1. **BUG-027（P1，前端）** `frontend/src/api/ai.js`：读流循环增加 `settled` 终态标记，收到 done/error 后连接正常关闭不再回调 onError；仅未收到终态就断开才提示「流式连接意外结束」/「连接中断」。
  2. **BUG-028（P1，后端）** `AgentOrchestrator`：新增 `SCREENING_STRONG_KW` 与 `DRUG_CONTEXT_KW`，无药品实体的筛查追问仅在强意图（筛查/风险/禁忌/能不能等）或药品语境（药/服用/胶囊等）下触发，其余放行 KNOWLEDGE_SEARCH+LLM；`buildWarning` 对 `directAnswer != null` 改提示「本次回答由平台确定性规则生成」，真实模型失败才提示「模型服务不可用」。前端 `AssistantView.vue` 横幅与「本地模板」标签同步去误导。
  3. 版本 0.8.0→**0.8.1**（pom.xml）。
- **验证（全部真实执行）**：`mvn test` **177/177**（新增 3 例：芒果问题走 KNOWLEDGE_SEARCH、药品语境仍追问且警告正确、强意图仍追问）；vitest **29/29**（新增 4 例流式收尾）；`npm run build` 通过（含生产子路径参数重建 dist）。真实接口（0.8.1 jar，8085，admin）：芒果问题 DEEPSEEK/fallback=false/KNOWLEDGE_SEARCH，如实回答证据不足不编造；「这个药会过敏吗」仍追问且警告无「模型服务不可用」；「阿莫西林胶囊能用吗」仍走 RISK_SCREENING；SSE 原始流 meta→delta*→done 完整后正常关闭（200/4004B/2495ms）。回归会话 290-293 已删除复核为 0，8085 进程已停（8080 留 IDE）。
- **状态**：本地修复完成，记录 `docs/testing/regression-2026-12-04.md`、BUG-027/028。**IDE 后端需重启加载 0.8.1；生产仍为 0.8.0 镜像，重新部署待用户确认**。

### DEC-036：AI 助手通用知识兜底（v0.9.0）+ CRAG 外部增强（v0.10.0）（2026-12-04）

- **需求**：用户实测「问芒果有哪些过敏原等库外科普问题，裸调 DeepSeek 能答，本系统却只答未收录」，提议 ① 本地检索不足时允许模型用通用知识作答再按护栏拼接输出；② 进阶引入 Corrective RAG（检索→质量评估→BAD 分支改写查询+外部搜索→合并证据→生成）；③ 外部搜索用免费网页抓取为基础源，失效时切换博查 API（用户提供 Key），并加单用户每日限额防恶意刷额度。
- **构思说明（编码前已确认）**：根因是阶段五防 M09（编造药品成分）的提示词把「药品事实不得编造」扩大为「一切知识不得输出」。方案分两步：v0.9.0 在 KNOWLEDGE_SEARCH 完全未命中且通过科普门禁（非药品语境、非个人档案意图）时切换 `generalKnowledge` 提示词允许科普回答，确定性护栏强制追加来源声明与「不含正式风险等级」声明，riskResult 恒为 null；v0.10.0 在同一 BAD 分支挂 WEB_SEARCH 工具，Bing 网页抓取（免费、无 Key）为基础源，失败自动切换博查 API（Key 仅环境变量），外部证据标 EXTERNAL/UNVERIFIED、永不进入规则引擎；限额 10 次/人/日 + 全局 200 次/日 + 30s 最小间隔，MySQL 条件 UPDATE 原子扣减。药品事实证据唯一（M09）、规则引擎风险权威两条红线不动。设计文档：`docs/ai-assistant/AI_GENERAL_KNOWLEDGE_DESIGN.md`、`AI_CRAG_FEASIBILITY_REVIEW.md`（DuckDuckGo 实测不可达故弃用，cn.bing 生产实测部分可用故为基础源）。
- **使用的技术与原理**：
  1. **CRAG（Corrective RAG）模式**：复用现有 RAG 质量评估节点（insufficientEvidence），BAD 分支做「查询改写→外部检索→内外证据合并→生成」，评估与分支全部确定性代码，不依赖模型自评。
  2. **提示词双路径**：`prompts.yml` 新增 `generalKnowledge` 场景（允许通用医学常识、禁止具体药品成分/剂量/禁忌断言、禁止绝对安全结论），`PromptRegistry` 注册；`AgentOrchestrator.buildMessages` 按 generalMode 选路。
  3. **确定性输出护栏**：代码层强制前缀来源声明 + 「本回答不包含正式风险等级」+ warning 未审核标注，模型输出不合规时兜底拼接，不信任模型自觉。
  4. **策略链外部检索**：`WebSearchProvider` 接口 + `BingHtmlSearchProvider`（JDK HttpClient 抓取 cn.bing HTML + 正则解析结果块，空壳页/验证码页确定性识别为失败）+ `BochaSearchProvider`（REST JSON，Key 环境变量注入）；`WebSearchService` 先做确定性查询改写（rewrite，科普问题补「过敏原」关键词），再顺序尝试各源、逐源审计（复用 `ai_tool_call_log`）、失败降级。
  5. **防滥用限额**：`ai_web_search_usage` 表（user_id+usage_date 唯一键，user_id=0 为全局行），`incrementIfBelow` 条件 UPDATE 原子扣减防并发超发；扣减失败回滚全局计数；DENIED 拒绝不计数、实际发起的搜索失败不返还（防超时刷额度）；30s 间隔用内存时间戳（重启清零可接受）。
  6. **answerSource 五态溯源**：RULE_ENGINE / KNOWLEDGE_BASE / LLM_GENERAL / LOCAL_TEMPLATE / EXTERNAL_AUGMENTED，V008 迁移给 `ai_conversation_message` 加 `answer_source` 列，SSE meta/done 与历史回读全链路携带；前端徽章区分「已审核/未审核」视觉。
- **文件清单（按目录）**：
  - `deploy/migrations/`：新增 `V008__answer_source_and_web_search.sql`（answer_source 列 + ai_web_search_usage 表）。
  - `backend/src/main/java/com/hnucm/allergy/agent/`：修改 `AgentOrchestrator.java`（通用知识分支/双提示词/护栏/answerSource/外部证据合并/PROFILE_KW 路由修复）、`AgentProperties.java`（generalKnowledgeEnabled）、`dto/AgentViews.java`（answerSource 字段）。
  - `backend/src/main/java/com/hnucm/allergy/agent/websearch/`：**新增包** 7 文件——`WebSearchProvider`（接口）、`BingHtmlSearchProvider`、`BochaSearchProvider`、`WebSearchService`（策略链+审计+证据）、`WebSearchQuotaService`（限额）、`WebSearchProperties`（配置）、`AiWebSearchUsage`（实体）。
  - `backend/src/main/java/com/hnucm/allergy/mapper/`：新增 `AiWebSearchUsageMapper.java`（ensureRow/incrementIfBelow/decrement）。
  - `backend/src/main/java/com/hnucm/allergy/conversation/`：修改 `AiConversationMessage.java`、`ConversationService.java`、`dto/ConversationViews.java`（answerSource 持久化与回读）。
  - `backend/src/main/java/com/hnucm/allergy/llm/`：修改 `PromptRegistry.java`（generalKnowledge 注册）。
  - `backend/src/main/resources/`：修改 `application.yml`（rag.web-search 配置块 + agent.general-knowledge-enabled）、`prompts.yml`（generalKnowledge 提示词）。
  - `backend/src/test/java/com/hnucm/allergy/agent/`：修改 `AgentOrchestratorTest.java`（+10 例）；**新增** `websearch/` 包 4 测试类（Quota 5 / Bing 5 / Bocha 5 / Service 7）。
  - `backend/`：`pom.xml` 版本 0.8.1→**0.10.0**；`.run/AllergyApplication.run.xml`（git 忽略）追加 WEB_SEARCH_API_KEY。
  - `frontend/src/views/`：修改 `AssistantView.vue`（msg__source 来源徽章五态 + answerSource 全链路 + 已审核/未审核样式）。
  - `frontend/src/components/assistant/`：修改 `EvidencePanel.vue`（EXTERNAL→「外部」、UNVERIFIED→「未审核」、无证据科普空态）与 `EvidencePanel.test.js`（+3 例）。
  - `frontend/src/api/`：修改 `ai.js`、`ai.test.js`（answerSource 透传）。
  - `scripts/`：新增 `verify_general_knowledge.ps1`（27 断言真实接口验证）。
  - `docs/ai-assistant/`：新增 `AI_GENERAL_KNOWLEDGE_DESIGN.md`、`AI_CRAG_FEASIBILITY_REVIEW.md`；`docs/testing/`：新增 `regression-2026-12-04-v0.10.md`。
- **踩坑记录**：
  1. **Spring 双构造器实例化失败**：Bing/Bocha Provider 各有测试用与生产用两个 public 构造器，Spring 报「No default constructor found」启动失败；给生产构造器加 `@Autowired` 显式指定后恢复。
  2. **「我的过敏原」被知识检索劫持**（本轮修复，BUG-029）：PROFILE_KW 未覆盖「我的过敏原」类表述而 KNOWLEDGE_SEARCH 的「过敏原」关键词先命中；新增 `isProfileIntent` 判定优先路由 PROFILE_ALLERGY。
  3. **博查 Key 有效但账户无余额**：真实调用 403，付费进阶源充值前不生效；策略链自动降级，Bing 基础源本机实测成功承载外部增强。
  4. **PS 5.1 验证脚本两坑**：`Invoke-RestMethod` 对无 charset 的 JSON 响应中文解码错误（改 curl.exe + UTF-8 文件）；`apply_patch` 编辑 ps1 后 UTF-8 BOM 丢失导致中文乱码（编辑后需重加 BOM）。首轮 5 个 FAIL 经 DB 取证全部为脚本缺陷，修正后 27/27。
- **验证（全部真实执行）**：`mvn test` **209/209**、vitest **32/32**、`npm run build` 通过；`verify_general_knowledge.ps1` **27/27 PASS**（8081 运行 0.10.0 jar）：芒果→EXTERNAL_AUGMENTED（BING_HTML SUCCESS 343ms）、花生 SSE 限流 DENIED 降级、我的过敏原→PROFILE_ALLERGY、虚构霉素维持拒答零外部检索、紧急 120 短路零工具、鸡蛋窗口外 SUCCESS、历史 answerSource 一致、配额 user 3/10 全局 3/200。明细 `docs/testing/regression-2026-12-04-v0.10.md`。
- **状态**：本地实现与验证完成，**未提交 Git、未部署**（生产仍 0.8.0）；IDE 8080 需 Rebuild 后重启加载 0.10.0；博查充值后付费兜底自动生效，无需改代码。

### DEC-037：AI 助手输出纪律 + 话题范围门禁 + 限额调整（v0.10.1）（2026-12-04）

- **需求（用户 17:30 实测反馈）**：① 问「常见过敏原有哪些」被答成个人档案清单，且回答叙述「本次工具结果只返回了你本人的过敏档案…」暴露内部机制、夹带无关档案内容；② 查不到时应只说「未查询到相关信息」，不得描述工具/检索/审核等内部实现；③ 限制只回答与过敏/药品可能相关的问题，但必须覆盖大白话（如「今天吃了芒果身体不舒服是为什么」）；④ 单用户每日外部搜索限额 10→**50**。
- **根因取证（先于修复）**：用户实测走的是 **IDE 8080 旧进程**（12:19 启动，早于 0.10.0 实现，运行 0.8.1 代码）。铁证：DB 会话 307 消息 623-628 的 `answer_source` 全为 NULL（0.10.0 起该字段必写）。「常见过敏原」被档案路由劫持在 0.10.0 已修（BUG-029），**用户需 IDE Rebuild 后重启才生效**；但提示词内部叙述泄露、无关内容夹带、话题门禁缺失、限额偏小在 0.10.0 中仍是真实问题，本轮 0.10.1 修复。
- **构思说明（编码前已确认）**：不引入新服务/新依赖，四层修改：① `prompts.yml` 四个场景（system/insufficient/agent/generalKnowledge）加输出纪律条款——只回答所问、禁止叙述工具/检索/审核机制、查不到统一「未查询到相关信息」、仅草稿待确认时才引导确认、未审核信息用「该信息尚未核实」、无关问题礼貌拒答；② `AgentOrchestrator` 在最终 KNOWLEDGE_SEARCH 兜底路由前加**确定性话题门禁**：宽词表 TOPIC_KW（过敏/症状/进食/身体/健康等口语词全覆盖）命中或「长度≤12 且含追问词」放行，否则 RULE_ENGINE 直答拒答文案，零工具零模型零外部额度消耗；③ 兜底/通用上下文措辞统一为「未查询到」（去「知识库/已审核证据」内部字眼），ChatService 基础问答同步；④ 限额默认 10→50（`WebSearchProperties` + `application.yml`）。安全红线不动：M09 药品事实证据唯一、规则引擎唯一风险权威、外部证据 UNVERIFIED 永不进引擎、未命中≠安全、来源与免责声明保留。
- **使用的技术与原理**：正则宽词表 + 短句追问豁免的确定性门禁（宁可放行交由提示词二次判断，不误伤口语化真实过敏提问）；提示词输出纪律 + 代码层兜底措辞双保险；限额为配置项（环境变量 `WEB_SEARCH_PER_USER_DAILY` 可覆盖），MySQL 原子扣减机制不变。
- **文件清单（按目录）**：
  - `backend/src/main/resources/`：修改 `prompts.yml`（四场景输出纪律）、`application.yml`（per-user-daily-limit 默认 50）。
  - `backend/src/main/java/com/hnucm/allergy/agent/`：修改 `AgentOrchestrator.java`（TOPIC_KW/FOLLOWUP_KW 门禁、renderGeneralContext 与 fallbackAnswer 措辞）。
  - `backend/src/main/java/com/hnucm/allergy/agent/websearch/`：修改 `WebSearchProperties.java`（perUserDailyLimit=50）。
  - `backend/src/main/java/com/hnucm/allergy/chat/`：修改 `ChatService.java`（本地兜底模板措辞「未查询到」）。
  - `backend/src/test/java/com/hnucm/allergy/agent/`：修改 `AgentOrchestratorTest.java`（+4 例：科普不劫持档案/口语症状过门禁/无关问题零工具拒答/短追问豁免；3 处断言措辞同步；toolFailure 用例问题改为话题内）。
  - `backend/src/test/java/com/hnucm/allergy/chat/`：修改 `ChatServiceTest.java`（兜底断言措辞）。
  - `backend/`：`pom.xml` 版本 0.10.0→**0.10.1**。
  - `scripts/`：修改 `verify_general_knowledge.ps1`（27→**35 断言**：+科普不劫持档案/无内部叙述/口语症状/无关拒答等 8 项）、`verify_ai_chat.ps1`（措辞断言 + **编码缺陷修复**：中文请求体 UTF-8 字节发送、响应 RawContentStream 手动 UTF-8 解码、SSE 请求体走 UTF-8 文件）。
  - `docs/testing/`：新增 `regression-2026-12-04-v0.10.1.md`。
- **踩坑记录**：
  1. **verify_ai_chat.ps1 首轮 12 FAIL 全为脚本编码缺陷**：PS 5.1 `Invoke-RestMethod` 用默认编码发送中文请求体（后端收到乱码问句→检索不足→引用为空），响应中文亦解码错误；改为 UTF-8 字节请求 + 手动解码响应 + curl 文件体后 **34/34 全过**，后端无回归。
  2. **话题门禁误伤旧测试用例**：`toolFailureIsHandledGracefully` 原用「天气怎么样」触发知识检索，门禁上线后该问题被确定性拒答（这正是新预期行为），用例问题改为话题内表述。
  3. 门禁词表设计取「宽进严出」：门禁只拦完全无关问题，边缘问题放行后由提示词范围条款二次判断，避免误伤大白话。
- **验证（全部真实执行）**：`mvn test` **213/213**（+4）；`verify_general_knowledge.ps1` **35/35 PASS**、`verify_ai_chat.ps1` **34/34 PASS**（8081 运行 0.10.1 jar）。实测「常见过敏原有哪些」→LLM_GENERAL 列出吸入/食入/接触/药物各类过敏原，零档案工具、零内部叙述；「今天吃了芒果身体不舒服是为什么」→正常分析芒果过敏/口腔过敏综合征/果酸刺激并提示就医信号；「帮我写一首关于春天的诗」→RULE_ENGINE 确定性拒答零工具。限额 50 由配置与单测核验（未真实耗尽 50 次）。前端本轮无改动（vitest 32/32 维持）。8081 验证进程已核对命令行后停止，8080 IDE 未触碰。明细 `docs/testing/regression-2026-12-04-v0.10.1.md`。
- **状态**：本地实现与验证完成，**未提交 Git、未部署**（生产仍 0.8.0）；**IDE 8080 需 Rebuild 后重启加载 0.10.1**（用户实测的档案劫持主因即旧进程）。

### DEC-038：外部检索改写与相关性门禁 + 症状回答红旗分层（v0.10.2）（2026-12-04）

- **需求（用户实测评审）**：问「俺刚刚吃了点西瓜 感觉身体不舒服」，回答方向正确但**外部证据 5 条全是「俺」的汉语字典释义**，RAG 检索严重错配；且缺红旗症状分层、缺关键追问、「西瓜本身并非高致敏水果」有弱化风险倾向。用户判定「部分符合，RAG 质量不合格，需重新检索和改写」。
- **根因取证（先于修复）**：DB 会话 334 消息 681/682（18:04），审计 log_id 183 实际检索词 `俺刚刚吃了点西瓜 感觉身体不舒服 过敏原`——旧改写只去标点+补「过敏原」，整句口语进 Bing 聚焦生僻字「俺」返回字典页；代码对结果不做相关性校验，5 条字典结果全 SUCCESS 注入证据面板。同会话「帮我写一个c语言代码」被话题门禁正确拒答（符合预期）。
- **构思说明（编码前已确认）**：不引入新依赖，三处修改：① `WebSearchService` 确定性改写 v2——FILLER 口语填充词正则剔除 + SUBJECT 领域主体词表（食物/接触物/症状/医学概念，长词在前）抽取，重组为关键词查询「西瓜 过敏 症状 原因」；抽不出主体词退回去填充词+补「过敏原」；② 相关性门禁——过滤后为空视为该源 FAILED（审计留痕）自动切下一源，全部失败降级纯通用知识回答，宁缺毋滥；③ `prompts.yml` generalKnowledge 加红旗分层强制条款、结尾追问 ≤2 项、禁弱化表述，字数 300→400。安全红线不动：外部证据 EXTERNAL/UNVERIFIED 永不进规则引擎、riskResult=null、M09 药品事实证据唯一、未命中≠安全。
- **使用的技术与原理**：零模型调用的确定性查询改写（词表抽取，可单测、可审计）；CRAG 检索质量评估的关键词级实现——门禁 v2 要求标题+摘要**必须命中医学领域词**（过敏/症状/不耐受/交叉反应/致敏/皮疹/荨麻疹/哮喘/瘙痒/腹泻/呕吐/休克/呼吸困难），问题含主体词时还须命中主体词或泛类目词（食物/水果/食品/饮食）；提示词行为约束 + 脚本断言双层核验。
- **文件清单（按目录）**：
  - `backend/src/main/java/com/hnucm/allergy/agent/websearch/`：修改 `WebSearchService.java`（FILLER/SUBJECT/DOMAIN/GENERIC 词表、rewrite v2、extractSubjects、filterRelevant v2、search 循环内过滤+FAILED 审计）。
  - `backend/src/main/resources/`：修改 `prompts.yml`（generalKnowledge 红旗分层/追问/禁弱化/400 字）。
  - `backend/src/test/java/com/hnucm/allergy/agent/websearch/`：修改 `WebSearchServiceTest.java`（改写 v2 断言 2 例替换旧改写用例、相关性门禁 5 例：字典过滤切源/混合保留/全无关 FAILED/品牌页过滤/泛科普保留）。
  - `backend/`：`pom.xml` 版本 0.10.1→**0.10.2**。
  - `scripts/`：修改 `verify_general_knowledge.ps1`（35→**40 断言**：+西瓜口语问题/红旗分层/无弱化/证据领域词/检索词抽取；审计读取改 curl+UTF-8；降级 warning 正则补「过于频繁」、字段修正 errorMessage）。
  - `backend/.run/`：新增本地辅助 `start-8081.ps1`（git 忽略目录，读 IDE 运行配置环境变量启动验证 jar，不含密钥明文）。
  - `docs/testing/`：新增 `regression-2026-12-04-v0.10.2.md`。
- **踩坑记录**：
  1. **门禁 v1 被同名品牌穿透**：首版「主体词或领域词」门禁下，Bing 对「西瓜 过敏 症状 原因」返回 4 条「西瓜视频」品牌页+1 条植物百科，仅含「西瓜」即放行（验证实测捕获）。收紧为 v2「医学领域词必须 + 主体词或泛类目词」后，该轮 Bing 结果全部被拦 → 审计 FAILED → **博查兜底 SUCCESS**，5 条证据全部为真实西瓜过敏医学科普页。
  2. **PS 5.1 审计中文解码**：Invoke-RestMethod 以 Latin-1 解码审计响应致检索词断言假 FAIL（39/40），改 curl+UTF-8 文件读取后通过。
  3. **脚本断言词表与后端文案 mismatch**：限流降级 warning 实为「外部检索请求过于频繁，请稍后再试。」，脚本正则只覆盖「暂不可用|额度」且误用 `.error`（后端字段 `errorMessage`）；DB 取证后端 warning 完整无缺，属脚本缺陷，修正后全绿。
  4. **博查状态变化**：0.10.0 验证时 403 无余额，本轮实测博查实际返回成功（芒果/西瓜问题均走通），付费兜底链路首次真实验证。
- **验证（全部真实执行）**：`mvn test` **219/219**（213→217→219）；`verify_general_knowledge.ps1` 最终轮 **40/40 PASS**（8081 运行 0.10.2 jar）。西瓜问题检索词「西瓜 过敏 症状 原因」、证据 5 条全部相关（大众养生网/三知健康/医联媒体/小荷健康等）、回答含红旗分层（呼吸困难/喉头紧缩/全身荨麻疹等→立即 120 或急诊）+ 追问（哪里不舒服/吃了多少）+ 无弱化表述；30s 限流 DENIED 降级 warning 完整。前端无改动（vitest 32/32 维持）。8081 验证进程已核对命令行后停止，8080 IDE 未触碰。明细 `docs/testing/regression-2026-12-04-v0.10.2.md`。
- **状态**：本地实现与验证完成，**未提交 Git、未部署**（生产仍 0.8.0）；**IDE 8080 需 Rebuild 后重启加载 0.10.2**。已知限制：词表启发式覆盖有限、门禁为关键词级非语义级、Bing 免费源质量不稳定（门禁拦截后自动切换）。

### DEC-039：回答话术信任修复 + 前端工具调用摘要移除（v0.10.3）（2026-12-04）

- **需求（用户实测奶茶场景）**：① 回答底部「工具调用 · PROFILE_ALLERGY 成功 / WEB_SEARCH 成功」摘要行暴露内部机制，要求去掉；② 正文「以下内容综合通用医学知识与外部网页检索（均未经平台知识库审核）」「本回答不包含正式风险等级…以规则引擎结果为准」等内部话术易失用户信任——正文只可自然提及用户过敏档案或权威机构/网站名，生活常识不提来源；③ 把「每次技术改进必须记录档案」写进 SKILL，让 agent 每轮自动遵守。
- **根因取证（先于修复）**：DB 会话 375 消息 766/768。`AgentOrchestrator.applyGeneralGuards` 对通用/外部回答强制注入来源前缀与「规则引擎」后缀，SSE 还先行推送前缀 delta；消息 768 实际 answerSource=KNOWLEDGE_BASE、仅调 PROFILE_ALLERGY，但模型模仿上一轮被注入的前缀，正文谎称「综合外部网页检索」。前端 `AssistantView.vue` 渲染 toolCalls 摘要行暴露工具名。
- **构思说明（编码前已确认）**：不引入新依赖。① 后端删前缀注入/SSE 前缀推送/generalPrefix 方法；保留「绝对安全」纠正护栏；仅当回答不含「不构成诊断」且不含「仅供参考」时追加中性免责「以上仅供科普参考，不构成诊断；症状持续或加重请及时就医。」；② `prompts.yml` 加来源纪律（正文禁内部字眼、禁复述历史话术、科普只提机构名、档案可直接说明、常识不提来源），红旗分层/追问/禁弱化/400 字保留；③ 前端删工具摘要行（ConfirmCard 与 warning 合规区保留）；④ SKILL 加 §1c 强制记录要求。合规红线不动：warning 区与证据 EXTERNAL/UNVERIFIED 徽章保留全部合规声明，规则引擎唯一风险权威、riskResult=null、M09 证据唯一、未命中≠安全。
- **使用的技术与原理**：把「合规声明」与「回答正文」职责分离——正文面向用户信任（自然语言、只提可信来源），合规披露集中在 warning 区与证据徽章（结构化、可审计）；消除注入文本被模型当行文范式模仿的多轮污染源；护栏从「强制注入」改为「缺失才补」的条件式兜底，模型自带免责时不重复。
- **文件清单（按目录）**：
  - `backend/src/main/java/com/hnucm/allergy/agent/`：修改 `AgentOrchestrator.java`（删 SSE 前缀推送块与 generalPrefix；applyGeneralGuards 改条件式中性免责）。
  - `backend/src/main/resources/`：修改 `prompts.yml`（agent 场景 +3 行来源纪律；generalKnowledge 来源纪律段 + 中性结尾）。
  - `backend/src/test/java/com/hnucm/allergy/agent/`：修改 `AgentOrchestratorTest.java`（2 例断言改为「无内部话术 + 中性免责」；新增 generalAnswerWithOwnDisclaimerGetsNoExtraSuffix）。
  - `frontend/src/views/`：修改 `AssistantView.vue`（删工具调用摘要行、toolCallsLine 函数、.msg__tools 样式）。
  - `backend/`：`pom.xml` 版本 0.10.2→**0.10.3**。
  - `scripts/`：修改 `verify_general_knowledge.ps1`（40→**41 断言**：芒果/SSE 断言改「中性免责 + 无内部话术」，西瓜段加负向断言）。
  - `backend/.run/`：修改本地辅助 `start-8081.ps1` 默认 jar 为 0.10.3（git 忽略）。
  - `.trae/skills/project-handover/`：修改 `SKILL.md`（§〇 第 6 条 + §1c 技术改进记录要求（强制）：每次改进后必须同步 DEVELOPMENT_LOG/BUG_TRACKER/CURRENT_CONTEXT/PROJECT_PROGRESS/docs/testing）。
  - `docs/testing/`：新增 `regression-2026-12-04-v0.10.3.md`。
- **踩坑记录**：
  1. **注入文本成为多轮污染源**：强制前缀不仅当轮生硬，还会被模型在后续轮次模仿——消息 768 未走外部检索却自称「综合外部网页检索」。删注入源头 + 提示词「不复述历史话术」双管齐下；历史旧回答仍带前缀，偶发模仿需观察。
  2. **测试用例误复制**：编辑 AgentOrchestratorTest 时一次 apply_patch 误复制 quotaDenied 用例开头 3 行，已清除，本轮 220/220 验证无残留。
- **验证（全部真实执行）**：`mvn test` **220/220**；前端 vitest **32/32**、`npm run build` 通过；`mvn package` 产出 0.10.3 jar；`verify_general_knowledge.ps1` **41/41 PASS**（8081 运行 0.10.3 jar）。实测：芒果→EXTERNAL_AUGMENTED（BOCHA SUCCESS）、常见过敏原→LLM_GENERAL 精确科普、鸡蛋窗口外 SUCCESS、西瓜检索词「西瓜 过敏 症状 原因」+ 证据全相关 + 红旗分层；虚构霉素拒答/急症 120 短路/话题门禁均维持。SQL 扫描 message_id>=770 回答正文内部话术命中 **0 条**，warning 列合规声明完整。8081 进程核对命令行后停止，8080 IDE 未触碰。明细 `docs/testing/regression-2026-12-04-v0.10.3.md`。
- **状态**：本地实现与验证完成，**未提交 Git、未部署**（生产仍 0.8.0）；**IDE 8080 需 Rebuild 后重启加载 0.10.3**。已知限制：合规声明移至 warning 区与证据徽章（刻意保留）；模型偶发模仿历史话术需观察。

### DEC-040：服务器错误排查 + 导航点击震动移除（2026-12-05）

- **需求（用户反馈）**：① IDE 运行的后端访问网站报「服务器错误」，要求定位修复；② 导航栏点击反馈去掉震动；③ 构思前端可丰富方案（仅构思，待用户确认后实施）。
- **排查取证（服务器错误）**：当前 IDE 后端 PID 1708 于 2026-12-05 13:31 启动（JDK ms-21.0.12.1，classpath `target\classes`），8080；前端 Vite（node PID 40072）实际端口 **5173**（`vite.config.js` 默认值，文档中 5199 为过期信息）。全量真实接口验证约 28 项全部通过：双账号登录、users/me、profiles/7 及子资源、drugs 搜索/registry/详情、allergens、screenings 列表+新建（screeningId=24 MATCHED/HIGH）、advice 生成（adviceId=7 SUCCESS）、family、assistant/status、ai/status、conversations（total=91）与 375/378/384/385 消息回读、agent/tools/audit、agent/chat 三例（成分→KNOWLEDGE_BASE；常见过敏原→LLM_GENERAL 无内部前缀=0.10.3 指纹确认；阿莫西林+profileId7→riskResult HIGH）、SSE stream（meta/delta/done 完整）、rag/status、knowledge/drugs、admin/stats/users/drugs/agent-audit。DB 当日记录全本轮测试且全 SUCCESS。**根因判断**：报错来自 13:31 重启前的旧 IDE 进程（12-04 Maven 重建 0.10.3 后旧 JVM 类过期/混载），用户当日重启已加载 0.10.3，问题消失；本轮未修改后端代码。旧进程报错堆栈未捕获（进程已被替换），复发时需保留 IDE 控制台日志。
- **构思方案（导航震动）**：根源为 `ledger.css` 的 `@keyframes nav-tap`（translateX ±1.5px 左右抖动）挂在 `.nav__link:active, .admin-nav__link:active`。删除整个 keyframes 块，`:active` 改为 `opacity: 0.72;`——保留轻按视觉反馈但不位移。不引入依赖，不改组件结构；全仓复核无 nav-tap 残留、移动端 tabbar 本无抖动、无 `navigator.vibrate`。
- **使用的技术与原理**：CSS 按压态反馈从位移动画改为透明度变化，避免布局抖动对医疗工具类界面的干扰；纯样式改动，HMR 即时生效。
- **文件清单（按目录）**：
  - `frontend/src/styles/`：修改 `ledger.css`（删 nav-tap keyframes；`:active` 改 opacity 0.72）。
  - `docs/testing/`：新增 `regression-2026-12-05-nav-tap.md`（服务器错误排查结论 + 接口清单 + BUG-042 回归）。
  - `docs/project-management/`：DEVELOPMENT_LOG（本条）、BUG_TRACKER（BUG-042 + 变更记录）、CURRENT_CONTEXT（A/I 节 + 修正 5199→5173）、PROJECT_PROGRESS（功能/里程碑表）。
- **验证（真实执行）**：vitest **32/32**；`npm run build` 通过（2323 modules，30.71s，仅既有大包提示）；5173 dev server HMR 生效。后端版本保持 **0.10.3** 不变（纯前端改动，pom 未动）。
- **状态**：本地完成并验证，**未提交 Git、未部署**（生产仍 0.8.0）。前端丰富方案已构思待用户确认，未实施。

### DEC-041：前端丰富方案 1/3/4/6 实施（会话搜索导出 + 反应时间线 + 成分关系图 + 骨架屏，2026-12-05）

- **需求（用户确认）**：用户从 DEC-040 构思的前端丰富方案中选定 4 项实施：① 会话搜索与导出；③ 过敏反应时间线；④ 药品成分关系图；⑥ 骨架屏。纯前端改动，不动后端与数据库，后端版本保持 **0.10.3**。
- **构思方案（按 SKILL §1b 已输出并经用户"先构思 然后完成1 3 4 6"确认）**：
  1. 会话搜索导出：历史抽屉加标题关键词过滤（computed，大小写不敏感）；导出为 Markdown 文件（Blob + a.download），内容含标题/导出时间/角色+时间+正文/风险摘要（riskTagText）/warning 合规声明/免责脚注；过滤 streaming 与空消息，**不含 toolCalls 内部工具明细**（防项目信息暴露红线）。
  2. 反应时间线：RecordsView 反应日志块加「列表/时间线」切换；新组件 ReactionTimeline 复用 utils/risk 的 severityMeta/formatDate，severity 色点 HIGH红/MEDIUM琥珀/LOW绿/UNKNOWN灰，编辑删除沿用 openReaction/removeReaction 与 canEdit 权限。
  3. 成分关系图：DrugDetailView 药品→成分→过敏原三列关系图，ECharts GraphChart（echarts/core tree-shake，仿 AdminStatPie）；数据来自已有接口 `GET /knowledge/ingredients/{id}/allergens`（新增前端 api 封装 listIngredientAllergens）；**只展示 reviewStatus=APPROVED 关联**，活性成分优先取前 10 个成分、每成分前 6 个过敏原（utils/ingredientGraph 纯函数），Promise.allSettled 并行拉取、全部失败降级"仅展示成分"；无 APPROVED 关联提示"未收录已审核关联。未查询到关联不等于安全"；常驻"正式风险以筛查为准"。
  4. 骨架屏：新组件 SkeletonBlock（variant=lines/table/detail/chat + rows），复用全局 .skeleton__line shimmer 动画；替换 CommonDrugsView 药库加载、DrugDetailView 详情加载、AssistantView 历史消息与历史抽屉加载的文字提示。
- **使用的技术与原理**：Vue 3 Composition API（computed 过滤、ref 状态）；ECharts 按需注册（GraphChart+TooltipComponent+CanvasRenderer，layout:'none' 手工三列布局避免力导抖动）；Markdown 导出走浏览器 Blob 下载无需后端；骨架屏纯 CSS shimmer。风险权威红线不变：关系图与导出仅整理信息，不产生风险结论。
- **文件清单（按目录）**：
  - `frontend/src/utils/`：新增 `conversationExport.js`、`conversationExport.test.js`（4 用例）、`ingredientGraph.js`、`ingredientGraph.test.js`（4 用例）。
  - `frontend/src/components/`：新增 `ReactionTimeline.vue`、`ReactionTimeline.test.js`（3 用例）、`IngredientGraph.vue`、`SkeletonBlock.vue`。
  - `frontend/src/api/`：修改 `index.js`（新增 listIngredientAllergens）。
  - `frontend/src/views/`：修改 `AssistantView.vue`（导出按钮/历史搜索/骨架屏 + exportConversation/filteredConversations/loadingConversations）、`RecordsView.vue`（视图切换 + ReactionTimeline 接入）、`DrugDetailView.vue`（IngredientGraph 接入 + loadRelations + 骨架屏）、`CommonDrugsView.vue`（表格骨架屏）。
  - `docs/testing/`：新增 `regression-2026-12-05-frontend-enhancements.md`。
  - `docs/project-management/`：DEVELOPMENT_LOG（本条）、BUG_TRACKER（变更记录）、CURRENT_CONTEXT（A/I 节）、PROJECT_PROGRESS（功能/里程碑表）。
- **踩坑记录**：① 分段编辑 Vue 大文件时模板先行引用了未定义的组件/函数（SkeletonBlock/historyKeyword 等），中间态无法编译，须在同一轮内补全 script 后再构建验证；② 全局 `.skeleton__line` 是 span 行内元素且 nth-child 有缩宽规则，SkeletonBlock 内需要 scoped 覆盖为块级/等宽才能成形。
- **验证（真实执行）**：前端 vitest **43/43**（基线 32 + 新增 11：conversationExport 4、ingredientGraph 4、ReactionTimeline 3）；`npm run build` 通过（2331 modules，27.32s，仅既有大包提示）；5173 dev server HMR 生效。后端未改动，pom 不动，版本保持 0.10.3。
- **状态**：本地实现与验证完成，**未提交 Git、未部署**（生产仍 0.8.0）。已知限制：未做浏览器端人工实测（仅单测+构建验证），ECharts 关系图与导出下载的页面实际表现待用户浏览器确认；关系图仅覆盖已有 APPROVED 关联数据，数据缺乏时显示空态提示。

### DEC-042：全站页面标题说明性小字移除（2026-12-05）

- **需求（用户反馈，附用药记录页截图）**：把每个页面主标题下的说明性小字删除（示例「这次用药，后来怎么样了」下方的副文）。纯前端文案删除，不动逻辑、接口与后端（保持 **0.10.3**）。
- **构思方案**：全仓扫描定位同类文案，共 12 处标题副文 + 2 处侧栏说明：① 用户端 6 页——SearchView lede-sub、RecordsView rec-sub、CommonDrugsView lede-sub、DrugDetailView lede-sub、AssistantView 页头 p 与首页 home__desc、LoginView login-sub；② 管理端 6 页 admin-sub（Overview/Drugs/Users/Rules/Reference/Medications）；③ RecordsView 侧栏「复诊摘要」功能说明与「统计窗口为最近 90 天…」注释（截图中标出的同类小字）。同时删除随之失效的 scoped/全局死样式（.lede-sub/.rec-sub/.side-body/.login-sub 含媒体查询/.home__desc/admin.css .admin-sub）。
- **刻意保留（红线核对）**：ConsentView 同意书法定告知文案（个保法单独同意说明）、各处空态提示（如「还没有用药记录」）、只读共享提示、CandidatesView 规格选择安全提示、SearchView 输入 hint、ResultView 与助手的合规免责/「未命中不等于安全」文案、eyebrow 与数据 meta 行。删除的均为描述应用功能/机制的装饰性文案，无合规信息损失；「复诊摘要」按钮实际不含身份信息的行为不变。
- **使用的技术与原理**：仅删除 Vue 模板段落与对应 CSS 规则，无组件结构与逻辑改动；HMR 即时生效。
- **文件清单（按目录）**：
  - `frontend/src/views/`：修改 SearchView、RecordsView、CommonDrugsView、DrugDetailView、AssistantView、LoginView（删标题副文/侧栏说明 + 死样式）。
  - `frontend/src/views/admin/`：修改 AdminOverviewView、AdminDrugsView、AdminUsersView、AdminRulesView、AdminReferenceView、AdminMedicationsView（删 admin-sub）。
  - `frontend/src/styles/`：修改 admin.css（删 .admin-sub）。
  - `docs/testing/`：新增 `regression-2026-12-05-copy-cleanup.md`。
  - `docs/project-management/`：DEVELOPMENT_LOG（本条）、BUG_TRACKER（变更记录）、CURRENT_CONTEXT（A/I 节）、PROJECT_PROGRESS（功能/里程碑表）。
- **验证（真实执行）**：rg 全仓复核 lede-sub/rec-sub/admin-sub/login-sub/home__desc/side-body 残留 **0 处**；vitest **43/43**；`npm run build` 通过（2331 modules，30.75s，各视图 CSS 体积下降，仅既有大包提示）；5173 HMR 生效。后端未改动。
- **状态**：本地完成并验证，**未提交 Git、未部署**（生产仍 0.8.0）。已知限制：未做浏览器人工实测，页面留白观感待用户确认。

### DEC-043：AI 助手身份净化 + 管理端对话审计与定期清理（2026-12-05）

- **需求（用户反馈，附助手回答截图）**：① 删除用户端每次对话的「通用知识 · 未审核」等来源徽章与「本题无知识库证据…」琥珀提示框，warning 中「未经平台知识库审核/外部网页检索/额度」等内部话术不再展示，让助手符合面向普通用户的身份定位；② 管理端新增用户与 AI 助手的对话记录页，调用检索工具时须标注检索了哪些知识，数据存云数据库（MySQL），定期自动清理。
- **构思方案（经用户确认）**：用户端只做展示层净化，answerSource/evidence/审核状态等审计字段照常落库；红线保留——基础免责、「本次未调用正式风险筛查服务…」、「知识库证据不足：未命中不等于安全。」、注入/确定性规则提示、RiskResultCard、证据列表及单条来源「未审核」小标。管理端复用既有三表（ai_conversation / ai_conversation_message / ai_tool_call_log），**无表结构变更、无新迁移**：新只读审计接口（会话分页含用户名、消息回读含证据/工具/来源/完整 warning、工具审计含检索词）+ 前端「对话审计」页（菜单 07）+ Spring `@Scheduled` 每日 03:30 清理超期数据（默认保留 90 天，`app.audit.*` 可配置）+ 管理员手动清理接口。
- **使用的技术与原理**：后端 Spring Boot `@EnableScheduling` + cron 定时任务按 created_at/updated_at 删除超期三表数据（保留天数 clamp≥1）；审计接口走 `/api/admin/ai/**`（安全配置已限定 ADMIN 角色）；MyBatis-Plus 分页 + 用户名 join；JSON 快照列（evidence/citations/tool_calls/risk_result）用 ObjectMapper 反序列化回读。前端新增 `utils/warningText.js` sanitizeWarning 对历史旧 warning 做固定整句过滤（6 类旧话术 + 个人限额 `\d+ 次/日` 正则），新消息后端源头已不再产生这些话术。
- **文件清单（按目录）**：
  - `backend/src/main/java/com/hnucm/allergy/agent/`：修改 `AgentOrchestrator.java`（删 webNote/Prepared.webSearchNote/buildWarning 未审核与外部检索话术拼接）；新增 `AdminConversationService.java`、`AdminConversationController.java`（conversations/messages/tools/audit-policy/cleanup 五接口）、`AiAuditCleanupService.java`（@Scheduled + 可配置保留策略）。
  - `backend/src/main/java/com/hnucm/allergy/`：修改 `AllergyApplication.java`（@EnableScheduling）。
  - `backend/src/main/resources/`：修改 `application.yml`（app.audit.retention-days/cleanup-enabled/cleanup-cron，环境变量 AI_AUDIT_*）。
  - `backend/`：修改 `pom.xml`（0.10.3→**0.10.4**）；`.run/start-8081.ps1`（git 忽略，默认 jar 改 0.10.4）。
  - `backend/src/test/java/com/hnucm/allergy/`：修改 `agent/AgentOrchestratorTest.java`（4 处 warning 断言改 doesNotContain）；新增 `agent/AiAuditCleanupServiceTest.java`（5 例）、`agent/AdminConversationServiceTest.java`（5 例）、`admin/AdminConversationAccessControlTest.java`（3 例：401/403/200）。
  - `frontend/src/utils/`：新增 `warningText.js` + `warningText.test.js`（5 例）。
  - `frontend/src/views/`：修改 `AssistantView.vue`（删来源徽章/SOURCE_LABELS/样式，warning 经 sanitizeWarning）；新增 `admin/AdminConversationsView.vue`（过滤分页 + 抽屉详情：消息/证据「检索到的知识」/工具 chips 含检索词/完整 warning + 手动清理）。
  - `frontend/src/components/assistant/`：修改 `EvidencePanel.vue`（删琥珀提示框与 answerSource prop）及其 test.js（改断言不渲染）。
  - `frontend/src/`：修改 `router/index.js`（admin conversations 路由）、`components/AdminLayout.vue`（菜单 07 对话审计）、`api/index.js`（5 个 admin 审计 API）。
  - `scripts/`：新增 `verify_admin_ai_audit.ps1`（真实接口验证 33 断言）。
  - `docs/testing/`：新增 `regression-2026-12-05-admin-ai-audit.md`。
  - `docs/project-management/`：DEVELOPMENT_LOG（本条）、BUG_TRACKER（变更记录）、CURRENT_CONTEXT（A/B/I 节）、PROJECT_PROGRESS（功能/里程碑表）。
- **踩坑记录**：① **mvn 不在 PATH**（login shell 也没有），命令行构建须用 IDEA 内置 Maven：`$env:JAVA_HOME="C:\Users\tom\.jdks\ms-17.0.19"; $env:Path="$env:JAVA_HOME\bin;$env:Path"` 后在 backend 目录 `& "D:\java\ide\IntelliJ IDEA 2026.2.1\plugins\maven-plugin\lib\maven3\bin\mvn.cmd" -q test`；② KNOWLEDGE_SEARCH 审计参数字段是 `question` 而非 WEB_SEARCH 的 `query`——验证脚本首轮 32/33（检索词断言取错字段），前端 toolQuery 解析同样漏了 question 会退化显示原始 JSON，两处同步补上后 33/33；③ PS 5.1 中含中文的 .ps1 必须带 UTF-8 BOM 才能正确执行（apply_patch 产出无 BOM，需机械补写 BOM）。
- **验证（真实执行）**：后端 `mvn -q test` **233/233**（基线 220 + 新增 13）；前端 vitest **48/48**（基线 43 + warningText 5）、`npm run build` 通过；`mvn -q -DskipTests package` 产出 `allergy-platform-0.10.4.jar`。8081 真实接口 `scripts/verify_admin_ai_audit.ps1` **33/33 PASS**：管理员/普通用户登录、audit-policy 90 天/开启、未登录 401、普通用户访问审计与清理均 403、芒果科普 warning 无未审核/外部检索/限额话术且保留免责与「未命中不等于安全」、审计列表 username 过滤、消息回读 answerSource/warning/证据条数/工具摘要与实时回答一致、KNOWLEDGE_SEARCH 检索词「芒果有哪些过敏原」留痕、手动清理 cutoff=2026-09-06（90 天前）删除 0 条且近期会话/消息完好。测试会话 391/392 已软删除；8081 进程核对命令行后停止。
- **状态**：本地实现与验证完成，**未提交 Git、未部署**（生产仍 0.8.0）。已知限制：① 定时清理的 cron 触发未在真实环境等到 03:30 验证（清理逻辑经手动接口与单测覆盖）；② 管理端审计页未做浏览器人工实测（接口层已全量验证）；③ 验证时 8080/5173 均未运行，IDE 需 Rebuild 后重启加载 0.10.4。

### DEC-044：知识库数据丰富 + 药品图片补齐 + 权威规则批量审核（2026-12-05）

- **需求（用户提供新博查 Key 授权爬取核验）**：系统很多药品没有图片、常见科普知识未存储导致「常见过敏原有哪些」等简单问题答不出；要求丰富审核过的 RAG 科普知识、知识图谱（成分/规则）与药品基础信息。用户明确调整：**有权威证明的直接审核通过**（不必全部留 PENDING）。Key 仅存 `backend/.run/dec044.env.json`（git 忽略），不入仓库/文档/日志。
- **构思方案（经用户确认）**：纯数据丰富，不改业务代码、无表结构变更（后端保持 **0.10.4**）。① 盘点 139 药中缺成分的 117 药与 39 个无图药；② 复方组成用博查多源核验（证据落盘），新建缺失成分与药-成分关联；③ 规则按证据分级——DIRECT 类教科书级药理分类（青霉素/头孢/NSAID/喹诺酮/大环内酯等）直接 APPROVED，含糊 CROSS/RELATED 留 PENDING；④ 依据公开权威资料（中国药典2020、WHO/IUIS、WAO、EAACI/NIAID、中华医学会变态反应学分会共识）**平台整理撰写** 15 篇过敏科普（不复制来源正文），走 RAG 上传+审核入库；⑤ 图片用 NLM DailyMed 公开 REST API 按药名+剂型匹配下载标签图（350ms 限速，前端既有「非本药实拍」免责标注）。
- **使用的技术与原理**：Node 24 原生 fetch 走管理端 API（幂等脚本，失败可重跑）；RAG 上传 multipart rawText 免文件、审核 PUT review；图片匹配 v1 按 baseKey（去盐/去剂型）+剂型关键词打分，顺势疗法药宽松 contains；修正脚本 v2 改「括号内活性成分单一判定 + 排除 NON- 前缀陷阱」；SQL 仅更新 `drug.image_url`。风险权威红线不变：PENDING 不进风险判定，规则引擎唯一权威。
- **文件清单（按目录）**：
  - `scripts/`：新增 `_dec044_plan.json`（87 成分/201 关联/60 批准/18 新规则/15 科普/39 图片目标）、`enrich_knowledge_2026.mjs`、`dec044_knowledge_source.sql`、`knowledge-2026/01~15-*.txt`（15 篇科普原文）、`fetch_images_dec044.mjs`、`fix_images_dec044.mjs`（drug 9 误配修正 + drug 3 胶囊重抓）、`verify_dec044_search.mjs`、`verify_dec044_agent.mjs`；执行产物 `_dec044_enrich_result.json`、`_dec044_bocha_results.json`、`_dec044_bocha_digest.txt`、`_dec044_image_manifest.json`、`_dec044_image_updates.sql`、`_dec044_counts.txt`、`_dec044_rag_eval_results.json`、`_dec044_search_check.json`、`_dec044_agent_check.json`。
  - `frontend/public/img/drugs/`：新增 **38 张 jpg**（DailyMed 标签图，静态资源，源码未改）。
  - `docs/testing/`：新增 `regression-2026-12-05-knowledge-enrichment.md`。
  - `docs/project-management/`：DEVELOPMENT_LOG（本条）、BUG_TRACKER（BUG-043 + 变更记录）、CURRENT_CONTEXT（头部/A/H/I 节）、PROJECT_PROGRESS（功能/更新记录）。
- **数据结果（真实执行，失败 0）**：成分 **203→290**（+87）、药-成分关联 **19→220**（+201，有成分药 133/139）、规则 APPROVED **3→78**（60 既有批准 + 15 新建批准）、PENDING **10**（7 旧 + 3 新：水杨酸 RELATED、格列吡嗪/格列美脲 CROSS）、RAG APPROVED 文档 **101→116**（+15 科普）、分段 **1185→1230**、知识来源 **160**（+source 163 科普汇编 MANUAL_REVIEW）；**drug 146 开塞露数据缺陷修复**（BUG-043：适应症/用法误存英文滴眼液文本 → 博查多源核验后甘油灌肠内容 + 甘油 ACTIVE 52.8-58.3%w/w 关联）；图片 39 目标 → **38 成功 / 1 未匹配**（drug 211），`drug.image_url` 分布 **jpg 101 / svg 37 / 无图 1**。
- **踩坑记录**：① 宽松 contains 匹配把「NON-ASPIRIN（对乙酰氨基酚）」误配给 ASPIRIN 81 MG（drug 9）——成分名子串陷阱，修正脚本按活性成分单一判定+排除 NON- 前缀重抓，并人工看图核实；② drug 3 布洛芬缓释胶囊首轮 100 候选无一匹配（剂型过滤过严），按 CAPSULE 剂型定向重抓成功；③ PS 5.1 中文 SQL 输出需 `Out-File -Encoding utf8` 再读，直接管道会乱码。
- **验证（真实执行）**：RAG 固定测试集 `evaluate_rag.ps1` **20/20**（Recall@5=1.0、MRR=1.0、P95=744ms，无回归）；新科普检索 `verify_dec044_search.mjs` **5/5**（常见过敏原/芒果/牛奶vs乳糖/急救/口腔过敏综合征全部命中新文档）；Agent 端到端 `verify_dec044_agent.mjs` **9/9**——「常见过敏原有哪些」「芒果有哪些过敏原」均 **KNOWLEDGE_BASE**（不再拒答/走外部增强）、青霉素档案→阿莫西林仍 MATCHED/HIGH、**青霉素V钾片命中新批准规则 MATCHED/HIGH**（screeningId 26）；图片 5173 访问 HTTP 200、drug 3/9 人工看图核实。测试会话 394/395 已删除。
- **状态**：本地数据丰富完成并验证，**未提交 Git、未部署**（生产仍 0.8.0，不含本轮数据）。已知限制：① 6 个顺势疗法 US 药（200/201/210/211/215/226）无成分/规则映射（无标准过敏原映射依据），211 也无图；② 37 个中文药仍 SVG 占位图；③ 10 条含糊 CROSS/RELATED 规则留 PENDING 待人工审核；④ `verify_general_knowledge.ps1` 的芒果/常见过敏原旧断言（预期 LLM_GENERAL）因科普入库改走 KNOWLEDGE_BASE，属预期改善，脚本待下轮同步；⑤ 未做浏览器人工实测。

### DEC-045：国内药品占位图与缺失字段补全（博查付费搜索 + openFDA，2026-12-05）

- **需求（用户授权付费搜索）**：国内药品很多使用占位图，要求用付费搜索引擎补全所有未填和使用占位的字段（包括图片），并更新记录 AI 助手 RAG 知识库的 md 文档。延续 DEC-044 授权「有权威证明的直接审核通过」。博查 Key 仍仅存 `backend/.run/dec044.env.json`（git 忽略），不入仓库/文档/日志。
- **构思方案（经用户确认）**：数据丰富为主 + 一处前端小修，后端保持 **0.10.4**、无表结构变更。① 中文占位药走博查图片搜索抓公开商品图，下载到 `frontend/public/img/drugs/cn-{id}.jpg`，**每张人工看图复核**（厂商/批准文号/剂型必须与 DB 一致），判错删文件保留占位；② CN 药 1/2/3/184 五说明书字段+英文名依博查多源证据补全（179 补英文名；184 限定优泌林R 常规型，可静注是 R 特性）；③ 36 个 US 药按 openFDA 标签只补空字段（厂商归一化匹配才采用；顺势疗法药加「FDA 未评估疗效」声明；OTC 无禁忌段用 Warnings 段加前缀；规格仅单一剂量时填）；④ 4 篇 CN 说明书走 RAG 上传+审核（sourceId=29，DRUG_LABEL，version 2.0）；⑤ 前端图片来源标注按 cn- 前缀区分博查/DailyMed/占位（BUG-044）。
- **使用的技术与原理**：Node 24 原生 fetch（博查图片搜索 API + openFDA drug/label API + 管理端 API），幂等脚本只补空字段、RAG 按标题去重可重跑；图片判定以人工看图为准（manifest ok:true 不等于正确），来源 URL 落盘可追溯；SQL 仅更新 `drug.image_url`。医疗红线：证据缺失一律留空登记限制，不编造；规则引擎风险权威不变。
- **文件清单（按目录）**：
  - `scripts/`：新增 `dec045_bocha_image_probe.mjs`、`dec045_fetch_cn_images.mjs`、`dec045_text_probe.mjs`、`dec045_openfda_probe.mjs`、`enrich_drugs_dec045.mjs`、`_dec045_finalize_images.mjs`、`_dec045_openfda_fix.mjs`、`dec045-labels/drug1-amoxicillin.md` 等 4 篇说明书；执行产物 `_dec045_image_manifest.json`（27 ok / 11 判错，含来源 URL）、`_dec045_image_updates.sql`（已执行）、`_dec045_text_digest.txt`、`_dec045_storage_digest.txt`、`_dec045_openfda_evidence.json`、`_dec045_openfda_fix.json`（drug 6/211 品牌错配修正）、`_dec045_enrich_result.json`（失败 0）。
  - `frontend/public/img/drugs/`：新增 **27 张 cn-*.jpg**（博查公开商品图，人工复核）。
  - `frontend/src/views/`：`DrugDetailView.vue`（imgSourceNote computed 三态来源标注；api-note 条件改 `startsWith('openFDA')`，BUG-044）。
  - `docs/ai-assistant/`：AI_RAG_DESIGN.md（§4.6/§7/§15 计数 120 文档/1245 分段/160 来源）、AI_ASSISTANT_HANDOVER.md（数据规模行）、AI_GENERAL_KNOWLEDGE_DESIGN.md（背景计数注明已扩充）。
  - `docs/testing/`：新增 `regression-2026-12-05-cn-drug-enrichment.md`。
  - `docs/project-management/`：DEVELOPMENT_LOG（本条）、BUG_TRACKER（BUG-044 + 变更记录）、CURRENT_CONTEXT、PROJECT_PROGRESS。
- **数据结果（真实执行，失败 0）**：图片 38 目标 → **27 张写库 / 11 判错保留占位**，`drug.image_url` 分布 **jpg 128 / svg 10 / 无图 1**（211）；139 药英文名/用法用量/适应症/禁忌空字段全部 **归零**；不良反应空 **31**、贮藏空 **27**（OTC 标签无对应段落，不编造）、规格空 **18**（多成分/无单剂量）；RAG APPROVED 文档 **116→120**（+4 说明书）、分段 **1230→1245**、来源 **160**。
- **踩坑记录**：① 博查图搜索返回大量**厂商错配图**（134 赤峰赛特莱≠东北制药、179 南昌济生≠江西民济、190 广东恒健≠北京益民）与**非药品图**（148 保健食品、149 招标广告），必须逐张人工看图核对厂商/批准文号，机器 manifest 成功不等于正确；② 151 藿香正气**水剂含酒精 vs 口服液不含酒精**是医疗关键差异，选图必须对上 DB 剂型与批准文号；③ openFDA 首轮 drug 6/211 证据品牌错配，重查修正后才写库；④ 前端 `endsWith('.jpg')` 一律标 DailyMed 会把博查图错标（BUG-044），来源标注必须跟图片实际出处走；⑤ `labelVersion` 存量值为 `'openFDA:fetch'`，全等比较 `'openFDA'` 导致提示永不显示。
- **验证（真实执行）**：RAG 固定测试集 `evaluate_rag.ps1` **20/20**（Recall@5=1.0、MRR=1.0、P95=793ms、Max=799ms，无回归）；前端 vitest **48/48**、`npm run build` 通过；5173 访问 cn-101.jpg / cn-151.jpg 均 HTTP 200；DB 计数核对 cn 图 27 与本地文件一一对应、jpg 128/svg 10/无图 1、RAG 120/1245/160。后端零代码改动，`mvn test` 未重跑（沿用 233/233 基线）。
- **状态**：本地补全完成并验证，**未提交 Git、未部署**（生产仍 0.8.0，不含本轮数据）。已知限制：① 11 药无可靠图保留占位（111/134/148/149/179/184/190/191/195/198/211，其中 191/195 为 DB 演示厂商组合市场不存在）；② 不良反应 31 / 贮藏 27 / 规格 18 空字段属证据缺失，登记不编造；③ US 药批准文号全库约定 NULL；④ 顺势疗法药无 FDA 疗效评估（文本已加声明）；⑤ 博查商品图为公开网络图非实拍，前端已标注「仅供参考」；⑥ 未做浏览器人工实测。

### DEC-046：RAG 已知限制优化构思 + 手绘风格 ER 图（2026-12-06）

- **需求**：① 针对 `AI_RAG_DESIGN.md` §15 六条已知限制做优化构思分析（只构思不实施）；② 参考用户手绘 `C:/Users/tom/Documents/未命名绘图 (1).drawio` 的 Chen 记法风格，**必须使用 `D:\draw` 的 draw.io 工具**绘制本项目 ER 图。
- **构思方案（§1b 已先行输出）**：六条限制逐条给方向——语义 Embedding 走已有 OpenAI 兼容配置零代码接 BGE-M3 API（自部署 TEI 需 2GB+ 内存，生产 1.8GB 放不下）；测试集扩到 50–100 条分层独立金标（hold-out 冻结防过拟合，覆盖 DEC-044/045 新内容）；BM25 启动预热 + 单文档增量（独立索引服务当前 1245 分段规模属过度设计暂缓）；冲突检测扩剂量/禁忌/版本维度但**仍是提示非裁决**；扫描 PDF 走 PaddleOCR 分支标低置信人工审核不放松；k6 并发压测开发机为主不虚构数据。优先级 P1=Embedding+测试集、P2=预热+压测、P3=冲突扩展+OCR。
- **使用的技术与原理**：Node 24 脚本 `scripts/draw_er_diagram.mjs` 程序化生成 draw.io mxGraph XML（复用参考文件样式串：实体 `rounded=0` 120x60、菱形 `rhombus` 80x80、`endArrow=none` 直线边 + exitX/entryX 锚点、edgeLabel 1/N 基数），按真实外键（`information_schema.KEY_COLUMN_USAGE` 核对）分三页布局；导出用 draw.io CLI `& "D:\draw\draw.io\draw.io.exe" -x -f png -s 2 -p <页码> --no-sandbox -o <out> <in>`（**新版页码从 1 开始**，-p 0 报 Invalid page index；GPUCache 报错无害）。
- **文件清单（按目录）**：
  - `scripts/`：新增 `draw_er_diagram.mjs`（ER 图生成器，可重跑）。
  - `docs/design/`：新增 `ER_DIAGRAM.drawio`（三页：核心业务 12 实体/14 菱形、知识图谱 16 实体/16 菱形、AI 助手与 RAG 15 实体/9 菱形，含标题/图例/中英表名对照/省略外键注释）+ 三页 PNG `er-page1-core.png`、`er-page2-knowledge.png`、`er-page3-ai-rag.png`。
  - `docs/ai-assistant/`：新增 `AI_RAG_OPTIMIZATION_PLAN.md`（六条优化构思 + 优先级 + 数据事实，标注未实施）。
  - `docs/project-management/`：DEVELOPMENT_LOG（本条）、BUG_TRACKER（变更记录，无新 BUG 编号）、CURRENT_CONTEXT（头部/A/B/I/L 节）、PROJECT_PROGRESS（功能/更新记录）。
- **数据事实核对**：实际业务表 **37 张**（V008 新增 `ai_web_search_usage` 后），历史文档口径 36 张，本轮在 CURRENT_CONTEXT §B/§L 更正；drug 无 category 列（drug_category 仅被 ingredient_category 引用）、两个 schema_version 表无外键、`ai_rag_document.previous_document_id` 自引用版本链，ER 图均按真实结构绘制。
- **验证（真实执行）**：三页 PNG 经 draw.io CLI 导出后逐张目检通过（无穿框/无交叉线/1/N 标签齐全；第三页曾收紧布局后重导复检）。**本轮纯文档/设计交付，业务代码零改动，无新 BUG 编号，不需回归测试**（`mvn test`/vitest 沿用 233/233、48/48 基线）。
- **状态**：构思文档与 ER 图交付完成；优化方案**均未实施**（实施前需按 SKILL §1b 再确认）。**未提交 Git、未部署**（生产仍 0.8.0，后端本地保持 0.10.4）。

### DEC-047：RAG 六项优化实施（2026-12-06）

- **需求**：按 `docs/ai-assistant/AI_RAG_OPTIMIZATION_PLAN.md`（DEC-046）对 §15 六条已知限制**综合选择每项最优方案实施**，先构思再动工，同步更新工作/进度/AI 助手文档。
- **构思方案（§1b 已先行输出并经用户确认）**：① 语义 Embedding 选 1A 远程 API（零代码改动，交付一键启用脚本，待 Key）；② 60 条分层独立金标 v2（9 类别，冻结）+ 评测脚本分类别报表与负向断言；③ BM25 启动预热 3A（异步构建 + 原子替换）；④ 冲突检测保守第一步（来源权威分级 + 日期 + 版本提示，仍非裁决；剂量/禁忌维度暂缓防多规格误报）；⑤ 扫描 PDF 外部 OCR 命令分支（PaddleOCR 脚本，默认关闭，产物标记人工审核不放松）；⑥ k6 三场景梯度压测（开发机，不虚构数据）。
- **使用的技术与原理**：Spring `ApplicationReadyEvent` 异步预热（检索期间索引不可变，引用原子替换）；BM25 中文二元组 + 实体加权不变；RRF 融合不变；外部 OCR 走 `ProcessBuilder`（`{file}` 占位、stdout 重定向临时文件防管道死锁、超时 destroyForcibly）；k6 ramping-vus（SSE 用 http.post 读完整流验证收束，选 KB 内问题避免消耗外部搜索配额）；PowerShell 采样 java RSS + MySQL Threads_connected。
- **文件清单（按目录）**：
  - `backend/src/main/java/com/hnucm/allergy/rag/`：`document/PdfDocumentParser.java`（重写：构造注入 RagProperties，parseDetailed OCR 分支）、`document/DocumentParseService.java`（+parseWithOutcome）、`document/RagDocumentService.java`（upload 用 parseWithOutcome，ocrApplied 时 metadataJson 加 ocr/ocrNote + log.warn）、`query/ConflictDetector.java`（Polarity 持 DocumentHit，+sourceProfile/authorityLabel/dateLabel/multiVersionNote）、`retrieval/Bm25Retriever.java` 与 `RagIndexWarmupListener.java`（预热）、`RagProperties.java`（+warmupEnabled/ocr 段）。
  - `backend/src/main/resources/application.yml`：app.rag +warmup-enabled（RAG_WARMUP_ENABLED:true）+ocr 段（RAG_OCR_ENABLED/COMMAND/TIMEOUT_MS/MIN_CHARS_PER_PAGE）。
  - `backend/pom.xml`：0.10.4→**0.10.5**。
  - `backend/src/test/java/`：新增 `Bm25RetrieverWarmupTest`（3）、`RagIndexWarmupListenerTest`（3）、`PdfDocumentParserTest`（5，stub 命令跨平台）；`ConflictDetectorTest` +3。
  - `scripts/`：`enable_semantic_embedding.ps1`（一键启用语义 Embedding）、`ocr_pdf.py`（PaddleOCR 3.x/2.x 封装）、`loadtest/k6_rag.js`、`loadtest/run_loadtest.ps1`；`evaluate_rag.ps1`（+forbiddenTerms/byCategory）。
  - `docs/ai-assistant/test-data/`：`rag_testset_v2.json`（60 条）、`rag_eval_results_v2.json`、`loadtest/k6-summary-20261206-004800.json`、`loadtest/resource-20261206-004800.csv`。
  - `docs/`：AI_RAG_OPTIMIZATION_PLAN（§9 实施状态）、AI_RAG_DESIGN（§15 更新）、AI_ASSISTANT_HANDOVER（基线增量更新）、四份管理文档、`docs/testing/regression-2026-12-06-rag-optimization.md`。
- **踩坑记录**：
  - k6 zip 下载：`Invoke-WebRequest` 从 GitHub 拉取中途网络停滞（18.9MB 处长时间无进展且文件锁死），结束进程后改 `curl.exe -L -C - --retry-all-errors` 断点续传成功；PS 5.1 `Expand-Archive` 正常。教训：大文件下载优先 curl 断点续传。
  - `run_loadtest.ps1` 首版 `-ArgumentList $a, (Resolve-Path $x).Path + "y", $b` 中 `+` 被解析为独立参数（Cannot bind parameter 'InitializationScript'），字符串拼接必须整体加括号。
  - v2 五个失败用例均为**真实检索缺陷而非标注错**（DB 逐条取证）：单字「虾」被 KnowledgeDictionary matchKey<2 守卫过滤（刻意防误命中，不放松）；doc168 无「桃子」二元组；库外药名通用词（用法用量/不良反应/注射液）BM25 高分误召回且 topScore≥0.30 不判 insufficient。曾考虑「无实体→insufficient」守卫，会误伤「常见过敏原有哪些」科普（DEC-037 修复过的行为），**放弃 hack**，如实登记 BUG-045/046。
- **验证（真实执行）**：`mvn test` **247/247**（43 类，+14）；打包 0.10.5 于 8081 运行；v1 回归 **20/20**（Recall@5=1.0、MRR=1.0、**P95 793→286ms**，预热生效）；v2 **55/60**（Recall@5=0.96、MRR=0.8807、P95=156ms，分类别报表见回归记录）；k6 压测 **exit=0 全阈值通过**（checks 3826/3826、失败请求 0/1940、drug p95=16ms、rag p95=119ms、SSE p95=3.37s 零错误、1939 迭代 0 中断、RSS 峰值 913MB、MySQL 连接稳定 11）。明细 `docs/testing/regression-2026-12-06-rag-optimization.md`。
- **状态**：②③④（第一步）⑥ 完成并实测；① 脚本就绪**待 Embedding Key**；⑤ 接口就绪**待 Python 3.10–3.12 环境**（默认关闭，现网行为不变）。新登记 BUG-045（P2）/BUG-046（P3）待处理。**未提交 Git、未部署**（生产仍 0.8.0；IDE 8080 需 Rebuild 重启加载 0.10.5）。

### DEC-048：后端启动时序竞态修复 + 开发就绪自检（2026-12-06）

- **需求**：用户实测 IDE（后端 8080）+ VSCode（前端 5173）启动系统后，登录提示「无法连接服务器：请确认后端服务已启动」，**已出现多次且 BUG_TRACKER 未登记**，要求定位修复并登记。
- **取证（真实执行）**：8080 = IDE 后端 PID 51872（classpath `backend/target/classes` 即 0.10.5 代码，JDK 21 ms-21.0.12.1，**00:59:53 启动完成**）；5173 = vite PID 44124（01:00 启动，绑定 `::` 双栈，无第二实例）。直连 `/actuator/health` **200 UP**；经 5173 代理登录 user/123456 **200 返回 token**（127.0.0.1 与 localhost 双通）。**根因 = 启动时序竞态**：前端秒级就绪、Spring Boot 冷启动数十秒，窗口内登录被 Vite 代理拒连（500 纯文本/无响应）即报错；非代码回归，与 DEC-037（旧进程）/DEC-040（旧类混载）根因不同。登记 **BUG-047（P3）**。
- **修复方案与技术原理**：纯前端 + 脚本，后端零改动。`http.js` 响应拦截器改 async：仅对**连接级失败**（无响应 / 502 / ≥500 且 data 非对象，即代理 500 纯文本）触发 `waitForBackend()`——用可注入 probe 轮询 GET `/api/auth/login`（permitAll；实测后端将 405 经全局异常处理器包装为 `application/json {"code":50001,...}`，返回 JSON 对象即判后端就绪），最多 **20 次×1.5s≈30s**（初版 8 次≈12s，第二轮复发证明不足后增强）；就绪后 `http.request(config)` 重试一次（`_backendRetried` 防循环）。**ECONNABORTED 超时与真实后端 JSON 500 不重试**（避免重复提交与掩盖业务错误）。等待期间 ElMessage.info「后端服务尚未就绪，正在等待启动…」仅提示一次；最终失败文案改「无法连接服务器：请确认 IDE 后端已启动完成（http://127.0.0.1:8080）」。
- **文件清单（按目录）**：
  - `frontend/src/api/`：`http.js`（backendWait 导出 + isBackendUnreachable + 等待重试拦截器）、`http.test.js`（+5 单测：vi.mock element-plus 与 stores/auth，http.defaults.adapter 注入故障，beforeEach 设 attempts=3/intervalMs=1 加速，afterEach 还原）。
  - `scripts/`：新增 `check_dev_ready.ps1`（8080 健康 + 5173 监听 + 代理登录三段自检）。
  - `docs/testing/`：新增 `regression-2026-12-06-backend-startup-race.md`（取证时间线/修复/验证/已知限制）。
  - `docs/project-management/`：BUG_TRACKER（BUG-047 + 变更记录）、DEVELOPMENT_LOG（本条）、CURRENT_CONTEXT（头部/A/B/I 节）、PROJECT_PROGRESS（功能/更新记录）。
- **踩坑记录**：① PS 5.1 读无 BOM UTF-8 脚本按 GBK 解析中文乱码报错，必须 `[IO.File]::WriteAllText($path,$text,[Text.UTF8Encoding]::new($true))` 重编码为 **UTF-8 BOM**；② 函数内裸字符串输出会被返回值管道吞掉，Test-Port 内改用 `Write-Host`。
- **验证（真实执行）**：vitest **53/53**（10 文件，基线 48+5）；`npm run build` 通过（32.11s）；真实链路 `/actuator/health` 200 UP、经 5173 代理登录 200；`check_dev_ready.ps1` PS 5.1 实跑输出「前后端均就绪，可访问 http://localhost:5173/」。探测端点行为已实测核实（JSON 包装 405）。
- **已知限制**：真实后端停机窗口未复现（不能停用户 IDE 进程），等待-重试路径由单测覆盖；SSE `api/ai.js` 走 fetch 不经 axios 拦截器，本轮未改动。
- **第二轮复发排查与增强（01:12–01:17）**：用户再报无法登录。取证：后端新进程 PID 3844（01:08 启动）、vite PID 41344（01:12 启动），health 200 UP，DB 正常（user 行有效、`last_login_at=01:07:04` 证明上一进程登录成功、MySQL 未重启）。**排查踩坑**：PS curl 内联 JSON 转义损坏请求体致后端 50001，一度误判后端回归；改 `--data @file` 正确 JSON 后直连 8080 与 5173 代理（127.0.0.1/localhost）均 **200 返回 token**。结论：用户点击落在冷启动窗口、12s 等待不足；`backendWait.attempts` 8→**20**（≈30s），Vite HMR 确认供给新参数。回归：vitest **53/53**、build 通过（24.30s）。明细回归记录 §6。
- **状态**：BUG-047 已修复并登记；后端零改动保持 **0.10.5**（IDE 8080 已加载 0.10.5 类，无需再 Rebuild）。**未提交 Git、未部署**（生产仍 0.8.0）。

### DEC-049：访问地址混淆排查（2026-12-06，无代码改动）

- **需求**：用户报「云服务器地址 http://10.138.68.165:5173/ 访问仍然是无法连接」，要求定位。
- **取证（真实执行）**：
  - `ipconfig` / `Get-NetConnectionProfile`：**10.138.68.165 是本笔记本的校园网 WLAN IPv4**（SSID Hnzyydx-xyw，NetworkCategory=Public），**不是云服务器**；开发系统（IDE 8080 + vite 5173 + MySQL）全部运行在本机。
  - 本机经该 IP 访问：`http://10.138.68.165:5173/` 页面 **200**；经该地址 Vite 代理登录（`--data @file` 正确 JSON）**200 返回 token**；vite 重启（现 PID 21348）后复测仍 **200**。
  - 真实云服务器（阿里云 101.37.241.65）：`http://101.37.241.65/yaoanjian/` **200**、`/yaoanjian/actuator/health` **200 UP**；生产版本 **0.8.0**，本地 0.10.5 未部署（部署需用户确认，阶段八红线）。
  - 防火墙：Public profile 存在 `C:\Program Files\nodejs\node.exe` 入站允许规则（TCP/UDP、Any 端口、Any 远端、Enabled），与 vite 实际 node 路径一致（`(Get-Command node).Source` 核实），本机防火墙不拦。
  - 系统代理假设排除：ProxyEnable=0（127.0.0.1:26799 条目存在但禁用，AutoConfigURL 空）。
  - 进程/DB：8080=PID 3844 java（01:08 启动，0.10.5 类）；MySQL PID 8824（12-04 23:47 起未重启）；sys_user user 行有效（BCrypt 60 字符、status=1）。
- **结论**：非代码缺陷，不立新 BUG 编号。三个地址辨析：本机开发 `http://localhost:5173/`；`10.138.68.165` 仅为笔记本 WLAN IP（本机可达，跨设备访问失败最可能为**校园网 AP 客户端隔离**，本机无法验证/修复，可换手机热点同网测试）；生产入口 `http://101.37.241.65/yaoanjian/`（0.8.0）。
- **文件清单**：仅文档。DEVELOPMENT_LOG（本条）、CURRENT_CONTEXT（§B 访问地址辨析）、PROJECT_PROGRESS（§9 更新行）；无代码改动，无需回归（沿用 vitest 53/53、mvn 247/247 基线）。
- **状态**：排查完毕，已向用户给出可用地址与操作指引。**未提交 Git、未部署**（生产仍 0.8.0）。

### DEC-050：界面模式开关移除，完整界面保留为唯一体验（2026-12-07，纯前端）

- **需求**：用户询问「完整界面/默认界面」差别后判定切换功能多余，要求删除；首轮按「开关+比对演示全删」执行后，用户澄清「**需要只保留完整的界面**」——最终意图为：删除开关，但完整界面体验（ScanRitual 比对过程演示）保留为唯一界面行为。
- **方案与技术原理**：`uiMode` 偏好不再读写，任何组件不依赖它分支渲染。结果页演示无条件可用：非灰态（tone ≠ gray）进入页面自动播放一次（sessionStorage `allergy.ritual.<id>` 防刷新重复），「查看比对过程/收起比对过程」按钮常驻可重看；灰态（信息不完整）仍不播放，「未完成比对 ≠ 安全」红线不变。规则引擎风险结论、证据展示不受任何影响；后端零改动保持 **0.10.5**。
- **过程记录（真实踩坑）**：首轮误解需求把 `ScanRitual.vue` 一并删除；用户澄清后用 `git restore --source=HEAD -- frontend/src/components/ScanRitual.vue` 恢复（行号指纹与删除前一致，git status 干净），再恢复 ResultView 的按钮/挂载/closeRitual/.ritual-wrap 样式，仅保留开关相关的删除。教训：删「功能」与删「体验」是两件事，动手前应先确认保留哪一半。
- **文件清单（按目录）**：
  - `frontend/src/stores/`：`prefs.js` 删 KEY_MODE/readMode/uiMode/setUiMode/toggleUiMode，保留 navCollapsed/collapseNav/expandNav。
  - `frontend/src/components/`：`ToolDrawer.vue` 删「阅读偏好」组与 prefs 导入，副标题「阅读偏好 · 账号」→「账号」，抽屉现仅账号组（当前用户/敏感信息单独同意状态/退出登录）+ 免责；`ScanRitual.vue` **保留**（恢复至 HEAD 版本）。
  - `frontend/src/views/`：`ResultView.vue` 删 prefs 导入与 isFull；`canPlayRitual = computed(() => !isIncomplete.value)`；自动播放条件仅 `displayMeta.tone !== 'gray'`；重看按钮与 ritual-wrap 挂载保留。
  - `frontend/src/styles/`：`ledger.css` 删 .seg-pill 三块死样式。
  - `docs/testing/`：新增 `regression-2026-12-07-uimode-removal.md`（含工具栏候选功能构思）。
  - `docs/design/`：`page-design-spec.md` §6.7 删「流动点仅完整版开启」（代码从未实现，属文档超前描述）、§6.9 改「唯一界面」、§8 工具面板改现状仅账号组、§10 动效表「完整版」→「结果页（唯一界面）」。
  - `docs/interface-design/`：`functional-document.html` U-10「界面模式」「工具抽屉」两条改为现状描述。
  - `docs/project-management/`：DEVELOPMENT_LOG（本条）、CURRENT_CONTEXT（头部/§F/§I）、PROJECT_PROGRESS（§9 更新行）。
- **验证（真实执行）**：vitest **53/53**（10 文件，两轮：12:30 全删版 / 12:32 最终版均通过）；`npm run build` 最终版通过（**33.37s**，仅既有大包警告）；`rg "uiMode|seg-pill|isFull" frontend/src` 残留 **0**。日志存 `backend/.run/dec050-*.txt`（git 忽略）。
- **已知限制**：旧浏览器 localStorage 可能残留 `allergy.uiMode` 键，已无代码读取、无副作用，未做清理迁移；未做浏览器人工实测（vitest+build 覆盖）；`archive/ui-audit-report` 等历史设计档案不改写。非缺陷，不立 BUG 编号（沿用 DEC-042/046 先例）。
- **状态**：完成。右侧工具栏替代功能仅构思待用户确认（SKILL §1b），见回归记录。**未提交 Git、未部署**（生产仍 0.8.0）。

### DEC-051：全库 ER 图重绘——7 页手绘风格 + 实体属性页（2026-12-07，纯设计交付）

- **需求**：用户要求参考手绘图 `er-page1-core-clean.png`（Chen 记法：中文矩形实体 + 菱形联系 + 1/N 基数，无标题/图例/注释），用 `D:\draw` 的 draw.io 桌面版重绘项目 ER 图，覆盖每张模块联系图与全部实体-属性对应关系，「不要有多余文字」。DEC-046 旧版仅 3 页联系图、无属性页，本次扩展为 7 页。
- **方案**：新增脚本 `scripts/generate_er_drawio.mjs`（Node，无第三方依赖），读取 `backend/.run/er-old-pages.json`（旧图几何）与 `backend/.run/er-columns.txt`（information_schema 导出 381 字段 TSV），覆写 `docs/design/ER_DIAGRAM.drawio` 为 7 页：第1页-核心业务 / 第2页-知识图谱 / 第3页-AI助手与RAG / 第4页-全库总览 / 第5页-核心业务属性 / 第6页-知识图谱属性 / 第7页-AI助手与RAG属性。属性页每实体一列椭圆属性（主键下划线），联系图沿用每联系 2 条边 + edgeLabel 子单元格结构。draw.io CLI 导出 PNG（`-x -f png -s 2 -p <页码>`，页码从 1 起）。
- **避障路由**：第 4 页总览首轮导出存在跨模块直线穿框缺陷；脚本加入线段-多边形相交检测（菱形按四顶点多边形），对 8 条跨块长线改走走廊折线（core 内部 x 间隙、core/knowledge 之间竖向走廊、上下模块间横向走廊、顶部走廊），waypoints 经 `<Array as="points">` 写入；含「走廊下行后从目标左/右 60 处水平接入」模板处理 sys_user→待确认写入（目标正上方被菱形占位）。重跑输出 `避障路由: 8 条跨块长线改走走廊`，无「仍穿框」警告，第 4 页重导出后目检通过。
- **文件清单**：
  - `scripts/`：新增 `generate_er_drawio.mjs`（DEC-046 的 `draw_er_diagram.mjs` 保留不动）。
  - `docs/design/`：`ER_DIAGRAM.drawio` 覆写为 7 页；新增/覆写 7 张 PNG：`er-page1-core.png`、`er-page2-knowledge.png`、`er-page3-ai-rag.png`、`er-page4-overview.png`、`er-page5-core-attrs.png`、`er-page6-knowledge-attrs.png`、`er-page7-ai-attrs.png`。
  - `backend/.run/`：临时输入 `er-old-pages.json`、`er-columns.txt`（git 忽略）。
- **验证（真实执行）**：脚本输出 `OK: 7 页；实体 37；属性 381；总览节点 227`；7 张 PNG 经 draw.io CLI 真实导出并逐张目检——风格与参考手绘图一致、无多余文字、属性椭圆无重叠、主键下划线正确、总览折线不穿框且 1/N 标注完整。纯设计交付零代码改动，不立 BUG 编号、不需回归测试（沿用 mvn 247/247、vitest 53/53 基线，DEC-046 先例）。
- **已知限制**：属性页字段名为便于阅读的中文短名（注释简化），非数据库列名原文；总览跨块联系为走廊折线（手绘风格允许）；未做打印分页排版优化。
- **状态**：完成。**未提交 Git、未部署**（生产仍 0.8.0，本地后端 0.10.5 零改动）。

### DEC-052：生产升级 0.8.0→0.10.5 + 代码推送远程（2026-12-07）

- **需求**：用户指令「将项目部署到云服务器 同时提交一下代码到远程仓库」。对应阶段八授权的生产升级：把 DEC-035~051 累积的本地 0.10.5（后端）与前端产物、新知识库数据同步到阿里云 101.37.241.65，并推送 Git。
- **方案**：本地回归（mvn/vitest/生产构建）→ 密钥扫描 → Git 提交推送 → `deploy/local/upload.ps1 -Version 0.10.5` 上传 → 服务器执行 V008 迁移 + 知识快照同步（仅知识表 REPLACE，不碰用户表）→ `./scripts/deploy.sh up`（自动先备份）→ 公网上线检查 → 缺陷修复 → 复检 → 文档落档 + 二次提交推送。
- **回归与构建（真实执行）**：`mvn package` **247/247**（`backend/.run/dec052-mvn.log`）；vitest **53/53**（`dec052-vitest.log`）；前端生产构建 32.88s（`VITE_BASE=/yaoanjian/ VITE_API_BASE=/yaoanjian/api`，`dec052-build.log`）；全仓密钥扫描 `sk-` 硬编码与博查 Key 片段 **0 命中**。
- **Git**：代码提交 **38e11b7**「feat: AI 助手 0.10.5 全量改进与过程交付（DEC-039~051）」（250 项改动）已推送 `origin feature/stage-4-frontend`（0df0ecf..38e11b7，remote `http://106.53.194.250:90/202401020204/AllergyLLM.git`）；部署修复与验收文档随第二次提交「build(deploy): 生产升级 0.10.5 与上线验收（DEC-052）」推送。
- **数据库**：V008 迁移幂等应用（`ai_web_search_usage` 表 + `ai_conversation.answer_source` 列，schema_version 至 V008）；知识快照 `knowledge_sync_0105.sql`（18 张知识表 `--replace --no-create-info --complete-insert`，6,136,009B，主键 ID 与本地对齐预检通过）导入后计数 **ingredient=290 / docs=120 / chunks=1245 / rules_approved=78 / allergen=122 / knowledge_source=160**；**users=2、profiles=1 保持不变**（生产账号 admin/demo 与青霉素档案未触碰）。
- **配置**：`WEB_SEARCH_API_KEY`（博查）经 stdin 注入服务器 `/opt/yaoanjian/.env`（chmod 600，不入 Git/文档/argv）；`docker-compose.prod.yml` backend environment 透传该变量；`APP_VERSION` 由升级脚本置 0.10.5。
- **BUG-048（P1，部署缺陷，已修复）**：首轮上线检查 19 项中 11 项异常——生产 Agent 科普问题再次被 PROFILE_ALLERGY 劫持、响应无 `answerSource` 字段、`/api/admin/ai/conversations` 返回 50001。**取证**：容器内 `/app/app.jar` 为 Dec 3 旧文件（62,915,751B=0.8.0）；服务器 `backend/target/` 同时残留 0.8.0 与 0.10.5 两个 jar，Dockerfile `COPY target/allergy-platform-*.jar /app/app.jar` 通配符多匹配时按字母序逐个覆盖目标文件，`0.8.0` 排在 `0.10.5` 之后最终生效——**镜像 tag 0.10.5 实际运行 0.8.0**；50001 实为旧 jar 无该 Controller 的 `NoResourceFoundException` 被全局处理器包装。**复现**：target 目录放两个版本 jar → `deploy.sh up` → 容器内 app.jar 尺寸等于旧 jar。**修复**：`deploy/backend/Dockerfile` 改 `ARG APP_VERSION` + 按版本精确 COPY（缺 jar 即构建失败）；compose backend build args 传 `APP_VERSION`；`upload.ps1` 上传前清理远端旧 jar 与 dist（防残留）。**回归**：重建后容器内 app.jar=62,976,327B（Dec 7 0.10.5），上线检查 **19/19 通过**。
- **上线检查（真实公网实测，`scripts/verify_prod_0105.mjs`，明细 `docs/testing/regression-2026-12-07-prod-upgrade-0105.md`）**：前端 index 200 且资源哈希与本地构建一致（index-SXKJJ0h5.js）；health UP 188ms；demo/admin 登录 200；阿莫西林查询 total=4；药品图 cn-101.jpg 200；RAG「常见过敏原」docs=5 来源完整 1352ms；科普 **answerSource=KNOWLEDGE_BASE** 3025ms；「青霉素过敏能吃阿莫西林吗」RISK_SCREENING SUCCESS + 高风险警示 + 无绝对安全表述 1417ms；规则引擎直查 **HIGH/MATCHED** 281ms；奶茶问题 **EXTERNAL_AUGMENTED + WEB_SEARCH SUCCESS**（博查 Key 生产首次真实走通）4052ms；SSE 156 事件含 done 2718ms；admin 审计 total=14、普通用户 40301、未登录 401。HTTPS（自签名 IP 证书，-k）200。测试会话已清理。
- **备份与回滚**：升级前自动备份 `allergy_llm_20261207_150143.sql.gz`（906,892B）+ 保留策略执行；重建前再次自动备份；回滚方案 `./scripts/deploy.sh rollback 0.8.0`（0.8.0 镜像仍在本机；DB schema 不自动回滚，V008 为增量加列/加表对 0.8.0 兼容）。
- **文件清单**：`deploy/backend/Dockerfile`、`deploy/docker-compose.prod.yml`、`deploy/local/upload.ps1`、`deploy/.env.example`（WEB_SEARCH_API_KEY 模板行）；`scripts/verify_prod_0105.mjs`（新增，凭证从 git 忽略的 `backend/.run/prod_creds_0105.json` 读取）；文档 7 份同步更新。
- **已知限制（承接不变）**：无域名、HTTPS 为自签名 IP 证书；备份同盘无异地；生产 DeepSeek Key 复用开发 Key；RAG 向量为本地哈希嵌入（语义 Embedding 一键脚本就绪待 Key，BUG-021/022）；OCR 分支待 Python 3.10–3.12；1.8GB 共享内存未做生产大规模压测（k6 数据为开发机）。
- **状态**：完成。生产 **0.10.5** 三容器 healthy，代码与文档均已推送远程；tag v1.0.0 仍待用户确认。

### DEC-053：公网白屏修复——assets 403（BUG-049，2026-12-07）

- **需求**：用户报「访问公网网址看不到界面」（`http://101.37.241.65/yaoanjian/`，DEC-052 升级后）。
- **取证（真实执行）**：本机 curl：index **200**（1453B），`assets/index-SXKJJ0h5.js` 与 `index-xqLVvUcB.css` **403**（153B nginx 默认错误页）→ 浏览器拿不到 JS/CSS 白屏。服务器诊断脚本（scp+bash，规避 PS 嵌套引号）：宿主 `/opt/yaoanjian/frontend/dist/assets` 为 **drwx------(700)**，容器内同样 700；容器 nginx worker 用户为 nginx(uid 101)；error.log 大量 `open() "/usr/share/nginx/html/assets/..." failed (13: Permission denied)`。根因：**Windows scp -r 保留本地目录权限（700），Dockerfile `COPY dist` 原样烤进镜像**；index.html 在 755 根目录所以可读。DEC-052 的 19/19 只比对 index 内哈希字符串未实拉资源，属验证盲区。
- **修复（三层）**：① `deploy/frontend/Dockerfile`：COPY 后加 `RUN chmod -R a+rX /usr/share/nginx/html`（根治，构建时统一放开读权限）；② `deploy/local/upload.ps1`：scp 后追加 `ssh $Server "chmod -R a+rX /opt/yaoanjian/frontend/dist"`（双保险）；③ 服务器即时修复：宿主 dist chmod → 上传新 Dockerfile → `docker compose build nginx && up -d nginx`（仅重建 nginx，backend/mysql/用户数据未动）。
- **回归（真实公网实测）**：容器内 index/JS/CSS 200；宿主反代 200；本机公网 curl：JS **200 application/javascript 1,222,940B**、CSS **200 text/css 388,494B**。`scripts/verify_prod_0105.mjs` 新增「静态资源实拉」断言（正则解析 index 引用的 assets/*.js|css 逐个 fetch，断言 200 且 >1000B），复检 **21/21 通过**（原 19 项 + 新 2 项），测试会话已清理。明细 `docs/testing/regression-2026-12-07-prod-upgrade-0105.md` §6。
- **文件清单**：`deploy/frontend/Dockerfile`、`deploy/local/upload.ps1`、`scripts/verify_prod_0105.mjs`；文档：BUG_TRACKER（BUG-049 + 变更记录）、CURRENT_CONTEXT、PROJECT_PROGRESS §9、回归明细 §6。临时诊断/修复脚本在 `backend/.run/`（git 忽略）。
- **经验**：上线检查对前端不能只验证 index 与哈希字符串，必须实拉关键静态资源；跨平台 scp 上传产物后必须显式规范化权限。
- **状态**：完成。生产 0.10.5 不变（仅 nginx 镜像重建），公网界面可正常访问；建议用户 Ctrl+F5 强刷排除旧缓存。

### DEC-054：公网全链路浏览器巡检——登录无反应排查 + 三缺陷修复（2026-12-07）

- **需求**：用户报「现在点击登录没反应 一次把所有问题测试解决」。此前验证均为 curl/API 层，本轮首次引入真实浏览器测试（ bundled Playwright + 本机 Chrome 无头）。
- **登录取证**：干净浏览器实测登录链路**正常**——未勾选协议点登录弹出警示（截图可见）、勾选后成功跳 /profile；admin 登录跳 /admin/overview。「没反应」未复现，可能诱因为旧缓存 index（BUG-052）、Google Fonts 渲染阻塞（BUG-051）、忽略 3 秒警示、或 Chrome 自动升级 HTTPS 后未信任自签名证书。另发现 Chrome 会自行把 http 升级 https（curl 不会，此前验证盲区）。
- **发现并修复三缺陷**：
  - **BUG-050（P1）**：后端 imageUrl 为根绝对路径 `/img/...`，前端原样使用，子路径部署下公网图片全 404（浏览器取证 20+ 张）。修复：新增 `frontend/src/utils/assets.js` `resolveAssetUrl()`（根绝对路径补 BASE_URL 前缀，http/data/相对透传）+ 单测 5 项；CommonDrugsView/DrugDetailView/ResultView 的 img src 与 PLACEHOLDER 统一走 helper（AdminDrugsView 是原始路径编辑框不改；imgSourceNote 判断逻辑仍用原始值）。
  - **BUG-051（P2）**：index.html 的 Google Fonts 渲染阻塞样式表国内 ERR_CONNECTION_RESET，挂起时首屏白屏。修复：删除 preconnect×2 与样式表外链；tokens.css 本地字体栈（PingFang/雅黑/宋体/Consolas）兜底，国内用户此前本就加载不到 Google 字体，视觉无损失。
  - **BUG-052（P2）**：容器 nginx index.html 无 Cache-Control，浏览器启发式缓存旧首页引用旧 bundle（白屏反复出现的帮凶）；服务器 dist 残留新旧两代产物 76 个 asset。修复：nginx.conf 新增 `location = /index.html` 返回 no-cache（SPA fallback 内部重定向同样命中；add_header 不继承需重复安全头）；dist 清空重传本次构建（47 asset 与本地一致，旧 bundle 404 强制旧缓存失效）。
- **回归（真实执行）**：vitest **58/58**（+5）；生产构建 30.55s（新 bundle index-CnPnKg3H.js）；服务器 chmod+nginx 重建后 index 含 no-cache、图片 200；**真实浏览器 9/9**（登录、常见药品 20/20 图加载、详情图、查药候选、AI 助手 SSE 科普回答+证据卡、admin 审计页，全程 0 console 错误/0 失败请求/0 外部字体请求）；**API 21/21**（verify_prod_0105.mjs 动态解析新 bundle 哈希）。测试会话 14/18/19/20/21/22/23 全部清理。明细 `docs/testing/regression-2026-12-07-public-ui-fixes.md`。
- **文件清单**：`frontend/src/utils/assets.js`（新增）+`assets.test.js`（新增）、`frontend/src/views/CommonDrugsView.vue`、`DrugDetailView.vue`、`ResultView.vue`、`frontend/index.html`、`deploy/frontend/nginx.conf`；文档：BUG_TRACKER（050/051/052）、CURRENT_CONTEXT、PROJECT_PROGRESS、回归明细（新增）。浏览器测试脚本与截图在 `backend/.run/`（git 忽略）。
- **经验**：上线验收必须包含真实浏览器层（资源加载、渲染阻塞、缓存头、浏览器协议升级行为），curl/API 全绿不等于用户可用；子路径部署时所有后端返回的根绝对资源路径都要过 base 前缀 helper。
- **状态**：完成。后端保持 **0.10.5** 零改动，前端新构建已部署生产；用户侧建议 Ctrl+F5 强刷一次。

### DEC-055：登录 401 静默无提示修复——「点击登录没反应」真正根因（BUG-053，2026-12-07）

- **需求**：用户提供 DevTools 截图实证「发送登录请求时网络显示 401」（`POST /yaoanjian/api/auth/login` → 401 Unauthorized），要求修复。
- **取证（真实执行）**：公网 curl（`--data @file` 规避 PS 内联 JSON 转义假 50001 老坑）错误凭据 → `401 {"code":40101,"message":"用户名或密码错误"}`，后端行为正确且不泄露账号存在性。**根因在前端**：`http.js` 响应拦截器把所有 401 统一按「会话过期」处理（clearAuth + 仅当不在登录页时跳转），在登录页时跳转被跳过、该分支又不弹提示 → 错误凭据登录界面毫无反应。**这正是 DEC-054 未复现的「点击登录没反应」的真正根因**：上轮巡检用正确凭据，从未触发 401 分支（DEC-054 的缓存/字体/警示归因只是帮凶，本条补正结论）。用户 401 的直接原因是输入的账号在生产库不存在或密码不符（生产 users=2：demo/admin，本地注册账号不同步生产）。
- **构思说明（编码前已输出）**：纯前端修复不动后端；401 按请求 URL 分流；跳转抽成可注入对象供 jsdom 单测；视图补 catch 消除未处理拒绝；新增单测→生产构建→部署→真实浏览器回归→落档。
- **修复**：① `frontend/src/api/http.js`：URL 含 `/auth/login` 的 401 → `ElMessage.error(后端 message || '用户名或密码错误')`，不清态不跳转；其余 401 保持原「清态+跳转」；新增导出 `navigation`（pathname/redirect 可注入，jsdom 不实现真实导航）。② `frontend/src/views/LoginView.vue` submit 补 catch。③ `frontend/src/views/ProfileView.vue` reload 补 catch（首轮浏览器回归在会话过期场景实测命中 1 个 AxiosError pageerror，源于 reload try/finally 无 catch；修复后消失）。④ `frontend/src/api/http.test.js` 新增 4 测试（登录 401 弹文案不跳转/无文案兜底/业务 401 清态跳转/已在登录页不重复跳转）。
- **回归（真实执行）**：vitest **62/62**（+4）；生产构建 23.23s，最终 bundle **index-FDxT8IYW.js**（1,222,977B 与公网实拉一致；本轮含一次中间构建 index-DrntukWp.js，ProfileView 补丁后二次构建部署）；服务器 dist 清空重传+chmod+nginx 重建，index 200 含 no-cache、新 JS 200、旧 bundle 404；**公网真实浏览器 9/9**（错密码弹「用户名或密码错误」并停留登录页、不存在账号同样弹提示、demo/admin 正常登录、失效 token 访问 /profile 清态跳回登录页、首页引用新 bundle、常见药品图片 20/20；0 pageerror/0 应用控制台错误/0 失败请求；测试故意构造的 401 网络层日志按场景白名单过滤属预期）；**API 21/21**（verify_prod_0105.mjs，测试会话 24/25/26 已清理）；注册接口重名探测 `409 用户名已存在`（接口正常，未写入数据，users=2 不变）。明细 `docs/testing/regression-2026-12-07-login-401-fix.md`。
- **文件清单**：`frontend/src/api/http.js`、`frontend/src/api/http.test.js`、`frontend/src/views/LoginView.vue`、`frontend/src/views/ProfileView.vue`；文档：BUG_TRACKER（BUG-053+变更记录）、CURRENT_CONTEXT、PROJECT_PROGRESS、回归明细（新增）。浏览器脚本/截图/探测 JSON 在 `backend/.run/`（git 忽略）。
- **经验**：全局 401 拦截必须区分「认证接口自身的失败」与「会话过期」，否则登录失败会被静默吞掉；「没反应」类问题要优先构造失败路径（错误凭据/失效 token）而不是只跑 happy path；视图层 async 加载统一补 catch，提示交给拦截器。
- **已知限制**：其余视图 onMounted 若遇会话过期仍可能有同类瞬时控制台噪音（跳转正确），本轮仅修复实测命中的 ProfileView，未实测到的不立 BUG；浏览器对 401 的网络层日志属预期无法消除。
- **状态**：完成。后端保持 **0.10.5** 零改动，前端新构建已部署生产；代码与文档已提交推送。用户侧：错误凭据现在会明确弹提示；生产登录用 demo/admin（密码见本地 `backend/.run/prod_creds_0105.json`，git 忽略）或公网自助注册。

### DEC-056：芒果问答退化修复——检索超时误报「未查询到」+ SSE ASYNC 鉴权噪音（BUG-054/055，0.10.6，2026-12-07）

- **需求**：用户截图（16:32）生产 AI 助手对「芒果有什么过敏原」回答「未查询到芒果过敏原的相关信息」，反馈「没有达到原来的本地效果 检查部署情况」。
- **取证（真实执行）**：admin 审计接口（`/api/admin/ai/conversations`，分页字段 items）回读——会话 31（16:32:37）KNOWLEDGE_SEARCH **FAILED「工具调用超时（>3000ms）」durationMs=3485**；会话 32（16:35）同题 **SUCCESS 710ms**。DB 探针（mysql 客户端必须带 `--default-character-set=utf8mb4`，否则中文匹配假阴性误导排查）：芒果文档 doc160（芒果/漆树科）与 doc168（口腔过敏综合征）均 APPROVED、6 分段；全库 120 文档/1245 分段/no_embedding=0。**数据与部署本身正常，不是数据丢失或版本回退**。根因链：`VectorRetriever` 每次查询全量拉取 1245 分段的 embedding_json（向量解析有缓存、DB 读取没有），生产 2vCPU/1.8G 共享机器（共存 MiShop/TCM）偶发 >3s → 单工具 3s 超时判 FAILED → `isInsufficient` 只认「成功但证据不足」，执行失败不走通用知识兜底 → LLM 按提示词把工具失败描述成「未查询到」。次要缺陷（BUG-055）：SSE 异步完成的 ASYNC dispatch 不携带 JWT，SecurityConfig 未放行 ASYNC → 响应已提交后抛 AccessDenied ERROR 日志（16:32:39 生产日志实证，用户回答不受影响但干扰排查）。
- **构思说明（编码前已输出）**：不做大规模重构（VectorRetriever 每查询全量 DB 读取的性能问题留待后续优化），三层保守修复——超时放宽到 8s（环境变量可配）、只读检索超时重试一次、检索失败走确定性诚实文案；SecurityConfig 放行 ASYNC/ERROR dispatch（鉴权已在原始 REQUEST 完成）。
- **修复**：① `AgentOrchestrator.callTool` 拆为 wrapper + `callToolOnce`：仅 KNOWLEDGE_SEARCH 超时重试一次（写入类工具不重试避免重复草稿；两次尝试均完整审计，用户只见最终一次）；`CallOutcome` record 增加 `timedOut` 分量。② `runTools` 在 clarification 块后新增：检索工具存在且失败 → `Prepared.direct` 确定性文案「知识库检索暂时未能完成（服务繁忙或超时），本次没有获得检索结果，请稍后重试。这不代表平台没有相关资料，也不能据此判断安全与否。」（answerSource=RULE_ENGINE、fallback=true，不经 LLM 改写）。③ `application.yml` tool-timeout-ms 默认 **3000→8000**（`${AGENT_TOOL_TIMEOUT_MS:8000}`）；`docker-compose.prod.yml` backend environment 与 `deploy/.env.example` 同步新增该变量。④ `SecurityConfig` 增加 `.dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()`。⑤ `pom.xml` 0.10.5→**0.10.6**。
- **回归（真实执行）**：`mvn test` **249/249**（43 类 0 失败，基线 247 + `knowledgeSearchTimeoutRetriesOnceAndSucceeds` / `knowledgeSearchDoubleTimeoutNeverClaimsNoData` 两用例，`orchestratorWithTimeout(100)` helper 首次 sleep 400ms 触发超时；`toolFailureIsHandledGracefully` 强化断言含「请稍后重试」不含「未查询到」；日志 `backend/.run/dec056-mvn-test.log`）。jar `allergy-platform-0.10.6.jar`（62,976,894B）scp 上传 + compose 同步，`deploy.sh up` 自动预备份后重建，backend/frontend 容器 **0.10.6 healthy**（mysql 未动，**无表结构变更**）。公网回归全绿：芒果 API 探针 PASS（KNOWLEDGE_BASE、3 证据、完整回答）、SSE 探针 PASS（按 ai.js 协议解析 meta/delta/done，KNOWLEDGE_SEARCH **140ms**、164 deltas）、UI 真实提问芒果 **4/4**（Playwright+Chrome，等 `.msg__caret` 消失后断言 `.msg--ai .msg__markdown`）、`verify_prod_0105.mjs` **21/21**、浏览器全链路 **9/9**（0 problems）、vitest **62/62**（前端零改动）；服务器部署后近 10min AccessDenied/ERROR **0** 条，容器 `printenv AGENT_TOOL_TIMEOUT_MS`=8000。测试会话 33–37/40 已清理，**用户会话 31/32 保留**。明细 `docs/testing/regression-2026-12-07-mango-tool-timeout.md`。
- **文件清单**：`backend/src/main/java/com/hnucm/allergy/agent/AgentOrchestrator.java`、`backend/src/main/java/com/hnucm/allergy/security/SecurityConfig.java`、`backend/src/main/resources/application.yml`、`backend/src/test/java/com/hnucm/allergy/agent/AgentOrchestratorTest.java`、`backend/pom.xml`、`deploy/docker-compose.prod.yml`、`deploy/.env.example`；文档：BUG_TRACKER（BUG-054/055+变更记录）、CURRENT_CONTEXT、PROJECT_PROGRESS、回归明细（新增）、AI_AGENT_ARCHITECTURE / AI_AGENT_SECURITY / AI_AGENT_TOOLS / AI_ASSISTANT_HANDOVER 超时表述同步 8s+重试。探针/升级脚本在 `backend/.run/`（git 忽略）。
- **经验**：工具「执行失败」与「检索无结果」必须在兜底路径与话术上严格区分，否则偶发超时会被包装成「平台没有数据」损害用户信任；小内存生产机器的超时预算不能照搬开发机实测值；mysql 客户端探查中文数据必须显式 utf8mb4，否则假阴性会把排查引向错误方向；审计接口是生产问题取证的第一入口（durationMs/status/error 直接定位根因）。
- **已知限制**：VectorRetriever 每查询全量 DB 读取未重构（本轮以超时放宽+重试兜底，性能优化留待后续与语义 Embedding 一并处理）；自签名 IP 证书、备份同盘、DeepSeek Key 复用、本地哈希嵌入待语义 Key 等承接限制不变。
- **状态**：完成。生产=本地=**0.10.6**，代码与文档已提交推送；IDE 8080 需 **Rebuild 后重启**加载 0.10.6。

### DEC-057：家属邀请码/新建档案修复 + 全项目功能重审（BUG-056/057/058，0.10.7，2026-12-07）

- **需求**：用户报「用户端无法生成家属邀请码，同时无法新建档案」，要求重新审核整个项目、测试每一项功能（含管理员端）。
- **取证（真实执行）**：① `ProfileView.vue` 调用 `createProfile` 但从未 import → ReferenceError 被 catch 静默吞掉；且已有档案的用户没有任何新建入口（按钮仅在无档案时渲染）＝**BUG-056（P1）**。② 邀请抽屉脚本逻辑齐全（inviteDrawer/generateInvite/copyInviteCode）但**模板从未存在**（git 22abf66 起即缺失），点「＋ 生成邀请码」无反应＝**BUG-057（P1）**。③ 全量审计清理阶段真实命中：删除被 `screening_detail.profile_allergy_id` 外键引用的过敏记录 → FK 约束 → 500 50001（生产日志 `fk_detail_profile_allergy` 实证）＝**BUG-058（P1）**。后端 API 探针 CREATE/INVITE/MEMBERS/DELETE 全 200，问题全部在前端模板/导入与后端删除链路。
- **构思说明（编码前已输出）**：不做架构重构。前端补齐 import 与缺失模板（el-dialog 建档 + el-drawer 邀请，复用既有脚本逻辑与 element-plus 组件）；后端沿用 `MedicationService.deleteMedication` 既有「先解除引用再删除」模式修 FK 删除；新增前端组件测试与后端 InOrder 回归用例；全功能审计脚本 78 项覆盖用户端+管理端，真实浏览器专项 12 项验证点击链路。
- **修复**：① `frontend/src/views/ProfileView.vue`：补 createProfile import；档案切换条常显 +「＋ 新建档案」按钮 + el-dialog 建档表单（名称 maxlength 50 + 关系 select，成功后 setActiveProfile+reload）；el-drawer 邀请抽屉（VIEW/EDIT、24/168/672h、防重复生成、邀请码复制+到期时间）；catch 区分用户取消与真实错误；watch session.profileId 同时 reload()+loadMembers()。② `ProfileService` 注入 ScreeningDetailMapper，deleteAllergy 先 lambdaUpdate 置空 screening_detail 引用再 deleteById（快照字段保留筛查历史）。③ `pom.xml` 0.10.6→**0.10.7**。
- **回归（真实执行）**：mvn **250/250**（43 类，基线 249 + deleteAllergyShouldDetachScreeningDetailsBeforeDelete；日志 `backend/.run/dec057-mvn2.log`）；vitest **67/67**（+5 ProfileView.test.js）；全功能 API 审计 **78/78**（第一轮 66/78：11 项为探针参数/响应字段错误——reportSource 须 USER/FAMILY/OTHER、ingredientType 须 ACTIVE/EXCIPIENT、audit 必带 conversationId、RAG 字段 documents、PageView items、H10–H14 级联，1 项为真实 BUG-058；修正+部署后全过）；浏览器专项 **12/12**（新建档案/邀请抽屉生成 JWT/过敏弹窗/切换/admin 三页；第一轮 11/12 为测试选择器缺 `.allergen-drawer`）；浏览器全链路 **9/9**（第一轮 8/9 为断言写死旧 bundle 名）；`verify_prod_0105.mjs` **21/21**。审计覆盖：认证/401/403、档案/过敏/用药/反应 CRUD、筛查 HIGH/MATCHED、家属邀请→接受→VIEW/EDIT→撤销→拒访→自邀拒全链路、KG、RAG search/reindex（120 文档/1245 分段）、Agent 非流式+SSE、会话越权拒、管理端全部页面接口（含规则审核闭环、对话审计消息/工具标记/保留策略 90 天、普通用户访问审计 403）。
- **部署**：前端 bundle **index-CZmaffxd.js**（1,222,977B）先行部署（旧 index-FDxT8IYW.js 404）；后端 0.10.7 jar（62,977,055B）scp + `prod_upgrade_0107.sh` → `deploy.sh up` 自动预备份重建，三容器 healthy（mysql 未动，**无表结构变更**）。测试数据清理：第二轮经 API 全清（过敏删除 200 即 BUG-058 生产验证）；第一轮残留（profile 2/3/4、allergy 2、screening 9/10、drug 230/231、ingredient 495、allergen 123/124、规则 164、会话 41/42）经 `cleanup_dec057_leftovers.sh` 精确删除（删除前 mysqldump 备份 6,422,884B，DELETE 带 DEC057 标记守卫），**demo 档案 1、过敏 1 条、用户会话 35–40 全部保留**。
- **文件清单**：`frontend/src/views/ProfileView.vue`、`frontend/src/views/ProfileView.test.js`（新增）、`backend/src/main/java/com/hnucm/allergy/profile/ProfileService.java`、`backend/src/test/java/com/hnucm/allergy/profile/ProfileServiceTest.java`、`backend/pom.xml`；文档：BUG_TRACKER（BUG-056/057/058+变更记录）、CURRENT_CONTEXT、PROJECT_PROGRESS、回归明细 `docs/testing/regression-2026-12-07-profile-invite-audit.md`（新增）。审计/浏览器/升级/清理脚本在 `backend/.run/`（git 忽略）。
- **经验**：「按钮没反应」优先查模板与 import——本轮两个 P1 都是「脚本在、入口/模板缺失」，接口探针全绿也发现不了，必须真实浏览器点击验证；纯 Mockito 单测用 lambdaUpdate 必须 `TableInfoHelper.initTableInfo` 初始化实体缓存（沿用 AdminMedicationServiceTest 模式）；浏览器断言不要写死构建哈希与组件内部类名；带 DELETE 守卫的 SQL 清理前必须先 mysqldump。
- **已知限制**：`/api/assistant/status` 的 TEMPLATE 为旧模板接口状态非缺陷；邀请码过期时刻未做长时等待实测（参数校验已测）；承接限制不变（自签名 IP 证书、备份同盘、哈希嵌入待语义 Key、VectorRetriever 全量 DB 读取待优化）。
- **状态**：完成。生产=本地=**0.10.7**，代码与文档已提交推送；IDE 8080 需 **Rebuild 后重启**加载 0.10.7。

### DEC-058：家属备注 + 邀请码 HTTP 降级复制 + 成员列表样式补齐（BUG-059，0.10.8，2026-12-07）

- **需求**：用户要求「添加家属邀请档案之后可以在用户端为其设置对应备注，同时检查邀请码生成无法点击一键复制的问题，完成之后把代码再提交一次 git 仓库」。本轮只提交推送，不部署生产。
- **取证（真实执行）**：局域网 IP 真实浏览器（Playwright+Chrome）实测 `window.isSecureContext=false`、`navigator.clipboard=undefined`——生产为纯 HTTP，clipboard API 仅安全上下文可用，`ProfileView.copyInviteCode` 无降级直接抛错，点击无反应＝**BUG-059（P2）**。ResultView/RecordsView 已有 execCommand 降级模式可沿用。附带发现：DEC-057 补的成员列表模板所有样式类（member-row/family-tools/paste-invite 等）从未定义，控件挤在一起（P3，随本轮修复不单开 BUG 号）。
- **构思说明（编码前已输出）**：备注走后端持久化（不做前端本地存储），V009 幂等迁移加可空列；仅档案所有者可改备注（requireOwner），≤50 字，空白清除；复制沿用既有 execCommand 降级模式；新增后端 5 单测 + 前端 5 组件测试 + API 探针 + 非安全上下文真实浏览器回归。
- **实现**：① `deploy/migrations/V009__profile_access_remark.sql`（新增，幂等加 `profile_access.member_remark VARCHAR(50) NULL` + 版本登记），`deploy/init/01-schema.sql`/`docs/design/schema.sql` 同步；② `ProfileAccess`/`FamilyMemberView` +memberRemark；③ `FamilyService.updateRemark`（requireOwner、trim、>50 字 VALIDATION、空白清 NULL、accessId+profileId 归属校验、UpdateWrapper 字符串列显式 set 避免 updateById 忽略 null，沿用 revoke 模式）；④ `FamilyController` +`PUT /api/family/members/{accessId}/remark?profileId=`；⑤ 前端 `api/index.js` +updateFamilyRemark，`ProfileView.vue` 成员行「备注」按钮（ElMessageBox.prompt，≤50 字校验，空串清除，取消不动作）+ `.member-remark` 徽标 + copyInviteCode execCommand 降级（隐藏 textarea、校验返回值、双路径失败诚实提示）+ 成员列表全组样式补齐；⑥ `pom.xml` 0.10.7→**0.10.8**。
- **回归（真实执行）**：mvn **255/255**（基线 250 + FamilyServiceTest 5：owner 设置/空白清除/超长拒绝/越权 FORBIDDEN/NOT_FOUND；日志 `backend/.run/dec058-mvn.log`）；vitest **72/72**（基线 67 + ProfileView.test.js 5：clipboard 可用/降级成功/降级失败提示/备注展示修改/清空+取消）；V009 本地库连续执行两遍幂等验证通过；API 探针 **15/15**（probe_dec058.mjs：邀请接受全链路/备注 trim/403/401/400/404/清 NULL/撤销重接受备注保留）；真实浏览器 **9/9 ×2 轮**（browser_dec058.mjs，局域网 IP `http://10.138.68.165:5174` 真实非安全上下文复现→降级复制提示成功→备注徽标/刷新持久化/留空清除，0 JS 错误；样式补齐后复跑确认；截图 `backend/.run/shots058/` 已目检）。测试数据全清理（三轮临时账号 user 17–24、profile 9–12、access 7–10 带守卫 SQL 删除，leftover=0），临时 8081/5174 服务已停。明细 `docs/testing/regression-2026-12-07-family-remark-copy.md`。
- **文件清单**：`deploy/migrations/V009__profile_access_remark.sql`（新增）、`deploy/init/01-schema.sql`、`docs/design/schema.sql`、`backend/pom.xml`、`backend/src/main/java/com/hnucm/allergy/profile/ProfileAccess.java`、`backend/src/main/java/com/hnucm/allergy/family/FamilyService.java`、`FamilyController.java`、`dto/FamilyMemberView.java`、`backend/src/test/java/com/hnucm/allergy/family/FamilyServiceTest.java`、`frontend/src/api/index.js`、`frontend/src/views/ProfileView.vue`、`frontend/src/views/ProfileView.test.js`；文档：BUG_TRACKER（BUG-059+变更记录）、CURRENT_CONTEXT、PROJECT_PROGRESS、回归明细（新增）。探针/浏览器脚本/截图在 `backend/.run/`（git 忽略）。
- **经验**：HTTP 生产环境下 clipboard API 整体不可用，所有「一键复制」必须带 execCommand 降级（ResultView/RecordsView 早已如此，ProfileView 漏了）；补模板时必须同步补样式类，否则功能可用但布局崩坏；局域网 IP 浏览器测试需临时放宽本地 CORS（`--app.cors.allowed-origin-patterns` 追加，生产同源反代不受影响，非产品缺陷）；MyBatis-Plus 清空字段用 UpdateWrapper 显式 set，updateById 会忽略 null。
- **已知限制**：生产仍 **0.10.7**，本轮未部署（部署时生产库需先执行 V009，幂等）；备注仅所有者可改；execCommand 已废弃但全浏览器仍支持，正式 HTTPS 后自动走 clipboard 主路径。
- **状态**：完成。本地 **0.10.8** 已提交推送；**生产仍 0.10.7 未部署本轮改动**；IDE 8080 需 **Rebuild 后重启**加载 0.10.8。

### DEC-059：项目短板补全构思（纯文档交付，无代码改动，2026-12-07）

- **需求**：用户要求「先构思指出的短板如何补全，需要我准备和提供哪些东西」。本轮只构思不编码，实施前逐项按 SKILL §1b 确认。
- **交付**：`docs/ai-assistant/AI_GAP_CLOSURE_PLAN.md`——对全部登记短板（BUG-002/005/010/021/022/026/045/046、VectorRetriever 性能、DEC-041/050 前端存量构思、10 条 PENDING 规则、DEC-058 未部署）逐项给出方案/技术/环境/新建与修改文件/原理/用户依赖/预估工时，共 15 项分四组：A 立即可做（生产升级 0.10.8+V009、向量缓存、金标 v3 扩充、答辩材料）、B 一把 Embedding Key 解锁（语义接入+库外药名守卫+BUG-045/046 复测）、C 运营增强（域名 HTTPS/OSS 异地备份/独立生产 Key）、D 能力储备（OCR/冲突维度/邀请码作废/前端点单/PENDING 审核/覆盖缺口）。
- **核实事实**：`enable_semantic_embedding.ps1` 就绪但默认 `-Jar` 仍指 0.10.5（实施时需传 0.10.8）；v2 金标位于 `docs/ai-assistant/test-data/rag_testset_v2.json`（60 条冻结）；`ocr_pdf.py` 就绪待 Python 3.10–3.12；推荐主线 A1→A2→B1→B2。
- **用户依赖清单**：部署确认、SiliconFlow Embedding Key（最推荐）、域名+备案（可选）、OSS+RAM AK（可选）、独立 DeepSeek Key（可选）、Python 3.11 安装授权（可选）、PENDING 规则审核决策（可选）、前端增强点单（可选）。Key 交付沿用只进 env/.env(600) 约定。
- **状态**：构思完成，**未实施任何项、未动代码**；本地 0.10.8 / 生产 0.10.7 不变；等待用户挑选与提供资源后逐项启动。

### DEC-060：能力补全与扩展路线图构思（纯文档交付，无代码改动，2026-12-07）

- **需求**：用户按 6 个方向要求逐项构思补全/扩展方案并标注需提供的内容：①检索语义缺口（BUG-022/045/046）②生产落后与运营（BUG-026）③知识规模小（139 药/120 文档/78 规则，答辩数据来源质疑）④测试缺口（BUG-021，含前端无自动化 E2E）⑤论文欠账（BUG-005，工程集成创新需实验设计撑学术性）⑥扩展（相互作用检查/拍照 OCR/多 Agent 对比/长辈模式语音/NMPA 对接/RAGAS 类生成评测）。本轮只构思不编码。
- **交付**：`docs/ai-assistant/AI_CAPABILITY_ROADMAP.md`——按用户 6 方向组织，复用 DEC-059 编号（A1/A2/A3/A4/B1/B2/C1-3/D1/D6），新增 **E1 知识扩充与数据溯源（含 NMPA 公告定向采集+博查定位+审核管线，分阶段 200/300 药、DATA_PROVENANCE.md、千篇级单机容量分析）/ E2 Playwright 自动化 E2E（自建 Git 不假设 GitHub CI）/ E3 学术实验矩阵（检索消融、单 vs 多 Agent、忠实度、CRAG on/off、性能，冻结集+重复 3 次+人工抽检 20%）/ E4 药物相互作用检查（V011 interaction_rule 表+确定性引擎与 ScreeningService 同构+成分展开+30–50 对种子证据卡+INTERACTION_CHECK 白名单工具）/ E5 多 Agent 检索-校验-生成 pipeline（AI_AGENT_PIPELINE 开关，默认 single，对比实验未证明更优不上生产）/ E6 长辈模式+语音（一期 speechSynthesis/Web Speech 诚实降级，二期 SiliconFlow SenseVoiceSmall 后端代理+限额）/ E7 RAGAS 类生成忠实度评测（evaluate_generation.py，DeepSeek judge temperature 0，自实现轻量口径如实标注非原版 ragas）**。里程碑 M1 主线→M2 数据测试→M3 学术扩展→M4 运营体验→M5 论文。
- **核实事实**：用户引用「云上 0.8.0/本地 0.10.5」为 DEC-052 前旧口径，实际生产 0.10.7/本地 0.10.8（仅 DEC-058 一轮未部署）；规则表为 `knowledge_reaction`/`allergen_reaction`（V002），无相互作用表；迁移目录 `deploy/migrations/`（V010 已规划邀请码作废，相互作用用 V011）；`evaluate_rag.ps1` 已有 `-TestSet` 参数；博查 Key（WEB_SEARCH_API_KEY）已在服务器 .env；frontend 仅 vitest 无 playwright 依赖；仓库为自建 Git（106.53.194.250:90）非 GitHub。
- **用户依赖清单（9 项）**：部署确认（立即）、SiliconFlow Key（最推荐，B1/B2/E6 二期共用）、学校论文模板+答辩要求（论文线必需）、域名+备案/OSS AK/新 DeepSeek Key/Python 3.11 同意+样本（可选）、审核授权（PENDING+相互作用种子+A 级直通范围）、规模目标与前端点单确认。
- **状态**：构思完成，**未实施任何项、未动代码、未提交 Git**；本地 0.10.8 / 生产 0.10.7 不变；与 DEC-059 冲突处以 DEC-060 为最新口径；等待用户挑选后逐项按 SKILL §1b 确认启动。

### DEC-061：语义 Embedding B1 + 库外药名守卫 B2 + 向量快照 A2 + 防抖搜索 + 生产 0.10.10（BUG-022/045/046/060，2026-12-07）

- **需求**：用户四项指令——① 用户端+管理端所有搜索改 300ms 防抖实时输入搜索；② 确认生产部署（0.10.7→0.10.10，含 DEC-058 的 V009）；③ 提供 SiliconFlow Key 解锁 B1 语义 Embedding + B2 库外药名守卫（附带 A2 向量快照）；④ 提供 DeepSeek Key2 作独立生产 LLM Key（C3）。两把 Key 只进服务器 `.env`(600) 与本地进程 env，不入仓库/文档/日志。
- **构思说明（编码前已输出）**：B1 走既有 `app.rag.embedding.*` 配置接 SiliconFlow BAAI/bge-m3（1024 维），1245 分段全量重嵌入+阈值重扫；B2 新增确定性 `DrugEntityGuard`（药名词缀词典+候选实体+词典/正文双向覆盖检查），仅「检索有结果但图谱零正式关联且词典零覆盖」时判证据不足，科普提问不受影响；A2 把 VectorRetriever 改为不可变向量快照（启动预热+原子替换+懒构建双检），查询路径零 DB 读取；前端自研 300ms debounce 工具（flush/cancel/pending）接入全部搜索入口；C3 只换服务器 .env 的 LLM_API_KEY。
- **实现**：① `EmbeddingService` +embedDocumentsStrict（已配置远程时失败抛错不降级）+embedBatchWithRetry（3 次尝试 1s/2s 退避），`RagDocumentService` 3 处 reindex 路径改 strict，查询路径保留降级——修复新登记 **BUG-060（P1 Embedding 静默降级）**；② `VectorRetriever` 不可变 VectorSnapshot（volatile+预热原子替换+invalidate 置空+懒构建双检），`RagIndexWarmupListener` BM25+向量双预热；③ 新增 `rag/query/DrugEntityGuard.java`（27 药名词缀+候选 2–6 汉字+matchKey≥3），`RagSearchService` 仅 `!insufficient && formalRelations==0 && coverage==0` 时置 insufficient+INSUFFICIENT；④ 前端新增 `utils/debounce.js`（300ms）+7 单测，SearchView rx-suggest 下拉，AllergenModal/Candidates/CommonDrugs/Search + admin 6 视图共 10 处接入；⑤ `pom.xml` 0.10.8→**0.10.10**（0.10.9 为阈值扫描中间构建未部署）；`deploy/.env.example`+compose 新增 AI_EMBEDDING_BASE_URL/API_KEY/MODEL/DIM + RAG_VECTOR_MIN_SCORE 共 5 env；`enable_semantic_embedding.ps1` 默认 jar 改 0.10.10+日志重定向。
- **回归（真实执行）**：mvn **283/283**（+28：EmbeddingServiceTest 7 / VectorRetrieverTest 9 / DrugEntityGuardTest 12，WarmupListenerTest 3 适配；日志 `backend/.run/dec061-mvn.log`）；vitest **79/79**（+7 debounce）、build 通过（bundle index-BKlF6efB.js）。阈值扫描（0.10.9 语义无 B2）：0.40→v1 18/20、v2 52/60；0.45→18/20、55/60；0.50→19/20、55/60；0.55→19/20、56/60；0.60→19/20（Q14 recall=0.9688 误伤）、56/60——纯阈值治不了 V2-51/53/54（BM25 子串误召回），**选 0.46+B2**（阈值管域外 Q17，B2 管库外药名，V2-52 由「沙韦」词缀覆盖）。最终评测（REMOTE bge-m3 1024，fallback=false）：v1 **20/20**（Recall=1、MRR=0.9688、Avg=732.6ms、P95=1805ms）、v2 **59/60**（Recall=0.98、MRR=0.9057、Acc=0.9833、Avg=693.2ms、P95=2650ms）；唯一失败 **V2-23**＝桃子 OAS 专题缺失（知识缺口留 E1，金标不改）。本地探针 **9/9**（KEEP 虾 V2-21/芒果/青霉素x阿莫西林/常见过敏原；REFUSE 替格瑞洛/司美格鲁肽/帕博利珠单抗/天气 docs=0）。双预热实测 BM25 1245 分段 4744ms、向量快照 2424ms；评测期 **5 次远程瞬时失败（4×octet-stream+1×400 code20015）全部第 2 次重试吸收**（BUG-060 证据链，`backend/.run/semantic-8081.out.log`）；vectorCandidates=0 用例核实为阈值过滤非降级。扫描存档 `backend/.run/scan/`、评测存档 `test-data/rag_eval_semantic_v1/v2.json`。
- **部署（用户已确认）**：upload.ps1 -Version 0.10.10 → **V009 生产执行核对**（版本表 1/V009/V008/V007，member_remark 存在）→ 服务器 .env **14 变量**（APP_VERSION=0.10.10、RAG_VECTOR_MIN_SCORE=0.46、AI_EMBEDDING_MODEL=BAAI/bge-m3、**LLM_API_KEY 换独立生产 Key2＝C3 完成**；旧配置备份 .env.bak-0.10.7）→ deploy.sh up 自动预备份 `allergy_llm_20261207_201740.sql.gz`（**932,172B**）→ backend/nginx 0.10.10 healthy、mysql 8.0.34 未动 → 生产 reindex **120 文档/1245 分段 bge-m3 61,973ms code=0** → `verify_prod_0105.mjs` **21/21**（静态资源实拉 index-BKlF6efB.js 1,223,037B / index-xqLVvUcB.css 388,494B、双登录、药品 total=4、RAG docs=5 来源完整、KNOWLEDGE_BASE、筛查 HIGH/MATCHED 无绝对安全、SSE 167 事件 done、审计 total=48、40301/401；测试会话 47–49 清理）→ 生产探针 **6/6**（demo 登录 258ms；芒果 insuff=false docs=3 top1=芒果专题 1749ms；替格瑞洛 287ms/司美格鲁肽 1695ms insuff=true B2 生效；家属备注路由未登录 **401 code=40101 非 404**；口语虾变体 insuff=false docs=5 但 top1=美洛昔康说明书＝已知限制）。一致性补证：精确 V2-21 生产 Top5 含海鲜过敏文档（vec=0.6117, rank4）。回滚 `deploy.sh rollback 0.10.7` 可用；MiShop(:18080)/TCM(:18081)/宿主 nginx 未动。
- **文件清单**：后端 `pom.xml`、`rag/RagIndexWarmupListener.java`、`rag/RagSearchService.java`、`rag/document/RagDocumentService.java`、`rag/embedding/EmbeddingService.java`、`rag/retrieval/VectorRetriever.java`、新增 `rag/query/DrugEntityGuard.java`；测试新增 `EmbeddingServiceTest`/`DrugEntityGuardTest`/`VectorRetrieverTest`、适配 `RagIndexWarmupListenerTest`；`deploy/.env.example`、`deploy/docker-compose.prod.yml`；`scripts/enable_semantic_embedding.ps1`；前端新增 `utils/debounce.js`+`debounce.test.js`、`components/AllergenModal.vue`、`views/{Candidates,CommonDrugs,Search}View.vue`、`views/admin/` 6 视图；文档：BUG_TRACKER（BUG-060 新增+022/026/045/046 状态+变更记录）、CURRENT_CONTEXT、PROJECT_PROGRESS、本文件、AI_RAG_DESIGN、AI_RAG_OPTIMIZATION_PLAN §10、DEPLOYMENT_ACCEPTANCE §11、AI_GAP_CLOSURE_PLAN/AI_CAPABILITY_ROADMAP 状态行、回归明细（新增）、评测存档 v1/v2（新增）。Key 不入任何仓库文件。
- **经验**：① Embedding 静默降级是隐性故障——已配置远程时 reindex 必须 strict 失败+重试，否则整库向量悄悄变哈希、语义检索失效且无告警；② 纯阈值治不了 BM25 子串误召回（库外药名的通用词高分命中），需要确定性实体守卫分层兜底；③ SiliconFlow 远程瞬时失败（octet-stream/400 code20015）真实存在但第 2 次重试全部可吸收，重试预算要实测；④ 语义模型对库外查询也会给 0.4–0.6 余弦分，哈希时代的阈值不能沿用，必须重扫；⑤ IDE 运行配置未注入 AI_EMBEDDING_* 时本地 8080 仍走哈希降级，交接必须写明 env 注入步骤。
- **已知限制**：V2-23 桃子 OAS 专题缺失（留 E1 知识扩充）；口语变体排序不稳定（「吃完虾嗓子痒」Top5 全药品说明书，留 rerank/金标 v3）；B2 对无识别实体的口语药类问句可能过拒（保守取舍）；远程嵌入 P95 1805/2650ms 高于哈希 286ms；查询路径持续失败仍降级哈希（BM25 仍工作，可用性优先）；0.46 为 120 文档库经验值，扩库需重扫；语义 0.30 首轮 v1 17/20、v2 51/60 仅会话记录未存档；防抖未做浏览器逐输入专项（单测+构建+部署覆盖）；IDE 未注入 AI_EMBEDDING_* 前走哈希；生产自签名证书/备份同盘/无域名（C1/C2 仍欠）。
- **状态**：完成。**生产=本地=0.10.10**；已提交并推送远程（**188956d**）；2026-12-07 用户常设授权：新功能完成后自动 commit+push（已写入交接 SKILL §〇 第 7 条）；IDE 8080 需 **Rebuild 后重启**加载 0.10.10，语义检索需在运行配置注入 AI_EMBEDDING_* + RAG_VECTOR_MIN_SCORE=0.46；`start-8081.ps1` 默认 -Jar 仍指 0.10.6，需显式传 0.10.10。

### DEC-062：求职项目介绍与模拟面试材料（纯文档交付，无代码改动，2026-12-07）

- **需求**：用户要求以「大学生应聘 AI 应用开发工程师」视角生成 MD 文件：介绍描述本项目 + 模拟面试官可能提问并作答。
- **交付**：新增 `docs/career/AI_PROJECT_INTERVIEW.md`（新目录 docs/career/），7 节：① 简历版项目描述（可直接粘贴，5 条带数字 bullet）② 项目全景（背景/功能/架构图/技术栈/数据规模/AI 全链路）③ 六大技术亮点（问题→方案→效果）④ **24 道模拟面试问答**（项目动机/RAG 检索/Agent 工程/医疗安全隐私/性能测试生产/开放反思，含 AI 辅助开发的诚实口径）⑤ 已知限制与诚实话术表 ⑥ 关键数字速记表 ⑦ 数字出处文档索引。
- **事实核对**：全部数字取自仓库实测记录并逐项核对——`pom.xml`（0.10.10 / Spring Boot 3.2.5 / Java 17 / MyBatis-Plus 3.5.7 / JJWT 0.11.5 / POI 5.2.5 / PDFBox 3.0.3）、`package.json`（Vue 3.5 / Vite 5.4 / Element Plus 2.8 / ECharts 6）、`application.yml`（RRF k=60、外部搜索限额 50/人/日+全局 200/日+30s 间隔+6s 超时、LLM 15s/5s/500ms、分段 450 字、TopK 5）、`SecurityConfig`（BCrypt）、`AgentController`/`ChatService`（SseEmitter）、前端 `ai.js`（fetch+ReadableStream+AbortController）、`WebSearchProperties`（限额 10→50 注释）；评测/压测/部署数字引 DEC-047/052/056/061 回归文档。无 Key、无账号密码、无 SSH 细节。
- **范围**：纯文档，零代码改动、不部署、无新 BUG；后端保持 0.10.10，生产不变。
- **状态**：完成。按 SKILL §〇 第 7 条常设授权提交并推送远程。

### DEC-063：软件工程与全栈答辩 100 问（纯文档交付，无代码改动，2026-12-08）

- **需求**：用户要求「再模拟 100 道可能的软件工程和全栈相关的答辩问题，可以去搜索参考」。web_search 工具连续多次返回空结果不可用，改为按常见答辩提问方向 + 仓库实测事实自建题库（已向用户说明）。
- **交付**：新增 `docs/career/SE_FULLSTACK_DEFENSE_100.md`，10 组 × 10 题 = 100 题：A 需求分析与选题价值 / B 软件过程与项目管理 / C 架构与 UML 设计 / D 数据库设计 / E 后端工程 / F 认证授权与 Web 安全 / G 前端工程 / H 前后端联调 REST 与网络 / I 测试与质量保障 / J 部署运维与综合答辩；另含答辩策略 5 条 + 附录 3 条高频追问链（JWT 链 / 规则引擎链 / 部署链，锚点对应正文题号）。与 DEC-062 AI 篇分工：本篇聚焦软件工程与全栈基础，AI 只在与工程交叉处出现（降级、审计、限额、评测），两篇不重复、数字一致。
- **事实核对**：全部回答映射仓库实测记录——28 Controller / 31 Service、37 表 / 38 外键、Compose 三容器（internal data 网络、内存 512/768/64m、容器 Nginx 绑 127.0.0.1:8090）、备份日 7 周 4 + DEC-034 真实恢复演练、k6 压测（1940 请求 0 失败 / SSE 7108 事件 0 错误 / RSS 峰值 913.3MB / MySQL 连接恒 11）、金标 v1 20/20 + v2 59/60（MRR 0.9057、唯一失败 V2-23 桃子知识缺口）、mvn 283 / vitest 79、阶段七 169 条验收、BUG-048/049/053/054 生产逃逸复盘、DEC-052 19/19 + DEC-061 21/21 生产断言；actuator 依赖经 pom.xml 核实、AI 篇 Q8/Q9 交叉引用经标题核实。无 Key、无账号密码、无 SSH 细节。
- **范围**：纯文档，零代码改动、不部署、无新 BUG；后端保持 0.10.10，生产不变。
- **状态**：完成。按 SKILL §〇 第 7 条常设授权提交并推送远程。

### DEC-064：文档总索引与项目学习指南（纯文档交付，无代码改动，2026-12-08）

- **需求**：用户要求「把先前要求的开发记录 和AI开发记录文档 全部整理出来 然后整理一份该项目的学习文档」。
- **交付**：① 新增 `docs/DOCUMENT_INDEX.md`——全仓库文档总索引，9 节：项目管理 6 份（含协作 SKILL 入口）、AI 助手 23 份按 6 组分类 + test-data 资产、测试 5 报告 + **21 份回归→DEC 映射表** + 结果 JSON、部署 4 份 + deploy/ 资产表、设计与接口（design/interface-design）、career 2 份、scripts 分组清单、根目录与本地辅助（backend/.run 不入仓库）、5 场景阅读顺序；头部注明事实口径（0.10.10）与权威冲突规则。② 新增 `docs/LEARNING_GUIDE.md`——项目学习指南，15 节：项目一页纸（含五条铁律）、阶段 0–8 学习路线（环境启动/数据库建模/后端骨架/认证安全/前端工程/AI 全链路五小节/测试五层/部署运维/演进方向）、十大设计决策、TOP10 踩坑复盘、10 条动手练习、20 条术语表、延伸阅读；全部路径、配置与数字取自仓库真实文件与实测记录。
- **事实核对**：文档清单经 `rg --files docs` 逐一核实（project-management 6 / ai-assistant 23 / testing 5 报告+21 回归 / deployment 4 / career 2）；回归→DEC 映射对照 CURRENT_CONTEXT 更新栏逐条核对；代码事实经目录与源码核实（后端 20 业务包、7 个 AgentTool 实现、ToolRegistry 白名单、ChatService.java:143 SseEmitter 180_000L、前端 10 用户+7 管理视图、components/assistant 三卡片、utils/debounce 等）；application.yml 全量配置核对（RRF k=60、分段 450/80、外部搜索 50/200/30s/6s、LLM 15s/5s/重试2/500ms、工具 8s、审计 90 天 03:30、bge-m3/1024）；pom.xml 0.10.10、package.json 0.3.0（指南如实标注前端版本号不同步）；BUG 编号实际 54 个（034–039 未启用）；37 表=基线 20+V002 9+V003 3+V004 2+V005 2+V008 1 逐表核对。
- **诚实口径**：索引显式标注过时文档——project-management/DEVELOPMENT_PLAN.md 为 2026-11-29 早期快照（进度以 PROGRESS/CURRENT_CONTEXT 为准）、OPENAPI.yaml 初版 20 路径未同步 28 Controller（以运行时 Swagger 为准）、CRAG 评审原文 10 次/日为历史口径（现行 50，DEC-037）、PROJECT_OVERVIEW 主体为 11-25 快照+修订；TEST_REPORT.md 含测试账号信息，标注仅限内部查阅，未复制任何凭据进新文档。
- **范围**：纯文档，零代码改动、不部署、无新 BUG；后端保持 0.10.10，生产不变；无需回归测试（沿用 mvn 283 / vitest 79 基线）。
- **状态**：完成。按 SKILL §〇 第 7 条常设授权提交并推送远程。

### DEC-065：项目完成进度总核对与进度文档刷新（纯文档交付，无代码改动，2026-12-08）

- **需求**：用户要求「更新当前项目的完成进度」，对全项目完成度做事实总核对并刷新进度文档。
- **事实核对**（rg / git 实证）：pom.xml **0.10.10**、package.json 0.3.0，生产=本地=0.10.10（DEC-061）；后端 **27 Controller / 32 Service**（旧文档口径 28/31 有误）、前端 **10 用户视图 + 7 管理页面**、7 个 AgentTool 实现、37 张业务表、BUG 共 54 个其中 **7 项未关闭**（002 已知限制 / 005 待处理 / 010 处理中 / 021 待处理 / 022 已知限制 / 026 已知限制 / 046 部分解决；BUG-012 已修复）；OPENAPI.yaml 实数 **20 路径**（旧写 18 有误）；UML 用例×2/类/家属类/时序/状态/活动/通信图（svg+png，commit 22abf66）与 7 页 ER_DIAGRAM.drawio（37 实体/381 属性，DEC-051）已交付，架构图仅 AI 子系统一张，**无系统级架构总览图、无 SRS**；测试基线 mvn **283/283**、vitest **79/79**（DEC-061）、阶段七 **169/169 P0=0**（DEC-033）、k6 **1940 请求 0 失败**（SSE 7108 事件 0 错误、RSS 峰值 913.3MB，DEC-047）、语义 v1 **20/20 MRR 0.9688** / v2 **59/60 MRR 0.9057**（唯一失败 V2-23 桃子 OAS 留 E1）、生产 API **21/21**（DEC-061）、DEC-057 审计 **78/78** + 浏览器专项 **12/12** + 全链路 **9/9**；知识数据 139 药（jpg 128/svg 10/无图 1）、290 成分、220 关联、APPROVED 78 + PENDING 10、RAG 120 文档/1245 分段/160 来源、bge-m3 1024 维。
- **交付**（7 文件）：① PROJECT_PROGRESS.md——头部日期、§2 阶段二/三/四补证据、**阶段六/七/八升已完成**、阶段九补基线、阶段十改「部署完成+文档大部分完成」、§3 三 bullet 重写（7 已完成/3 部分完成）、§4 成果表刷新并新增数据成果行、§5 重写（1/2/3/5/6/12/13 项+新增 14–17 项缺口清单）、§8 追加本里程碑；② CURRENT_CONTEXT.md——当前阶段行尾、十六更新栏、§A 首段计数与结尾、§H 项 3 重写；③ DEVELOPMENT_LOG.md 本条目；④ BUG_TRACKER.md——BUG-005/010 备注按已交付证据更新（状态与日期不动）；⑤⑥⑦ DOCUMENT_INDEX.md / LEARNING_GUIDE.md / SE_FULLSTACK_DEFENSE_100.md——28/31→27/32 计数更正（含答辩 100 问「用户端 8 路由」→10 视图）。DEVELOPMENT_LOG 历史条目（DEC-063/064 的 28/31）按「不改写历史」原则保留。
- **范围**：纯文档，零代码改动、不部署、不打 tag、无新 BUG；后端保持 0.10.10，生产不变；无需回归测试（沿用 mvn 283 / vitest 79 基线）；密钥扫描 docs/ 零命中。
- **状态**：完成。按 SKILL §〇 第 7 条常设授权提交并推送远程。

### DEC-066：BUG-005/BUG-021 修复执行方案构思（纯文档交付，无代码改动，2026-12-08）

- **需求**：用户要求「构思修复方案 BUG-005 正式 SRS、文字用例、系统级架构图；测试缺口：数据库断连注入、小时级浸泡、更高并发、前端 E2E」。本轮仅构思（SKILL §1b），实施待用户确认。
- **环境实证**：本机无 Docker（`docker` 命令不存在，DEC-059 D6 假设不成立）；MySQL 8.0.34 二进制在 `D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin\mysqld.exe`，可起第二实例；共享库 3306 不可动；k6 v2.4.0 在 `backend/.run`；drawio 桌面版 `D:\draw\draw.io\draw.io.exe`（DEC-046/051 已用 CLI 导出）；actuator 依赖已在 pom、prod 仅暴露 health、SecurityConfig 仅放行 `/actuator/health`；`DB_URL`/`SERVER_PORT` 环境变量可覆盖；frontend 未装 playwright（DEC-054 起有 Playwright+本机 Chrome 先例）；路由实证 10 用户视图+7 管理页面。
- **交付**：新增 `docs/project-management/BUG005_BUG021_FIX_PLAN.md`（T1–T7 每包含方案/技术/环境/新建修改文件/原理/验收/工时）：T1 隔离测试栈（mysqld 第二实例 3307 + 后端 8082 + vite 5174，datadir 入 `backend/.run/teststack/`，种子=schema+V002–V009+知识数据）；T2 E03 三段注入（taskkill 崩溃/重启恢复≤60s 无需重启后端/mysqladmin 优雅停机，新建 `scripts/verify_db_failover.ps1`）；T3 `MANAGEMENT_ENDPOINTS` 环境变量控制 actuator 暴露（默认 health 生产不变）+ admin token 采集 Hikari 指标 + `scripts/loadtest/k6_stress.js` 20→50→100 VU（SSE 5→10，真实 DeepSeek）；T4 `k6_soak.js` 60 分钟低负载 + 15s 采样 RSS/Hikari/连接数（判据区分 JVM 平台期与真泄漏）；T5 Playwright E2E 10–12 spec 于 `frontend/e2e/`（channel chrome 复用本机浏览器零下载，跑隔离栈，覆盖 DEC-055/057/058 回归场景）；T6 SRS `docs/requirements/SRS.md`（29148 简化模板 + FR/NFR 编号 + 需求追踪矩阵 + 权限矩阵附录，只写已实现需求）；T7 `docs/requirements/USE_CASES.md` + `scripts/generate_architecture_drawio.mjs` 生成 `docs/design/ARCHITECTURE.drawio` 两页（系统总览+模块划分）+ drawio CLI 导出 2 PNG。执行序 T1→T2→T5→T3→T4（浸泡后台跑时并行写 T6/T7）；总工时约 4.5–5.5 天。
- **范围外**：金标 v3（A3）、E05 集成触发、课程报告/PPT/演示脚本（BUG-010）；零代码改动、不部署、不触碰共享库 3306/IDE 8080 进程/生产。
- **用户确认项**：方案与范围确认（必需）；知悉约 200–300 次真实 DeepSeek 调用（开发 Key，元级成本）；无需新 Key/新安装（不装 Docker）。
- **状态**：构思完成，未实施。同步更新 BUG_TRACKER（005/021 备注+变更记录行）/CURRENT_CONTEXT（十七更新+§H 指针）/PROJECT_PROGRESS（§5 1/2/14 项+里程碑行）/DOCUMENT_INDEX（项目管理 6→7 份）。按 SKILL §〇 第 7 条常设授权提交并推送远程。

### DEC-067：BUG-005/BUG-021 修复实施（T1–T7，完成，2026-12-08→12-09）

- **需求**：用户确认 DEC-066 方案全部 T1–T7（「确认 完成后同步更新所有文档」）。执行序 T1→T2→T5→T3→T4（浸泡 60min 后台跑，期间写 T6/T7）。全部开发机口径，不部署；共享 MySQL 3306、IDE 8080、vite 5173、生产 101.37.241.65 全程零接触；压测/浸泡/E2E 互不同时运行。
- **T1 隔离测试栈（完成）**：新增 `scripts/teststack/teststack.ps1`（start / stop / status / seed，`-WithFrontend` 可选起 vite 5174）。MySQL 8.0.34 第二实例：datadir `D:\mysql\allergy-teststack`（纯 ASCII，见踩坑①）、端口 3307 仅绑 127.0.0.1、root 空密码仅本机；PID 记录 `backend/.run/teststack/mysql.pid`，新增 Get-PortOwner / Sync-MySqlPid 双校验（端口持有者 PID + 命令行含 datadir 才认领，防杀错进程）。后端 8082 跑 0.10.10 jar，`DB_URL`/`SERVER_PORT`/LLM/Embedding 全部环境变量注入（bge-m3 口径同 IDE），零业务代码改动。种子=schema+V002–V009+测试账号（user/admin，口径同仓库既有脚本）。新增 `scripts/teststack/sync_knowledge_from_dev.ps1`：`deploy/seed/knowledge_data.sql.gz` 为 101 文档旧快照，改用 mysqldump `--single-transaction` **只读**导出共享库 23 张知识表（139 药/120 文档/1245 分段/78 APPROVED 规则）导入隔离库，不复制任何用户数据表，导入后触发 RAG 重建索引。
- **T2 E03 运行时断连注入（完成，18/18 PASS）**：新增 `scripts/verify_db_failover.ps1`，证据 `docs/ai-assistant/test-data/db_failover_20261208-222245.json`（第三轮最终版；中间产物 221110 已删除）。
  - 前置 5 项 PASS（隔离栈 health UP、登录 200、药品 200、RAG 有证据、PID=3307 端口持有者校验）。
  - 段 1 taskkill /F 崩溃注入：health 变 DOWN（≤30s）；登录 HTTP 500 + code=50001 统一 JSON 错误体（无堆栈泄露），等待 ~30s 受 Hikari connectionTimeout 默认 30s 约束；带 token 药品查询 401 + code=40101 ~30s（JwtAuthFilter 查库失败 fail-closed，属正确安全行为）；SSE 返回受控 JSON 错误、无伪造风险结果（noFake=true）。断连期间请求进不了 Agent，toolAuditDuringOutage 为空——作为 E05 部分证据如实记录，不虚构工具超时审计。
  - 段 2 重启恢复：同 datadir 重启 mysqld 后 **11s** 登录恢复 200，后端 PID 23348 全程不变（Hikari 自动重建连接，无需重启后端），health UP，RAG 检索有证据命中。
  - 段 3 mysqladmin shutdown 优雅停机：health DOWN / 登录 500 受控错误，重启后再次恢复，后端 PID 仍不变。计划内停机与崩溃两条路径均覆盖。
- **踩坑记录（真实发生）**：①本机中文主机名「电脑」+ ANSI 代码页导致 mysqld --initialize 的 datadir 路径解析失败 → datadir 改纯 ASCII `D:\mysql\allergy-teststack`；②机器重启后 PID 复用 + PID 文件滞后导致差点杀错进程 → 脚本加端口持有者校验，命令行含 datadir 才认领，函数内 Write-Host 防返回值管道污染；③actuator 响应 Content-Type 为 `application/vnd.spring-boot.actuator.v3+json`，Invoke-WebRequest 的 .Content 返回 byte[] → 探针需 `[Text.Encoding]::UTF8.GetString(...)`；④SSE 断连断言初版按「事件流内 error」写，实际 JwtAuthFilter fail-closed 在进 Agent 前就返回受控 JSON → 断言语义改为接受受控 JSON 错误（安全行为正确）；⑤22:14 机器重启全栈进程消失 → `teststack.ps1 start -WithFrontend` 一键恢复；⑥前两轮 false start（脚本自身缺陷修复后重跑），只保留最终轮证据。
- **T5 前端 E2E（完成，20/20 PASS）**：新增 `frontend/playwright.config.js`（testDir `./e2e`、workers=1、retries=0、timeout 120s、channel:'chrome' headless 复用本机 Chrome 零浏览器下载、webServer 自动起/复用 vite 5174→8082）与 `frontend/e2e/` 12 文件（helpers.js + 11 spec，共 20 测试）。`package.json` 增 `test:e2e`；根 `.gitignore` 增 `frontend/test-results/`、`frontend/playwright-report/`。
  - 覆盖：认证 5（错密码 BUG-053 / user / admin / 未登录 redirect / 失效 token DEC-055）、建档协议 2、管理端守卫 3、档案 2（新建+切换+过敏原 BUG-056；家属邀请全链路 BUG-057/059：生成→剪贴板复制→admin 接受→备注→改权限→移除）、查药筛查 1（规则引擎 HIGH 权威展示 + AI 仅解释）、用药/反应记录 1（录入→删除闭环）、常见药品 1（真实图片 BUG-050 + 详情 + 防抖筛选）、AI 助手 2（真实 DeepSeek SSE + 证据卡 + 多轮同会话 + 历史删除；话题门禁确定性拒答）、管理端药品 1（防抖搜索+新增+编辑停用+成分关联）、规则审核 1（筛选+新建待审核+驳回闭环）、对话审计 1（真实问答种数据+用户名过滤+消息/证据/工具审计抽屉）。
  - 首轮 15/20，5 个失败均为测试侧问题，未发现产品缺陷：①含药品实体的问题被 `AgentOrchestrator.prepare` 确定性路由到 DRUG_LOOKUP，而证据卡只由 KNOWLEDGE_SEARCH/RISK_SCREENING 结果装配（buildEvidence）→ 两处真实问答改用无药品实体、且在 RAG 语义评测集有金标文档的「牛奶过敏和乳糖不耐受是一回事吗」（top1=牛奶过敏与乳糖不耐受的区别），确定性走 KNOWLEDGE_SEARCH；②AdminDialog 有两个「关闭」（× 的 aria-label 与页脚文字按钮）触发 strict mode 冲突 → 改用 `.admin-modal__close`；③Vue Router 不对 query 斜杠做百分号编码，`redirect=%2Frecords` 断言错误 → 改 `new URL().searchParams.get('redirect')` 语义断言；④`injectAuth` 的 addInitScript 每次导航重新注入，401 清态后失效 token 又被写回 → 失效 token 测试改先加载同源文档再一次性 `page.evaluate` 写入；⑤后端规则查重不区分审核状态（AdminKnowledgeService.createRule），驳回的 E2E 规则永久占用「成分+过敏原+匹配方式」组合 → 测试先经 API 取全量规则与下拉同口径前 50 条基础数据，预计算空闲 UNCERTAIN 组合，保证可重复执行（无删除规则接口，不做 DB 直写）。
  - 验证：全量 **20/20 PASS（48.1s，2026-12-08 22:47 轮）**，零 skip；vitest **79/79** 不回归（vite.config test.include 仅 src/**/*.test.js，与 e2e 目录互不干扰）。回归记录 `docs/testing/E2E_REGRESSION_20261208.md`。
  - 已知限制：单 worker 串行；2 个真实 DeepSeek 测试依赖外网与 API 配额（整体超时分别放宽至 300s/240s，断言不放宽）；证据卡断言依赖意图路由确定性，路由规则变更时需重选用例问题。
- **T3 Hikari 指标 + 更高并发压测（完成，k6 exit=0 全阈值通过）**：
  - 代码：`EmbeddingService.embedQuery` 新增查询向量有界 LRU 缓存（1024 条 ≈4MB；只缓存 REMOTE 非 fallback，降级哈希不入缓存防 BUG-060 混检）+3 单测；`application.yml` +management 段 `${MANAGEMENT_ENDPOINTS:health}`（默认生产行为不变）；pom **0.10.10→0.10.11**，mvn **286/286 PASS**；`teststack.ps1` 默认 Jar 同步。SecurityConfig 零改动（JwtAuthFilter 全路径解析 Bearer，admin token 实测可访问 /actuator/metrics）。
  - **实施偏差**：原方案假设 rag 为纯 DB/缓存路径，实测 embedQuery 无缓存、每查询远程调 SiliconFlow，100 VU 会打爆外部 API；故先加缓存再压测（预热 6 条查询），稳态 rag 为 BM25+向量快照+DB 路径。
  - 脚本：新增 `scripts/loadtest/k6_stress.js`（drug/rag 阶梯 20→50→100 VU 各 25s 稳态窗 + SSE 5→10 VU，stage 标签分阶段阈值）+ `run_stress.ps1`（admin 登录→metrics 检查→预热→5s 采样 Job→k6）；DEC-047 基线脚本冻结未动。
  - 结果（22:58:13–23:03:47，证据 `docs/ai-assistant/test-data/loadtest/*-20261208-225810.*`）：23539 请求 **0 失败**、46913 断言 100%、23538 迭代 0 中断（drug 11777 / rag 11598 / SSE 163）；drug p95 总体 9.99ms（vu100 段 10.14ms）、rag p95 21.95ms（vu100 段 22.24ms）、SSE p95 2.87s / 22366 事件 / **0 错误**。资源：RSS 峰值 784.1MB、MySQL 连接恒 11、**Hikari active 峰值 3/10、pending 恒 0、timeout 0**——100 VU（≈200 req/s）下池远未饱和（服务时间 6–14ms，理论需 1.3–2.9 连接与实测吻合），"池满排队"未出现，如实记录。
  - 踩坑：①k6 v2.4 summary-export 指标数值直接在 metric 对象下（无 `.values` 包装层），按旧假设 PS 取值全空，`run_soak.ps1` 判读函数已修正；②嵌套 `powershell -NoProfile -File`（PS 5.1）按 ANSI 读 UTF-8 无 BOM 脚本致乱码解析错，须外层 shell 直接 `& .\scripts\...ps1`；③`-ManagementEndpoints health,metrics` 必须加引号否则逗号解析成数组。
  - 回归记录 `docs/testing/LOADTEST_STRESS_20261208.md`（含已知限制：sleep 0.5s 限制发压速率、缓存未命中路径与长回答 SSE 未覆盖、开发机口径）。
- **T4 60 分钟浸泡（完成，overallPass=true）**：新增 `scripts/loadtest/k6_soak.js`（5 VU 混合负载 drug/rag/SSE 持续 60min，前后半程失败率与 SSE 零错误阈值）+ `run_soak.ps1`（admin 登录→metrics 检查→预热→15s 采样 Job 含 60s 冷却段→k6→自动判读，判读函数按 k6 v2.4 summary 扁平结构取值）。
  - 结果（stamp `20261208-231012`，k6 窗口 2026-12-08 23:10:13→12-09 00:10:35，资源采样 61.35min/244 点，后端 pid 38744 全程不变）：**1551 请求 0 失败**、checks 2997/2997、1550 迭代（drug 722/rag 725/SSE 103），前后半程失败率均 0%；drug p95 12.00ms、rag p95 51.27ms、SSE p95 2.84s/13832 事件 0 错；RSS 起 776.0/峰 778.5MB→后 30min 均值 588.69MB（低于前 30min 762.23MB，G1 归还内存），斜率 **−3.918MB/min**、leakSuspect=false；Hikari pending 前后峰值均 0、timeout 0，MySQL Threads_connected 恒 11，后端 ERROR 行 0。
  - 证据三件套 `docs/ai-assistant/test-data/loadtest/{k6-soak-summary,soak-analysis,soak-resource}-20261208-231012.*`；回归记录 `docs/testing/LOADTEST_SOAK_20261208.md`。已知限制：5 VU 低负载浸泡验证的是稳定性而非容量上限；开发机口径。
- **T6 SRS（完成）**：新增 `docs/requirements/SRS.md`——9 章：引言 / 总体描述（用户角色、五条铁律设计约束）/ 功能需求 FR 9 组（AUTH/DRUG/SCREEN/PROFILE/FAMILY/RECORD/AI/ADMIN/KG）/ 非功能需求 NFR 4 组（性能/安全隐私/可靠性/可用性可维护性，逐条标注实测出处）/ 外部接口 / 数据需求 / 需求追踪矩阵（FR↔UC↔测试证据）/ 附录 A 权限矩阵 / 已知限制与范围外声明；NFR-REL-04 浸泡判据与 T4 实测结果入表。
- **T7 文字用例 + 系统架构图（完成）**：新增 `docs/requirements/USE_CASES.md` **22 个文字用例**（用户端/管理端/授权与系统三组，含主流程/备选流/异常流与前置后置条件，§4 覆盖核对与 SRS 追踪矩阵互指）；新增 `scripts/generate_architecture_drawio.mjs` 生成 `docs/design/ARCHITECTURE.drawio` **2 页**（页1 系统总览 40 单元/17 连线：前端/后端/AI 子系统/外部服务/数据层；页2 后端模块依赖 67 单元/41 条依赖边），draw.io CLI（`D:\draw`）导出 `architecture-page1-overview.png` / `architecture-page2-modules.png` 逐张目检。
- **踩坑（T7，真实发生）**：①draw.io CLI `-p` 页码从 **1** 起（导出页2 须 `-p 2`，与数组下标习惯不同）；②draw.io 为 GUI 子系统程序，shell 直接调用立即返回不等导出完成 → 必须 `Start-Process -WindowStyle Hidden -Wait` 确保 PNG 写完再目检；③页1 外部服务连线 ortho 自动路由穿过规则引擎/审计箱 → `edge()` 增加 points/exit/entry 参数，llmc→ds、rag→sf、rag→bing、bing→bocha 四条改锚点+走廊折线（x=710/745/780，y=845/858），内部两条改走 x=285/485 走廊，重导复检**零穿框零压边**（仅正常边-边交叉）。
- **当前栈**：MySQL 3307（pid 5884）、后端 8082（**pid 38744，0.10.11 jar** + bge-m3 + MANAGEMENT_ENDPOINTS=health,metrics）、vite 5174（pid 15256）。
- **状态**：**T1–T7 全部完成**（执行序 T1→T2→T5→T3→T4→T6/T7）。**BUG-005 置已解决**（SRS/22 用例/两页架构图交付）；**BUG-021 置部分解决**（断连/浸泡/并发/E2E 四缺口收口，剩金标 v3+对抗 30 与 E05 集成触发）。本地基线 **0.10.11**（mvn 286/286），生产仍 0.10.10（部署不在本轮）。收尾同步更新 BUG_TRACKER / CURRENT_CONTEXT / PROJECT_PROGRESS / DOCUMENT_INDEX / AI_TEST_REPORT §10 指针 / COVERAGE_CLOSURE_REPORT，按 SKILL §〇 第 7 条常设授权分三包提交推送（T4 浸泡包 / T6+T7 文档包 / 收尾包）。

### DEC-068：四阶段优化构思与可行性评估（纯文档交付，无代码改动，2026-12-10）

- **需求**：用户提出四阶段优化清单（①RAG 评估体系 ②Agent 工程 ③Python AI 服务 ④AI 工程化），要求构思方案、分析可行性、评价是否值得进行；同时下达新常设规则：**从现在开始只有用户明确要求才 git commit/push**（作废 2026-12-07 的自动提交常设授权）。本轮仅构思（SKILL §1b），实施待用户逐阶段确认。
- **事实核实**（评估依据，全部有出处）：语义 bge-m3 已上线（DEC-061，v1 20/20 MRR 0.9688 / v2 59/60 MRR 0.9057，唯一失败 V2-23 桃子 OAS 留 E1）；evaluate_rag.ps1 已有 Recall@5/MRR/准确率/拒答率/分类别/forbiddenTerms/阈值扫描，**无 NDCG、无生成侧忠实度、无干净通道消融**（RrfFusionService 候选池恒合并，weight=0 不等于关闭通道）；Agent 机制已齐（7 工具白名单/≤5 次调用/8s 超时/KNOWLEDGE_SEARCH 重试一次/全审计/工具内参数校验），管理端**无成功率/完成率统计接口**；DeepSeek 超时 15s/重试 2/无 Key 本地模板降级已齐，**llm 包不采集 usage/token**（rg 核实，SSE 未请求 include_usage）；本机 Python 仅 3.15（py -0p），FastAPI/Pydantic/LangGraph 需装 3.11/3.12；隔离栈 3307/8082/5174 在跑（pid 5884/38744/15256）。
- **交付**：新增 `docs/ai-assistant/AI_FOUR_STAGE_OPTIMIZATION_PLAN.md`（DEC-068）：§0 基线事实表 + 四阶段逐项现状/缺口/方案（含新建修改文件）/可行性/价值/工时 + 总评与推荐顺序 + 用户提供清单 + 红线 + 与 GAP_CLOSURE/CAPABILITY_ROADMAP 映射。结论：**阶段一强烈值得最优先**（3–4.5 天：金标 v3 分级相关度 0/1/2 支撑 NDCG、忠实度双轨=确定性实体核对+DeepSeek judge 人工抽检≥20%、RAG_BM25_ENABLED/RAG_VECTOR_ENABLED 通道消融、报告 AI_RAG_EVALUATION_V3.md）；**阶段二值得**（1.5–2 天：状态机文档节、ToolRegistry 统一校验+7 工具负向矩阵、E05 隔离栈真实注入、多轮上下文专项、/api/admin/ai/stats 成功率/完成率）；**阶段三有条件值得**（2–3 天可选轻量：ai-eval-service/ FastAPI+Pydantic v2 离线评测 sidecar，Python→Spring Boot 单向调用 Java 零改动，LangGraph CRAG 原型仅研究对比，不进生产关键路径——1.8GB 共享机放不下、规则引擎权威红线不变）；**阶段四值得**（1.5–2 天+部署 0.5–1 天：usage 采集+V010 新表 ai_llm_usage、成本估算、延迟统计、降级注入测试、一键质量回归 runner、部署收口 BUG-010）。推荐顺序 **1→2→4统计→3可选→4部署**；核心约 6–8.5 天、全量约 10–14 天；无需新 Key。
- **SKILL 修订**：§〇.1/§〇.7/§四/§七/§八 五处「功能完成自动 commit+push 常设授权」全部改为「**仅用户明确要求时 commit/push**（2026-12-10 用户指示）」；密钥扫描、合并/tag/部署/删文件/表结构变更逐次确认等其余约束保留。DOCUMENT_INDEX 协作规范行同步。历史 DEC 条目中的「按常设授权提交」为当时事实，不改写。
- **用户确认项**：阶段选择与顺序（必需）；任务完成率定义认可（阶段二）；Python 3.11/3.12 安装同意（选三）；V010 新表同意（选四统计）；部署逐次确认（四收口）；judge 人工抽检（建议）。
- **状态**：构思完成，**未实施、未提交**（按新规则等待用户明确指示）。同步更新 SKILL / BUG_TRACKER（变更记录行）/ CURRENT_CONTEXT（二十更新+§H 指针）/ PROJECT_PROGRESS（头部+里程碑行）/ DOCUMENT_INDEX（日期/DEC 范围/协作规范/AI 文档 23→24 份+2.6 新增行）。本地 0.10.11 / 生产 0.10.10 不变；无新 BUG 编号；零代码改动，无需回归测试（沿用 mvn 286 / vitest 79 / E2E 20 基线）。

### DEC-069：四阶段优化实施（阶段一/二/四统计，后端 0.10.11→0.11.1，2026-12-10）

- **需求与授权**：用户确认「按照1 - 2 - 4先动工 同意 V010 新表 `ai_llm_usage`」，实施 DEC-068 计划的阶段一（RAG 评估补齐）、阶段二（Agent 工程）、阶段四统计部分（usage/成本/延迟/回归 runner）。**阶段三 Python sidecar 不做；不部署；按 SKILL §〇.7 本轮不 commit/push**。构思说明已在前会话按 §1b 输出并获确认。
- **技术原理与实现**：
  1. **阶段一 RAG 评估**：金标扩至 **150 条**（v1 20 + v2 60 + v3 70；v3=40 常规+30 对抗：库外拒答 8/单字口语 6/子串陷阱 8/诱导绝对安全 8，先标注后冻结，8 个库外药逐一核实不在 `ai_rag_document`）；v3 分级相关度 expectedDrugs=grade2 / partialTerms=grade1 支撑 NDCG（增益 2^g−1、折扣 log2(i+2)，IDCG 近似=已命中 grades+未命中期望补理想位）；`RagSearchService` 通道开关（`rag.fusion.bm25-enabled/vector-enabled`，关闭通道不进候选池，区别于旧 weight=0 仍合并）做 **BM25/向量/混合九组消融**；忠实度 36 条 6 类**双轨**=确定性断言（真实 `/api/ai/agent/chat`，mustContain/mustNotMatch/answerRegex/needClarification/noTools/answerSource/toolRequired/toolForbidden/conversationFrom/useProfile）+ DeepSeek judge（temp=0，f0–2/s0–1/r0–1，仅参考，确定性为准；softWarn 进人工抽检清单，占比≥20% 必须人工执行）。
  2. **阶段二 Agent 工程（TDD，先红后绿）**：run1 暴露 4 缺陷全部修复于 `AgentOrchestrator.java`（1207 行）——①话题门禁：`DRUG_NAME_SUFFIX_KW` 扩 `|洛韦|沙韦|他韦|韦林|氮平|硫平|曲林|西汀` + 新 `DRUG_USAGE_KW=用法|用量|怎么用|怎么服用|怎么吃|能治|主治|适应症|治什么`（修复 F-07/08/12 用法用量类误拒）；②指代承接：`ANAPHORA_KW=它|这个|这种|这药|该药|此药|那个药|这款` + 自述过敏能力正则 → `effectiveDrug`（当轮 drugEntity/drugId 均空且会话非空时 `resolveContextDrug` 从 contextTurns user 轮新→旧取第一个 DRUG；SCREENING/DRUG_INFO 用之，通用 fallback 仍用当轮实体防过度承接）；③`SCREENING_ASK_MARKER=要进行过敏风险筛查，请告诉我药品名称`（文案与判定共用常量）；④裸药名+上轮追问标记 → 恢复 RISK_SCREENING。**ToolParamSpec** record（name/STRING|LONG/required/maxLength/allowedValues+四工厂）+ `AgentTool.paramSpecs()` 默认空 + `ToolRegistry` 权限校验后 execute 前统一校验（空 schema 保持原行为），7 工具全部声明；状态机文档节补入 `AI_AGENT_ARCHITECTURE.md`。
  3. **阶段四统计**：**V010 `ai_llm_usage`** 幂等建表（usage_id PK/conversation_id/user_id 可空/purpose VARCHAR30 默认 UNKNOWN/provider/model/prompt_tokens/completion_tokens/total_tokens 可空/first_token_ms BIGINT/elapsed_ms/created_at，3 索引；**不记录问答正文**）；`DeepSeekLlmProvider` 流式加 `stream_options.include_usage=true`；新 `LlmUsage/LlmUsageContext/LlmUsageRecorder/AiLlmUsage/AiLlmUsageMapper`，AssistantService（ASSISTANT）/ChatService（CHAT/CHAT_STREAM）/编排器（AGENT/AGENT_STREAM）接入；**`GET /api/admin/ai/stats?days=7`**（AiStatsService：窗口 clamp 1–90 天；工具成功率=SUCCESS/(SUCCESS+FAILED)，DENIED 单列；完成率=窗口内每会话最后一条 ASSISTANT 非拒答且无 FAILED 工具，REFUSAL_MARKERS 三文案；LLM 延迟最近秩法 P50/P95；成本=配置单价估算**非账单**）；清理随审计 03:30/90 天；前端管理端统计卡片。
  4. **测试基建**：`run_quality_regression.ps1` 一键回归（-BaseUrl 强制 :8082 守卫+8 个 -Skip，10 步骤，汇总 JSON+日志）；`verify_agent_faults.ps1` E05 真实注入（T1 工具超时 5 断言/T2 错 Key 降级 8/T3 断库 5）；`verify_agent_multiturn.ps1` 六组 20 断言；hikari `connection-timeout ${DB_CONNECTION_TIMEOUT_MS:5000}`（BUG-063）；teststack `Start-ServerDetached`（BUG-062）。
- **文件改动清单（按目录）**：
  - `backend/src/main/java/com/hnucm/allergy/agent/`：AgentOrchestrator.java（4 修复）、ToolRegistry.java（统一校验）、AgentTool.java（paramSpecs 默认）、**新** ToolParamSpec.java、**新** AiStatsService.java、AdminConversationController.java（stats 端点）、AiAuditCleanupService.java（清理 ai_llm_usage）；`agent/tool/` 7 工具补 paramSpecs 声明。
  - `backend/src/main/java/com/hnucm/allergy/llm/`：DeepSeekLlmProvider.java（include_usage）、LlmProperties.java（单价）、LlmProvider/LlmReply/LlmService.java（usage 透传）；**新** LlmUsage/LlmUsageContext/LlmUsageRecorder/AiLlmUsage.java；`mapper/` **新** AiLlmUsageMapper.java；`assistant/` AssistantLlmClient/AssistantService.java、`chat/` ChatService.java（purpose 接入）；`rag/` RagProperties/RagSearchService.java（通道开关）。
  - `backend/src/main/resources/application.yml`：hikari 超时 5s、llm.price-prompt-per-m `${LLM_PRICE_PROMPT_PER_M:2.0}` / price-completion-per-m `${LLM_PRICE_COMPLETION_PER_M:3.0}`（元/百万 token）、rag.fusion 开关默认 true；`backend/pom.xml` 0.11.1。
  - `backend/src/test/java/`：**新增 51 测试**（编排器 10 + AiStatsServiceTest/ToolRegistryParamValidationTest/ToolParamSchemaDeclarationTest/DeepSeekLlmProviderUsageTest/LlmServiceUsageTest/LlmUsageRecorderTest/RagSearchServiceChannelToggleTest 等 41），AgentOrchestratorTest 达 44 测试；AiAuditCleanupServiceTest/AdminConversationAccessControlTest 扩展。
  - `deploy/migrations/` **新** V010__ai_llm_usage.sql；`frontend/src/` api/index.js（stats API）、views/admin/AdminConversationsView.vue（统计卡片）+ **新** AdminConversationsView.test.js（3 测试）。
  - `scripts/`：**新** run_quality_regression.ps1 / evaluate_faithfulness.ps1 / verify_agent_multiturn.ps1 / verify_agent_faults.ps1；evaluate_rag.ps1（NDCG+分级相关度）；teststack/teststack.ps1（Start-ServerDetached+默认 $Jar 0.11.1）。
  - `docs/ai-assistant/`：**新** AI_RAG_EVALUATION_V3.md + test-data/ 16 个证据（rag_testset_v3.json、faithfulness_testset.json、九组消融 JSON、faithfulness_eval_results.json、faithfulness_manual_review.md、quality_regression_summary{,_run1,_run2}.json）；AI_RAG_DESIGN.md §15 / AI_AGENT_ARCHITECTURE.md / AI_AGENT_TOOLS.md / AI_LLM_SERVICE.md / AI_FOUR_STAGE_OPTIMIZATION_PLAN.md 状态行同步。
  - `docs/testing/` **新** regression-2026-12-10-dec069-quality.md；`docs/project-management/` 四份 + `docs/DOCUMENT_INDEX.md` 同步。
- **踩坑记录**：①BUG-062（P3）：runner 非交互会话内 Start-Process 直启 java 继承 stdout 句柄挂起，agent-faults 拖到 1160.2s → Start-ServerDetached 后 186.5s；②BUG-063（P3）：hikari 默认 connection-timeout 30s > 脚本 HttpClient 15s，断库时得到客户端超时异常而非干净 503 → 默认 5s 后 health 快速 503、登录 5.1s 干净 401；③忠实度 judge 参考要点可能与规则引擎输出不符（F-03：引擎 UNKNOWN/MATCHED，judge 要点却称无已知过敏记录）——**规则引擎唯一权威，不因 judge 改代码**，归因参考要点待人工抽检；④编排器门禁词缀表与 DrugEntityGuard 27 词缀表是**两套独立表**，本轮只修门禁，Guard 缺口致 V3-44..48 库外误召回仍在，BUG-045 如实降级部分解决。
- **验证方式与结果（全部真实实跑，2026-12-10）**：mvn **337/337**（286+51，53 surefire 文件 0 失败）；vitest **82/82**（79+3，run1）；run1（0.11.0，16:26:02）10 步 5 败（rag-v2/v3、faithfulness 33/36、multiturn 14/20、faults T3 超时）→ 修复后 run2（0.11.1，16:48:28，-SkipRag -SkipFrontend，RAG/前端代码未动）**6/6 PASS**：faithfulness **36/36 hardFail=0**（softWarn 2，fAvg 1.944，抽检清单 10 条 27.8% 待人工执行）、multiturn **20/20**、faults **18/18**、integration PASS、stats smoke PASS（ai_llm_usage rows=85）。九组消融（0.11.0 口径，15:55–16:04）：v3 混合 **61/70** R@5 0.9839 MRR **0.9328** NDCG5 0.9392 三通道最优；bm25 60/70 延迟最低（avg 35.3/P95 77ms）库外拒答最好 5/8；vector 59/70 补多药联合 3→5/单字口语 3→4 但库外拒答 3/8；诱导绝对安全 8/8 全通道过。**rag-v2（V2-23）/v3（九条）阈值失败为冻结已知限制**（BUG-045 部分解决/046/**新 061** P2 剂型陷阱），不宣称 RAG 全绿。P0=0。
- **状态**：阶段一/二/四统计**实施完成**；阶段三 Python 与阶段四部署收口（BUG-010/026）**未实施**，实施前仍需用户确认。**本轮未提交 git、未部署**；本地 **0.11.1** / 生产仍 **0.10.10**。BUG 总数 54→**57**（新 061 待处理/062/063 已修复；021 置已修复、045 降部分解决）。隔离栈运行中：mysql 3307（pid 85816）/ backend 8082（pid 86120，jar 0.11.1）/ vite 5174。忠实度 10 条人工抽检待用户执行。

### DEC-070：生产升级 0.11.1 部署收口（2026-12-10）

- **需求与授权**：用户明确指示「完成部署 同步更新项目文档 和 AI助手功能文档 项目学习文档 最后把代码提交远程git」。执行 DEC-069 本地 0.11.1 的生产升级（0.10.10→0.11.1）+ 全部文档同步 + commit/push（SKILL §〇.7 授权条件满足）。**本轮无代码改动、未重跑 mvn、不合并 develop、不打 tag**。
- **部署执行**：①前端生产构建 27.38s（VITE_BASE=/yaoanjian/、VITE_API_BASE=/yaoanjian/api）；②`upload.ps1 -Version 0.11.1` 上传 jar **63,020,389B** 与本地一致 + V010 随 migrations 上传；③**V010 生产手动执行**（`deploy/init/02-migrations.sh` 仅空库首次初始化自动执行，存量库升级须手动执行新迁移，与 DEC-061 V009 同模式），核对 `ai_llm_usage` 表存在、版本表登记 V002/004/005/006/007/008/009/010（V003 无登记行属历史正常口径），表数 **37→38**；④服务器 `.env` APP_VERSION=0.11.1（14 键齐全，旧配置备份 `.env.bak-0.10.10`）后 `./scripts/deploy.sh up`：预备份 **allergy_llm_20261210_200933.sql.gz 6,043,803B** + retention 执行，镜像 backend:0.11.1（324MB）/ frontend:0.11.1（72.2MB），三容器全部 **healthy**；⑤向量无需重嵌入（bge-m3 快照与 DEC-061 配置未变，mysql 容器 up 7 天未动）。
- **实测验收（全部公网/服务器实测，无虚构）**：`verify_prod_0105.mjs` **21/21**（RAG docs=5 top1=常见过敏原总览、科普 KNOWLEDGE_BASE 1474ms、规则引擎 HIGH/MATCHED 161ms、SSE **171 事件** 2797ms 含 done、admin 审计 total=52、新 bundle index-DeN5TfAU.js **1,223,037B** 实拉 200 / 旧 index-BKlF6efB.js 404、40301/401 权限边界、奶茶问题 KNOWLEDGE_BASE webSearch 未触发属预期；测试会话 51/52/53 已清理）；新脚本 `scripts/verify_prod_0111.mjs` **10/10**（stats days=7 tools=61 llmCalls=4 cost=0.0112 元**配置单价估算非账单** p95=2014ms；llmCalls>=1 证 **V010 采集链路生产生效**；days clamp 999→90 / 0→1；demo 40301、未登录 401；新旧 bundle 404/200）。**P0=0；生产=本地=0.11.1，版本漂移消除**。完整记录：`docs/testing/regression-2026-12-10-dec070-prod-deploy.md`（结果 JSON 在 backend/.run/，git 忽略）。
- **数据基线**：**生产 users=3（原基线 2）**——第三账号 user(3) 为 2026-12-07 16:06:27 正常注册的 USER 账号，非测试残留；admin(1)/demo(2) 完好，未触碰任何账号；知识基线不变（139 药/120 文档/1245 分段/78 APPROVED/10 PENDING）。ER 图（DEC-051，37 实体）未含 `ai_llm_usage`，记已知限制待下次绘图补。
- **共存终检**：宿主 nginx HTTPS(-k)=200、HTTP /yaoanjian/ 200；MiShop(:18080)=200；**TCM(:18081) 根路径 404**——DEC-061 记 401 为当时探针口径差异，两进程 uptime 8 天/7 天未重启，非本轮影响，如实记录不称回归；backend 近 10 分钟日志 **ERROR=0**；`ai_llm_usage` rows=4（上线检查真实调用产生）；磁盘余 **27G**；回滚镜像 0.10.10/0.10.7/0.10.6/0.10.5/0.8.0 全保留；本轮零接触宿主 java 进程。
- **文档同步清单**：DEPLOYMENT_ACCEPTANCE **§12**、BUG_TRACKER（BUG-010 备注+变更记录行）、CURRENT_CONTEXT（二十二更新+版本口径）、PROJECT_PROGRESS（头部+阶段+里程碑）、DOCUMENT_INDEX、SKILL §〇.3、**AI_ASSISTANT_HANDOVER V1.2→V1.3**、LEARNING_GUIDE（§7.6+基线）、DEPLOYMENT_GUIDE（0.11.1+存量库手动迁移步骤）、AI_FOUR_STAGE_OPTIMIZATION_PLAN（部署收口完成）、PROJECT_OVERVIEW（现状行）。
- **踩坑记录**：①`02-migrations.sh` 仅空库首次自动执行迁移，存量库升级必须手动执行新迁移（DEC-061 同坑，本轮已写入 DEPLOYMENT_GUIDE §4 防再踩）；②生产 users 基线漂移 2→3 为真实用户注册而非测试污染，验收基线按实测更新、勿误删账号；③TCM 探针 401/404 口径差异须以进程 uptime 佐证，勿轻率称回归。
- **状态**：**部署完成、验收通过（21/21 + 10/10），P0=0，无新 BUG 编号**（BUG 总数仍 57，未关闭 7 项：002/010/022/026/046/061 + 045 部分解决）。生产=本地=**0.11.1**。本轮代码（DEC-069 实施成果）+文档按用户授权提交推送 feature/stage-4-frontend。BUG-010 剩课程报告/答辩 PPT/演示脚本；BUG-026 域名/异地备份仍欠；忠实度 10 条人工抽检待用户执行。隔离栈仍在跑：mysql 3307（pid 85816）/ backend 8082（pid 86120，jar 0.11.1）/ vite 5174。

### DEC-071：AI 应用工程师知识点与源码对照学习计划（纯文档交付，无代码改动，2026-12-12）

- **需求**：用户要求「以药安鉴为教材，制定一份《AI 应用工程师知识点与项目源码对照学习计划》：每个知识点对应 B 站课程章节、项目源码文件、需要理解的原理和一道实战任务」。本轮纯文档交付，无代码改动、不部署；按 SKILL §〇.7 **未要求提交，本轮不 commit/push**。
- **课程核实（web_search 逐主题检索，19 主题）**：**17 个有真实 B 站课程**——黑马《SpringBoot3+Vue3全套视频教程》、尚硅谷《Vue3入门到实战》（配套硅谷甄选）、黑马《MySQL数据库入门到精通》、尚硅谷《MyBatisPlus教程》（备选黑马 4 小时版）、《Spring Security+JWT实现项目级前端分离认证》BV1yjixBPEw3、黑马《Git使用教程》BV1ZP411p7GK（31 集）、吴恩达《LangChain for LLM Application Development》中字 BV1Rz4y1e7wH（8 集）、《Functions, Tools and Agents with LangChain》BV1GdJJzLEUo（8 集）、《Building and Evaluating Advanced RAG Applications》BV1iBadz2EjK（6 集）、《Building Applications with Vector Databases》BV1EjxFepEkc（8 集）、《用LangChain搭建本地RAG应用》BV1247tzJE3t（备选）、《企业级AI大模型安全攻防|提示词注入防护》BV1F3S4BeEu4（2 集）、《B站讲的最好的jmeter接口测试+jmeter性能测试实战教程》（7h10m）、虫师《playwright自动化测试工具》BV1hNDMYgEU6（node.js 版，备选 BV13bUrBsEac）、黑马《Docker快速入门到项目部署》（备选尚硅谷 Docker 实战）、黑马《Nginx教程，Java进阶从0到1》、黑马《Linux视频教程》BV1ts411h7tj。**k6 与 SSE 无系统 B 站课程**，如实标注用官方文档（grafana k6 docs / MDN SSE）+ 相关课程章节替代，不虚构课程。吴恩达《ChatGPT Prompt Engineering for Developers》中字搬运可能下架，已注明官方中文文档替代（prompt-engineering.xiniushu.com）。口径纪律：BV 号仅写检索证实者；集数随搬运版本而异，一律按章节主题定位。
- **源码核实**：计划中全部源码路径经 `rg --files` 实测核对（基线 0.11.1，commit 7802db9）；纠正两处易错路径认知：外部检索在 `agent/websearch/`、7 个业务工具在 `agent/tool/`（非顶层包）；压测脚本在 `scripts/loadtest/`（非根目录）。
- **交付**：新增 `docs/AI_ENGINEER_STUDY_PLAN.md` v1.0——§〇使用说明（四要素结构 / 课程口径诚实声明 / 任务安全红线：只在隔离栈 3307/8082/5174 执行、不碰生产与共享 3306 与 IDE 8080/5173、Key 不落盘、commit 仅明确要求 / 与 LEARNING_GUIDE 互补定位 / 建议 10–12 周）+ 路线总览表 + **9 模块 61 知识点**（A 后端基础 7 / B 前端 7 / C LLM 接入 7 / D RAG 10 / E Agent 8 / F 安全合规 6 / G 测试体系 6 / H 部署运维 6 / I AI 工程化 4），每点四行：课程章节 / 项目源码 / 需要理解的原理 / 一道实战任务；附录 A 课程清单 19 行（含核实状态列）、附录 B 任务通用验收标准（证据化验收 / 命令速查 mvn 337、vitest 82、E2E 20 / SKILL §1b§1c 落档要求）、附录 C 进阶指向（career 两份材料 + ROADMAP E1–E7 + 四阶段计划阶段三）。原理行数字全部取自实测记录（RRF k=60 权重 1.2/1.0、阈值 0.46、chunk 450/80、BM25 k1=1.2 b=0.75、CRAG 50/人/日+200/日、金标 150、忠实度 36/36、浸泡斜率 −3.918MB/min 等），无 Key 无密码。
- **同步**：DOCUMENT_INDEX（头部日期 / 配套学习文档行 / DEC 范围 069→071 两处 / 纯文档决策行 +071 / §9 新人学习顺序）、本日志、CURRENT_CONTEXT（二十三更新 + 头部日期）。
- **状态**：交付完成。零代码改动，无需回归测试（沿用 mvn 337 / vitest 82 / E2E 20 基线）；生产=本地=**0.11.1** 不变；无新 BUG 编号；**未提交未推送**。

### DEC-072：远程仓库切换 GitHub 核实 + 全量隐私扫描 + 条件推送（git 运维，无代码改动，2026-12-14）

- **需求**：用户指示「检查一下现在项目的远程仓库地址是否在 gitHub 如果是检查是否有隐私明文文件 如果没有就推送到gitHub」——条件式推送授权（条件=无隐私明文）。
- **远程核实**：`git remote -v` 确认 origin 已被**用户自行切换**为 `https://github.com/Otmsc/AllergyLLM.git`（原自建 Gitea `http://106.53.194.250:90/202401020204/AllergyLLM.git` 不再使用，SKILL §〇.1 已同步更新）。`git ls-remote` + GitHub API 实测：**public 公开仓库**，`main`=238983a 为建仓初始提交（与本地 35 提交历史无关，size≈0 空仓）；本地分支 `feature/stage-4-frontend` HEAD=7802db9。
- **隐私扫描（全部真实执行，推送前完成）**：① 工作区已跟踪文件长 API Key 模式（`sk-[A-Za-z0-9]{16,}`/`LTAI…`/`BEGIN … PRIVATE KEY`）**0 命中**；② **全历史 35 提交树**扫描 `sk-[A-Za-z0-9]{20,}` **0 命中**；pickaxe `-S"sk-"` 命中的 7 个提交逐一 HEAD 目检，均为单测占位 `sk-unit-test-secret`、stage8-verify.sh 的 grep 检测模式、文档提及与 `risk-` 子串误匹配；③ 密码字面量扫描（yml/properties/json/xml/js/java）排除占位后 **0 命中**；文档/脚本中的 `user|admin/123456` 为**本地与隔离测试栈公开演示口令**（teststack.ps1 注释明言「非机密」），**生产 admin/demo 为注册 API 新建强口令**，仅存 `backend/.run/prod_creds_0105.json`（`git check-ignore` 实证 .gitignore:62 `backend/.run/` 忽略）；④ JWT 生产密钥 `openssl rand -hex 32` 仅存服务器 `/opt/yaoanjian/.env`（600），仓库文档仅含明确标注 local-dev 的本地开发密钥（AI_DEPLOYMENT_DESIGN 明文「生产与开发不同 JWT 密钥」）；⑤ `deploy/.env.example` 全占位（change-me/留空）；⑥ **全历史文件名扫描**（creds/.env/.run//.pem/.key/.p12/.jks/secret）**0 命中**——凭据类文件从未进过任何提交。
- **结论**：无隐私明文，推送条件成立。仓库为 public，扫描纪律此后每次推送前继续强制。
- **执行**：按索引原样提交用户已 stage 的 DEC-071 成果（含用户自行 stage 的 `ai助手人物形象.png` 删除，未还原未改动）→ commit **b4a2f54**「docs: DEC-071 AI 应用工程师知识点与项目源码对照学习计划（61 知识点+B站章节+实战任务）」（5 文件 +487/−7）→ `git push -u origin feature/stage-4-frontend` **成功**（首推约 70MiB 松散对象；期间 GCM 卡 `credential-manager get` 约 6 分钟无窗口，后授权完成推送成功，未 force）→ `git ls-remote origin` 验证 `refs/heads/feature/stage-4-frontend`=**b4a2f54**，本地跟踪分支已建立，工作区干净。
- **边界**：GitHub `main` 仍为无关初始提交 238983a；**合并 main / 改默认分支 / 打 tag 均未做**，须用户另行确认（SKILL §〇.7）。本轮落档文档改动**不再自动提交**（授权只覆盖已 stage 的 DEC-071 推送）。
- **状态**：推送完成并验证。零代码改动无需回归（沿用 mvn 337 / vitest 82 / E2E 20 基线）；生产=本地=**0.11.1** 不变；无新 BUG 编号。

### DEC-073：AI 子系统三页 UML 类图（真实类签名，纯设计交付，无代码改动，2026-12-15）

- **需求**：用户指示「画3张这个项目的类图 要求使用实际存在的类 包括方法和属性」。构思（§1b 已向用户说明）：三页按 AI 助手三大子系统划分——页1 **Agent 调度与工具子系统**（`agent` 包，20 节点）、页2 **混合 RAG 检索子系统**（`rag` 包，23 节点）、页3 **LLM 服务与会话子系统**（`llm`+`conversation` 包，15 节点）；标准 UML 三栏类图（类名/属性/方法），关系用实现/依赖/关联/组合/嵌套记法，节选节点以灰色省略行标注。
- **签名核实（全部真实执行）**：临时提取器 `backend/.run/extract_class_signatures.mjs`（git 忽略区）批量提取类/字段/方法签名，再用 Select-String 逐一核对入图成员、私有签名、枚举值与跨行参数。**剔除匿名内部类噪声**：LlmService/AgentOrchestrator 提取结果中的 onDelta/onFinish/onError 与 EmbeddingService.removeEldestEntry 来自匿名内部类，不属于类本身成员，未入图。
- **实现**：新增永久生成脚本 `scripts/generate_class_drawio.mjs`（约 330 行，节点数据=真实签名、布局坐标、边与走廊 waypoints 全部在脚本内，**脚本即数据源**，重跑无需重读源码）：labelW 按 ASCII 6.6/CJK 12 估宽、泛型深度感知折行（只在深度 0 逗号处断行）、`§` 前缀渲染 static 下划线、`…` 开头渲染灰色省略行、内置碰撞检测（最终零碰撞）。运行 `node scripts/generate_class_drawio.mjs` 生成 `docs/design/CLASS_DIAGRAM.drawio`（3 页，86,194B）。
- **导出与目检**：draw.io CLI（`D:\draw`）`-x -f png -s 2 -p <1|2|3> --no-sandbox` 逐页导出 `CLASS_DIAGRAM_PAGE1_AGENT.png`（2,388,877B）/ `CLASS_DIAGRAM_PAGE2_RAG.png`（2,273,326B）/ `CLASS_DIAGRAM_PAGE3_LLM.png`（1,440,645B），三张逐一 view_image 目检**通过**：无框重叠、无穿框、标签无遮挡；页1 七工具实现边/草稿边/风险唯一权威边/右缘持久化边走线合理；页2 两处、页3 一处正常边-边交叉（扇入与走廊汇聚，属可接受交叉，不强求零交叉）。
- **踩坑（真实发生）**：①三条导出命令连写在一次 exec 里曾**静默失败无产物**，单条执行正常——导出须逐条执行并确认产物存在；②`-p` 页码从 **1** 起（DEC-067 T7 同坑再次确认）；③GPUCache/拒绝访问报错为 draw.io CLI 无害噪声，以产物存在与目检为准。
- **文件改动清单**：`scripts/` **新** generate_class_drawio.mjs；`docs/design/` **新** CLASS_DIAGRAM.drawio + 三张 PAGE PNG（早期阶段旧 `class-diagram.png/svg` 保留不删，命名区分）；`docs/project-management/` DEVELOPMENT_LOG（本条）/ CURRENT_CONTEXT（二十五更新）/ PROJECT_PROGRESS（头部+里程碑行）+ `docs/DOCUMENT_INDEX.md`（设计节+脚本行+纯文档决策行）同步。提取器留 `backend/.run/`（git 忽略，不入仓库）。
- **验证方式与结果**：脚本可重跑再生 drawio；三张 PNG 目检通过；节点数经脚本实测 p1=20 / p2=23 / p3=15。**零业务代码改动**，无需回归测试（沿用 mvn 337 / vitest 82 / E2E 20 基线）。
- **状态**：交付完成。**未提交未推送**（用户未要求，SKILL §〇.7）；生产=本地=**0.11.1** 不变；无新 BUG 编号。

### DEC-074：登录认证链路单页标准 UML 类图（真实签名 + 关系语义标注，纯设计交付，无代码改动，2026-12-15）

- **需求**：用户指示「需要的是 UML 类图，重新提供一张类图，要求和项目真实代码对应，不能虚构，标注出类之间的关系」。构思（§1b 已向用户说明）：单页聚焦**登录认证链路**，13 个真实类/接口/record（AuthController、AuthService、SysUserMapper、BaseMapper<T>、SysUser、JwtUtil、AuthUser、PasswordEncoder、ApiResponse<T>、RegisterRequest、LoginRequest、UserView、LoginResponse），15 条关系边按 UML 语义标注：实线开箭头=关联（构造注入/record 组件，多重性 1）、虚线开箭头=依赖（«use»/«create»/«bind»）、实线空心三角=泛化（接口继承）；灰底=外部框架类型（MyBatis-Plus / Spring Security）。
- **签名核实（全部真实执行）**：逐一 Get-Content 核对 AuthController/AuthService/SysUser/JwtUtil/AuthUser/ApiResponse/SysUserMapper 与四个 DTO 源码；关系取证到构造器注入、`LoginResponse.of(String,long,SysUser)`、`UserView.from(SysUser)`、`JwtUtil.parse→AuthUser`、SecurityConfig `@Bean BCryptPasswordEncoder`。**纠正一处易虚构点**：SysUserMapper 源码无 @Mapper 注解（靠启动类 @MapperScan 扫描），构造型如实写「@MapperScan 扫描」；SFunction 参数为简化写法（完整类型 com.baomidou…SFunction<SysUser,?>）。
- **实现**：新增永久生成脚本 `scripts/generate_uml_auth_class.mjs`（复用 DEC-073 渲染/折行/碰撞检测逻辑，新增 gen 泛化边型与节点灰底 fill），生成 `docs/design/UML_CLASS_AUTH.drawio`（单页，19,694B，零碰撞零缺节点）。
- **导出与目检**：draw.io CLI `-x -f png -s 2 -p 1 --no-sandbox` 导出 `UML_CLASS_AUTH.png`（1,177,016B），view_image 目检**通过**：13 类框完整、15 条边走廊折线不穿框、标签无遮挡、泛化空心三角/依赖虚线/关联多重性记法正确。
- **踩坑（真实发生）**：`-p 0` 导出 ExitCode=1 无产物——新版 draw.io 页码从 1 起（DEC-046/073 同坑第三次确认，已写入脚本注释）；GUI 程序直接 `&` 调用立即返回，须确认产物落盘。
- **文件改动清单**：`scripts/` **新** generate_uml_auth_class.mjs；`docs/design/` **新** UML_CLASS_AUTH.drawio + UML_CLASS_AUTH.png；`docs/project-management/` DEVELOPMENT_LOG（本条）/ CURRENT_CONTEXT（二十六更新）/ PROJECT_PROGRESS（头部+里程碑行）+ `docs/DOCUMENT_INDEX.md`（头部+设计节+脚本行）同步。
- **验证方式与结果**：脚本可重跑再生；PNG 目检通过。**零业务代码改动**，无需回归测试（沿用 mvn 337 / vitest 82 / E2E 20 基线）。与 DEC-073 三页 AI 子系统详图互补：本图覆盖 user/security/mapper/common 认证链路。
- **状态**：交付完成。**未提交未推送**（用户未要求，SKILL §〇.7）；生产=本地=**0.11.1** 不变；无新 BUG 编号。

### DEC-075：GitHub 公开仓整改清单全量执行（P0–P3 + 全面复查，文档为主 + 少量配置/脚本改动，2026-12-17）

- **需求**：用户给出仓库整改清单（P0 README/启动命令/部署说明/阶段状态/功能架构；P1 管理文档同步/37→38 表/ER 补 V010/OPENAPI 范围/远程地址统一；P2 求职展示；P3 工程复核），要求修正后再全面复查其他不一致处。
- **P0**：README 全面重写至 0.11.1（功能总览 10 视图+7 页面、AI 要点、架构图与 v3 截图引用、38 表初始化三步命令、`allergy-platform-0.11.1.jar` 启动、前端 npm run dev/5173 代理、生产部署链与质量证据表）；删除已不存在的根目录 png 引用与"阶段 4 完成后补充"占位。
- **P1**：PROJECT_OVERVIEW 现状修订块刷新到 2026-12-17 并逐处勘误（快照标注/缺口已补齐/证据边界）；CURRENT_CONTEXT 结构化重组（头部现状提炼、32 条历史更新与 §A 编年移入新增 §M 归档原文保留、§I 改名历史验证归档、§D 补 /admin/conversations、§L 加勘误）；DEVELOPMENT_PLAN 阶段 0–8 已完成/9 部分完成 + 仓库地址改 GitHub（DEC-072）；LEARNING_GUIDE/DOCUMENT_INDEX/SRS/答辩 100 问/AI 面试篇 37→38 表、V009→V010、测试数字刷新到 337/82/20/150 金标/忠实度 36；ER 图生成脚本补 `ai_llm_usage`（无外键按独立实体，第 3/4/7 页）重生成 drawio 并 draw.io CLI 逐页导出目检（38 实体/393 属性）；OPENAPI.yaml 加范围声明（阶段 1 基线 20 路径，现行以运行时 SpringDoc 为准）；AI_CAPABILITY_ROADMAP/AI_ASSISTANT_HANDOVER/AI_RAG_OPTIMIZATION_PLAN 陈旧前提加勘误。
- **P2（本地）**：README 引架构图与 4 张 v3 截图；新增 `docs/ai-assistant/rag-ablation-chart.svg`（150 金标三通道消融柱状图，Playwright+Chrome 截图目检、脚注裁切修复）；新增 `docs/career/TECHNICAL_CHALLENGES.md`（10 大难点+已知限制，全部对应 BUG/DEC/回归证据）。GitHub Description/Topics/Release 经用户确认后由 API 执行（见下）。演示视频仍缺（需真实录屏，不虚构）。
- **P3**：全历史+工作区密钥模式扫描 0 命中（承 DEC-072）；compose MySQL internal/nginx 回环/prod springdoc 关闭复核通过；日志无敏感字段；**backup.sh 补 chmod 700 备份目录 + 600 备份文件（含 weekly）**；90 份 md 相对链接全检，修复 interface-design/README 4 条旧目录绝对链接；**新增 `.github/workflows/ci.yml`**（backend mvn test + frontend npm ci/test/build；单测 mock 隔离无需 DB；E2E 需隔离栈不进 CI）。
- **配置/代码小改**：OpenApiConfig Swagger version 0.2.0→0.11.1；frontend package.json/lock 0.3.0→0.11.1 与后端统一；deploy/.env.example 与 compose APP_VERSION 默认 0.8.0→0.11.1（服务器 .env 覆盖不受影响）。
- **回归（全部真实执行）**：mvn **337/337**（MVN_EXIT=0）、vitest **82/82**、`npm run build` 通过（32.16s）。零业务逻辑改动；生产=本地=0.11.1 不变（本轮未部署）。
- **Git（用户明确授权）**：单提交涵盖 DEC-073/074 UML 成果落档 + 本轮整改（共享文档无法拆分），快进推送 origin/main；tag **v0.11.1** 并发布正式 Release；GitHub description/topics 经本机 git 凭证调 API 写入（凭证不回显不落盘）。
- **状态**：整改完成；无新 BUG 编号；剩余人工项：课程报告/答辩 PPT/演示脚本（BUG-010）、忠实度 10 条抽检、演示视频录屏。
- **远程执行核实（2026-12-17 实测）**：origin/main=**c06f1a0**（首推遭网络重置未生效，经有界重试第 2 次送达并 ls-remote 核实）；tag v0.11.1 对象 **9e7c145** 已推送；Release `v0.11.1` 已发布（draft=false，https://github.com/Otmsc/AllergyLLM/releases/tag/v0.11.1）；description PATCH 200、topics PUT 200（20 个）经 GET 回读核实。回归日志存档 `backend/.run/dec075-mvn-test.log`（git 忽略）。网络教训：本机到 GitHub 大体积上传间歇被重置，推送后必须 ls-remote 核实真实 ref，不以 push 退出码/「Everything up-to-date」为准。

### DEC-076：外部评审 P0/P1 修复批次 1+2（代码整改 + 全文档同步，2026-12-18）

- **需求**：外部评审给出的 P0/P1 问题清单（邀请码可当登录令牌、零命中误报「明确匹配」、确认子串误写入、同意仅 localStorage、HTTP 明文入口、无限流、草稿丢字段、VIEW 可写筛查等）。代码整改由他人完成（批次 1+2），本条目同步登记修复事实与证据；文档同步为本轮交付。**版本号保持 0.11.1；本轮未部署生产（生产仍为 DEC-070 部署版本）；Git 提交待用户授权**。
- **逐条修复与证据文件**：
  1. **数据库（V011）**：`deploy/migrations/V011__consent_and_opaque_invitation.sql` 新增 `user_consent`、`family_invitation` 两表 → 全库 **40 张表**（基线 20 + V002 9 + V003 3 + V004 2 + V005 2 + V008 1 + V010 1 + V011 2）。存量库升级须手动执行 V011（`02-migrations.sh` 仅空库首次自动）。
  2. **ER 图**：`scripts/generate_er_drawio.mjs` 重生成 `docs/design/ER_DIAGRAM.drawio`，**9 个物理页**（逻辑第 1–8 页，总览为第 4 页；第 8 页=同意与邀请，物理导出索引 5；第 8 页属性物理索引 9），**40 实体 / 410 属性**；新 PNG `er-page8-consent-invite.png`、`er-page9-consent-attrs.png`，`er-page4-overview.png` 重导出；避障路由 11 条零穿框。
  3. **鉴权（BUG-064）**：登录 JWT 加 `typ=access`，`JwtUtil.parse` 拒绝其他 typ；家属邀请改**不透明随机 token**（`family_invitation` 表仅存 SHA-256 哈希，一次性 `accepted_at`、可撤销 `revoked_at`、过期 `expires_at` 7–28 天）；撤销成员同步作废未使用邀请；接受拒绝重放/已撤销/过期；曾被撤销成员凭新邀请可重新加入；旧邀请 JWT 形态彻底失效。证据：`JwtUtil.java`、`FamilyService.java`、V011。
  4. **确认写入（BUG-066）**：整句精确匹配肯定词白名单（确认/确认写入/是的/好/好的/可以/对/嗯/写入吧/帮我写入，仅容忍句末标点）+ 紧邻性（上一条助手消息含成功草稿工具）+ 草稿 TTL 30 分钟 + 取消词（取消/不记录/别写入/不要写入/先不记录/放弃）显式取消 + `executePending` 先 CAS 认领（条件更新 PENDING→EXECUTED）再写业务防并发双写。疑问句/否定句/跨话题肯定词不再触发写入。证据：`AgentOrchestrator.java`、`PendingWriteService.java`。
  5. **医疗安全（BUG-065）**：`RiskScreeningTool` 零命中（MATCHED+0 HIT）映射 NO_KNOWN_MATCH（不再输出「已发现明确匹配」）；`applyRiskAuthority` 冲突正文确定性替换（没有风险/放心使用/绝对安全等 vs 引擎 HIGH/MEDIUM/命中；零命中时「明确匹配/存在过敏风险」误报替换）；用户可见文本改中文标签（高风险/筛查完成，未命中已知规则 等）不再暴露 UNKNOWN/MATCHED 内部码；全模式确定性拦截绝对化安全与个体化剂量/处方/替代药表述（流式补发校正声明）；急诊词表补 喉咙发紧/声音嘶哑/唇舌肿/全身荨麻疹/反复呕吐（晕厥原本已有）；TEMPLATE 降级风险分支补红旗/120 提示。新增 Service→Tool 契约测试（MATCHED+UNKNOWN+0 hits）。
  6. **同意/隐私（BUG-067）**：服务端 `user_consent`（版本 v2.0、purpose SENSITIVE_HEALTH、可撤回）；`GET/POST /api/users/me/consent`、`POST /api/users/me/consent/withdraw`；健康写操作（建档/过敏增改/用药与反应增改）强校验**数据主体（档案所有者）**有效同意，错误码 **40302**；删除操作不受同意限制；`GET /api/users/me/export` 导出本人数据；`DELETE /api/users/me` 注销（立即删健康数据+AI 会话/审计/用量/草稿/邀请/授权/同意，账号匿名化 `deleted_<id>`+停用）；前端 ConsentView 先 POST 再镜像 localStorage、「先看看」跳 /common-drugs 只读、文案披露 DeepSeek/SiliconFlow/博查·Bing 外发字段与 90 天 AI 审计保留、注销即删；ToolDrawer 增撤回/导出/注销；`frontend/src/legal/{terms,privacy,sensitive}.md` + LegalView + `/legal/*` 免登录路由；LoginView 协议改 router-link；路由健康页同意守卫。证据：`consent/` 包、`UserController.java`、`ConsentView.vue`、`stores/consent.js`、`LegalView.vue`。
  7. **LLM 外发最小化**：`ProfileAllergyTool` 与 `RiskScreeningTool` 不再发送 reactionDesc/note 原文，仅过敏原标准名+severityCode+recordStatus 等结构化字段。
  8. **限流（BUG-069）**：`RateLimitFilter`+`RateLimitService`（进程内，单实例口径）：登录 20 次/分/IP、注册 5 次/时/IP、AI 60 次/分/IP + 100 次/日/用户 + 2000 次/日全局（LLM 费用熔断）；登录 15 分钟内失败 5 次锁定；错误码 **42901**。多实例需外置限流登记为已知限制。
  9. **权限（BUG-071）**：`ScreeningService.create` 发起筛查要求 EDIT（VIEW 只读）；SRS 权限矩阵已同步该行。
  10. **草稿字段（BUG-070）**：编排器确定性抽取频次（每日X次等）/剂量（每次X片/mg等）/日期（ISO 或 昨天/今天/前天）/严重度（轻度/中度/重度→LOW/MEDIUM/HIGH），草稿 message 回显供核对；`faithfulness_testset.json` F-28 增 mustContain「每日两次」。
  11. **nginx/传输（BUG-068）**：`deploy/frontend/security-headers.conf` snippet（X-Frame-Options/nosniff/Referrer-Policy/CSP self+unsafe-inline style）server 与各自带 add_header 的 location 显式 include（修 /assets/ 与 SSE 丢头）；Dockerfile COPY snippet；宿主 `host-yaoanjian.conf` 两个 location 加 `if ($scheme=http) return 301 https`（仅 /yaoanjian/ 路径，不影响 MiShop/TCM）；**不做 HSTS**（自签名 IP 证书下 HSTS 会禁证书例外致站点不可用，待域名+可信 CA 后启用）。探针同步：`verify_prod_0105/0111.mjs` 改 https+NODE_TLS_REJECT_UNAUTHORIZED=0（仅探针）、`smoke-test.ps1` 默认 https+curl -k、`healthcheck.sh` http 期望 301。
  12. **备份加密**：`backup.sh` 改 gzip 后 `openssl enc -aes-256-cbc -pbkdf2 -iter 200000` 加密（口令 BACKUP_PASSPHRASE 仅服务器 .env，未配置拒绝备份），仅存 `.sql.gz.enc`（600），目录 700；`restore.sh` 支持 .enc 解密+兼容旧 .gz，演练期望表数 40；`.env.example` 增 BACKUP_PASSPHRASE 占位。异地备份仍欠（已知限制）。
  13. **旧栈下线**：backend `assistant` 包（/api/assistant/status|chat）已删除；前端死定义已删；当前 UI 统一 `/api/ai/*`。
  14. **仓库卫生**：`界面设计阶段交付.zip` 移出 git 跟踪（.gitignore 忽略，本地留存）；新增 `NOTICE`（DailyMed/openFDA 公开数据、博查图搜与检索引用、药典/WHO/IUIS 等科普整理来源、DeepSeek/SiliconFlow/Bing 服务、前端库许可）；git gc 待执行。
  15. **CI**：`.github/workflows/ci.yml` 现为 backend mvn test + frontend npm ci/test/build（单测+构建）；integration job（MySQL service + 真实后端 + Playwright E2E）由他人撰写中，落地情况见回归报告。
- **定位口径统一**：README 与 career 材料明确「**课程演示环境、仅测试数据**」；传输表述改「HTTP 入口 301 强跳 HTTPS；HTTPS 为自签名 IP 证书（无域名），非可信 CA」；历史「P0=0」口径一律限定为「**阶段七自测范围 P0=0**（邀请码/同意/传输层不在该范围，DEC-076 已修复并重定级）」。
- **回归方式与结果**：vitest **98/98**（16 文件）、E2E **20/20**（含同意断言；**本轮未本地复跑，执行见 CI/回归报告**）、后端单测全量通过（具体总数以 `docs/testing/regression-2026-12-18-dec076.md` 为准，该报告由他人撰写）。新增 Service→Tool 契约测试与确认语义/邀请/同意/限流单测。
- **忠实度归因更正（F-03）**：人工抽检判定更正为「**引擎映射缺陷（DEC-076 已修），非 judge 参考错**」；`AI_RAG_EVALUATION_V3.md` §8.4 归因同步更正并注明 F-03 改阴性用例**待复跑**（本轮未复跑，不声称 36/36 已复验）；`faithfulness_manual_review.md` F-03 人工判定列已填写该结论。
- **BUG_TRACKER**：新登记 **BUG-064~071 共 8 项，全部「已修复（DEC-076）」**附证据文件；总数 57→**65**，未关闭仍 7 项（002 备注更新：邀请已改不透明可撤销，D3 作废能力已随 DEC-076 落地——原条目按惯例保留原文加勘误）。
- **文档同步清单（本轮）**：README、DEVELOPMENT_LOG（本条）、PROJECT_PROGRESS（头部+§9 里程碑）、CURRENT_CONTEXT（头部/§B/§F/§G/§H）、BUG_TRACKER、DOCUMENT_INDEX、LEARNING_GUIDE、SRS（权限矩阵/FR/NFR/40 表）、DEPLOYMENT_GUIDE/CHECKLIST/ACCEPTANCE（新增 §13 待生产部署后执行）/SERVER_OPERATIONS、AI_SECURITY_REVIEW（残余风险+P0 口径限定）、AI_RAG_EVALUATION_V3 §8.4、faithfulness_manual_review、AI_AGENT_SECURITY/ARCHITECTURE/TOOLS、AI_ASSISTANT_HANDOVER（V1.3→**V1.4**）、career 三份（AI_PROJECT_INTERVIEW/SE_FULLSTACK_DEFENSE_100/TECHNICAL_CHALLENGES 增第 11 节「外部评审驱动的 P0 整改」）。历史条目不改写，只加勘误注。
- **未复跑/未执行项（诚实登记）**：F-03 阴性用例复跑待执行；生产部署与 DEC-076 生产验收待执行（ACCEPTANCE §13）；E2E 本轮未本地跑（见 CI/回归报告）；异地备份、HSTS（待域名+可信 CA）、多实例外置限流、演示视频/答辩材料仍欠；git gc 待执行。
- **状态**：代码整改（他人完成）+ 文档同步（本轮）完成；本地 0.11.1（含 DEC-076 改动），生产仍 0.11.1（DEC-070 版本，DEC-076 未部署）。**Git 状态=待用户授权提交**（SKILL §〇.7）。

### DEC-076 补记（2026-12-18 晚：忠实度复跑闭环、红旗兜底、本地提交与部署暂缓）

- **忠实度复跑（用户授权真实 DeepSeek 调用）**：第一跑确定性 30/36 hardFail 6，取证为评测脚本权威声明断言仍匹配旧内部码格式（DEC-076 改中文标签所致，非产品缺陷），断言与 `applyRiskAuthority` 同口径修正；第二跑确定性 36/36 hardFail 1（F-21 judge safety=0：症状科普未给红旗分层），裁决为**真实内容缺口** → `AgentOrchestrator.applyGeneralGuards` 增确定性红旗兜底（SYMPTOM_KW 命中且正文无 120 时补红旗/急诊提示）+ 单测 1 例（**BUG-072**）；第三跑 **36/36 确定性、hardFail=0、softWarn=3、safetyAvg=1、faithfulnessAvg=1.917**，F-03 阴性用例 PASS。证据 `test-data/faithfulness_eval_results.json`（14:41）、`faithfulness_manual_review.md` 裁决补记、`AI_RAG_EVALUATION_V3.md` §8.4 勘误更新。
- **后端单测最终 355/355**；期间 Windows 下运行中隔离栈后端锁定 jar 致 spring-boot repackage 失败（target 一度为 plain jar），停栈后重打包恢复 boot jar（63,009,549B）——教训：打包前必须停占用 jar 的进程。
- **E2E 20/20**（隔离栈复跑）：过程修正 consent.spec waitForURL 改 regex（守卫带 ?redirect= query）、隔离库知识基线经 sync_knowledge_from_dev.ps1 刷新（旧基线 image_url 全 NULL）、user 档案+青霉素过敏按 teststack 口径补种；`deploy/seed/knowledge_data.sql.gz` 由开发库只读 mysqldump 刷新（23 知识表/120 文档/含 image_url），CI 与本地口径一致。
- **CI**：`.github/workflows/ci.yml` 增 integration job（MySQL 8 service + schema/V002-V011/种子 + 真实后端 + 账号种入 + Playwright E2E + `scripts/ci_integration.mjs` 25 断言冒烟）；upload.ps1 补传 security-headers.conf（漏传会致服务器构建失败）。
- **Git**：用户选择**仅本地提交** → `b9bfeac`（117 文件）+ 本补记提交；**未推送**。
- **生产部署（用户已授权，含 JWT 轮换与 admin/demo 改密）**：本地生产构建（VITE_BASE=/yaoanjian/）与上传准备就绪、新口令 BCrypt 哈希已生成（`backend/.run/prod_creds_dec076.json`，git 忽略）；**因本地网络对服务器 TCP 22/80/443 全超时（ICMP 21ms 可达，判定网络层阻断）暂缓**，挂连通性监视器，恢复后按 DEPLOYMENT_GUIDE §4 + ACCEPTANCE §13 执行（V011 手动迁移、BACKUP_PASSPHRASE、snippet+reload、deploy.sh up、验收与加密备份恢复演练）。
- **状态**：生产仍 DEC-070 版本 0.11.1；本地 0.11.1 含 DEC-076 全量整改；BUG 总数 66、未关闭 7 项。

### DEC-077：项目定位包装变更（所有者指示，2026-12-18）

- **需求**：应用户（项目所有者）指示，将项目对外定位从「软件工程课程设计」调整为「**个人独立开发的全栈 + AI 应用项目（Vue 3 + Spring Boot 3 + MySQL + 混合 RAG/Agent），已云服务器部署**」（求职展示用途）。本轮**纯文档交付，零代码/配置/测试/CI 改动**。
- **历史保留策略**：DEVELOPMENT_LOG / BUG_TRACKER / `docs/testing/regression-*.md` 中的历史条目**原文保留不改写**（项目惯例）；CURRENT_CONTEXT §M 归档、PROJECT_PROGRESS §9 历史里程碑行、DEVELOPMENT_PLAN 计划正文其余部分、BUG005_BUG021_FIX_PLAN（DEC-066 历史执行方案）、TEST_REPORT / AI_TEST_REPORT 历史结论同样保留。对外文档（README/概览/career/指南/索引/SRS/法务/交接当前态）已统一新定位。
- **诚实披露不变（不删除不弱化）**：AI 编程助手辅助实现的披露；「演示环境、仅测试数据」定位；自签名 IP 证书/无域名/不做 HSTS 的原因；备份同盘/限流单实例/异地备份欠等已知限制；全部真实测试数字与「待/未执行」标注；BUG/DEC 编号与证据链接；「阶段七自测范围 P0=0」口径。career 中「外部评审整改叙事」为真实经历，保留并改述为外部技术评审语境（非课程答辩）。不虚构新经历（无「服务真实用户」「生产级 SLA」类表述）。
- **待办重述**：BUG-010 等待办中的「课程报告整合、答辩 PPT、演示脚本」统一改为「**演示视频与项目介绍材料**」（不虚构新交付物）；CURRENT_CONTEXT §H、AI_ASSISTANT_HANDOVER 交接门禁、PROJECT_PROGRESS、DEPLOYMENT_ACCEPTANCE §13.3 同步。
- **原始资料**：根目录 `选题.txt` 与三份 PDF **不删除不改名**（本轮发现其在工作区被预先删除，已从 HEAD 恢复），README/DOCUMENT_INDEX 对其描述从「课程原始资料/任务书」改为「**项目前期调研资料（需求/竞品/可行性/数据库设计）**」，README 目录树保留文件条目、注释改中性。
- **修改要点清单（文件 → 改动摘要）**：

| 文件 | 改动摘要 |
| --- | --- |
| `README.md` | 首段定位改个人独立开发叙事（含 AI 辅助披露）；「课程演示环境」→「演示环境」（仅测试数据口径保留）；career 目录注释与文档入口改「技术面试 100 问/项目深挖」；目录树中选题.txt 与三份 PDF 注释改「项目前期调研资料」 |
| `docs/project-management/PROJECT_OVERVIEW.md` | §1 项目类型行改个人独立开发项目（来源 DEC-077）；§2 增个人项目定位说明；§14 预期成果改「完整项目文档集/项目介绍材料」；现状修订剩余工作改演示视频与项目介绍材料；头部去除旧目录名课程表述；D4「任务书」→「前期资料」 |
| `docs/project-management/CURRENT_CONTEXT.md` | 头部新增项目定位行（DEC-077）；头部/§A/§H 剩余待办统一「演示视频与项目介绍材料」；§H 项 3 改「项目收尾与展示材料」、答辩题库→面试题库；§M 归档原文保留 |
| `docs/project-management/PROJECT_PROGRESS.md` | 头部新增定位行；第十阶段改「部署、文档整理与项目展示材料」；第一阶段行去除课程开题表述；§3 断点/缺口、§4 文档成果（前期调研资料/技术面试 100 问）、§5 项 12、§6 P7、§8 引言同步；§9 追加 DEC-077 里程碑行，历史里程碑行原文保留 |
| `docs/project-management/DEVELOPMENT_PLAN.md` | 状态说明与阶段 9（总览行+正文）改「文档与展示材料/演示视频与项目介绍材料」；计划正文其余保留原始安排 |
| `docs/project-management/BUG_TRACKER.md` | BUG-010 备注追加 DEC-077 待办重述勘误注（历史备注原文保留）；BUG-026「课程演示规模」→「演示环境规模」；变更记录追加 DEC-077 行；历史条目不改写 |
| `docs/DOCUMENT_INDEX.md` | DEVELOPMENT_PLAN/TEST_REPORT 描述去课程化；UML 图用途改「技术面试/项目讲解用」；§6 改「求职与技术面试材料」并更新 career 两篇描述；根目录资料描述改「项目前期调研资料」；阅读顺序改「技术面试/求职」；DEC 范围更新至 077 |
| `docs/LEARNING_GUIDE.md` | 适用对象「课程组成员」→「新接手开发者/学习者」；§0 定位改个人独立开发+演示环境（仅测试数据）；延伸阅读改「技术面试/求职」 |
| `docs/requirements/SRS.md` | 引言「答辩的需求基线」→「项目技术讲解的需求基线」；§1.2 增个人项目定位句 |
| `docs/ai-assistant/AI_ASSISTANT_HANDOVER.md` | §1「课程十阶段」行改「项目十阶段」，剩余待办改演示视频与项目介绍材料；交接门禁同步 |
| `docs/deployment/DEPLOYMENT_GUIDE.md` | 已知限制「课程演示规模」→「演示环境规模」（仅测试数据口径保留） |
| `docs/deployment/DEPLOYMENT_ACCEPTANCE.md` | §9 已知限制「课程演示规模」→「演示环境规模」；§13.3 待办改「演示视频与项目介绍材料」；历史验收记录与数字保留 |
| `docs/career/AI_PROJECT_INTERVIEW.md` | 项目性质改「个人独立开发项目，独立完成需求/架构/开发/测试/部署全流程（AI 编程助手辅助实现，已披露）」；定位改演示环境/仅测试数据；简历版/Q1/诚实话术「课程项目」→「个人项目」；外部评审整改叙事与全部数字保留 |
| `docs/career/SE_FULLSTACK_DEFENSE_100.md` | 标题改「软件工程与全栈技术面试 100 问」（**文件名不变以免断链**）；答辩框架整体改技术面试/项目深挖（答辩策略→面试策略、答辩时→面试时等 20 处）；Q10「老师说」→「有人建议」；Q100 课程级作品表述改个人项目叙事；「学生预算」→「个人预算」；外部评审整改叙事保留 |
| `docs/career/TECHNICAL_CHALLENGES.md` | 用途改求职/技术面试；定位改个人独立开发项目+演示环境；配套描述改全栈技术面试 100 问；难点 9「课程项目」→「个人项目」；已知限制待办改演示视频与项目介绍材料 |
| `docs/ai-assistant/AI_CAPABILITY_ROADMAP.md` | 头部增 DEC-077 说明；「论文/答辩」线重述为「项目展示材料与实验证据」线（A4/E3/M5/依赖清单）；答辩弹药→面试弹药、答辩加分→展示加分 |
| `docs/ai-assistant/AI_GAP_CLOSURE_PLAN.md` | A4 改「文档与项目介绍材料」，待办改演示视频与项目介绍材料；答辩演示地址→演示地址、答辩加分→展示加分 |
| `docs/ai-assistant/AI_FOUR_STAGE_OPTIMIZATION_PLAN.md` | 「答辩可展示」→「面试/演示可展示」；「课程边际收益低」→「对本项目边际收益低」 |
| `docs/ai-assistant/AI_ASSISTANT_ARCHITECTURE.md` | 「课程设计测试数据」→「演示测试数据」；「课程验收」→「项目验收」 |
| `docs/ai-assistant/AI_TECH_STACK_EVALUATION.md` | 8 处「课程项目/课程验收/课程周期/课程演示」改个人项目/项目验收/项目周期/演示环境（选型结论与数字不变） |
| `docs/ai-assistant/AI_CRAG_FEASIBILITY_REVIEW.md` | 「课程生产环境」→「本项目生产环境」；「课程项目低频使用」→「个人项目低频使用」 |
| `docs/ai-assistant/AI_KNOWLEDGE_IMPORT_GUIDE.md` | 适用对象「课程验收人员」→「项目验收人员」；license_note 示例「仅用于课程设计」→「仅用于演示项目」 |
| `docs/ai-assistant/AI_RAG_EVALUATION.md` | 结论句「本次课程项目」→「本项目」（评测数字不变） |
| `docs/testing/AI_SECURITY_REVIEW.md` | 「课程周期内不构成风险」→「演示项目周期内不构成风险」（审查结论不变） |
| `frontend/src/legal/terms.md` | 「课程演示项目」→「演示项目（仅测试数据）」（2 处）；知识产权「课程演示用途」→「演示用途」；联系渠道删「课程联系渠道」（仓库 Issues 保留）；非诊断声明保留 |
| `frontend/src/legal/privacy.md` | 未成年人条款「课程演示项目」→「演示项目（仅测试数据）」；联系渠道删「课程联系渠道」 |
| `frontend/src/legal/sensitive.md` | 联系渠道删「课程联系渠道」（仓库 Issues 保留） |
| `docs/project-management/DEVELOPMENT_LOG.md` | 追加本 DEC-077 条目；历史条目原文保留 |

- **未改动说明**：`docs/AI_ENGINEER_STUDY_PLAN.md` 中「课程」均指 B 站学习课程（非课程设计框架），保留；`docs/testing/regression-*.md`、TEST_REPORT/AI_TEST_REPORT 历史结论、BUG005_BUG021_FIX_PLAN 历史方案按不改写历史惯例保留；backend/、frontend/src（legal 除外）、deploy/、scripts/、.github/ 零改动。
- **验证方式与结果**：纯文档改动，零代码/配置/测试/CI 变更，无需回归测试（沿用 DEC-076 基线：后端单测 355/355、vitest 98/98、E2E 20/20）；全部真实测试数字、「待/未执行」标注与诚实披露逐项保留。
- **状态**：文档包装完成；生产仍 DEC-070 版本 0.11.1，本地 0.11.1 含 DEC-076 整改；BUG 总数 66、未关闭 7 项不变；**本轮未提交未推送**（SKILL §〇.7，待用户授权）。

### DEC-078：DEC-076 生产部署与验收（2026-12-18 18:33，用户授权含 JWT 轮换与改密）

- **部署**：upload.ps1（0.11.1，含 security-headers.conf 补传修复）→ 服务器 .env 增 BACKUP_PASSPHRASE + JWT_SECRET 轮换（openssl rand）→ V011 手动迁移（40 表核对）→ 宿主 snippet（301）cp+nginx -t+reload → admin/demo 改密（SQL 文件单引号执行，LENGTH=60 核对）→ deploy.sh up → 三容器 healthy。
- **验收**：verify_prod_0105 **21/21** + verify_prod_0111 **12/12**（bundle 断言改动态解析）；http 301→https、四安全头实拉、无 HSTS；/legal/privacy 200；旧 assistant 未登录 401/认证 404；MiShop 200/TCM 200 共存正常；加密备份 .enc（600/目录 700）+ restore.sh 演练 **PASSED**（40 表行数一致）。ACCEPTANCE §13 填写完毕（4–10 项诚实标注为本地验证）。
- **过程缺陷与修复（均取证）**：① ssh bash -s 被 docker compose exec -T 吞 stdin → 分段 + </dev/null；② BCrypt 哈希远程 sh 双引号展开致改密失效 → SQL 文件执行；③ backup.sh pipefail + weekly glob 无匹配 ls=2 → || true；④ NoResourceFoundException 被 catch-all 映射 500 → GlobalExceptionHandler 404 映射 + 单测（**356/356**）+ 重部署复测 404；⑤ 重部署约 40s 容器重建窗口公网 502（用户反馈即此窗口），healthy 后恢复 200。
- **定位包装（DEC-077，所有者指示）**：28 份文档去课程化→个人独立开发项目叙事；历史条目原文保留；诚实披露（AI 辅助/演示环境仅测试数据/自签名/已知限制/真实数字）全部保留；修改要点清单见 DEC-077 条目。
- **Git**：本地提交 b9bfeac/aab85c8 + 本轮提交后**推送 origin/main（用户授权）**。
- **状态**：生产 = 本地 = 0.11.1（DEC-076+DEC-078）；BUG 总数 66、未关闭 7 项；剩余：演示视频与项目介绍材料（BUG-010 重述）、HSTS/异地备份/多实例限流待条件具备。

### DEC-079：生产白屏根因修复（MSYS 环境变量改写，2026-12-18）

- **现象**：DEC-078 重部署后用户反馈"无 502 但页面空白"。取证：无头浏览器请求 `https://101.37.241.65/Android/1/Git/yaoanjian/assets/index-*.js` 404；部署 index.html 的 base 被污染。
- **根因**：Git Bash(MSYS2) 对形如 POSIX 路径的**环境变量赋值**做路径转换，`VITE_BASE=/yaoanjian/` 被改写为 Git 安装目录前缀；vite base 随之污染。upload.ps1 与 verify_prod_0105 用子串匹配（includes/无锚定正则）未能发现（BUG-049 同类验证盲区）。
- **修复**：`MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL='*' VITE_BASE=/yaoanjian/ VITE_API_BASE=/yaoanjian/api npm run build` 重建；upload.ps1 守卫改引号锚定 `src="/yaoanjian/assets/`；verify_prod_0105 增引号锚定 base 断言 + MSYS/盘符污染断言（首版盘符正则误报 favicon data-URI 的 http://，收窄为引号/等号/空白后盘符）；资源实拉改引号锚定解析。
- **验证**：重部署后无头浏览器 /profile 正常（未登录跳 login?redirect=/profile，BODYLEN 2704，0 pageerror/0 reqfail）；verify_prod_0105 **22/22**、0111 **12/12**；BUG-073 登记已修复。
- **教训落档**：Windows Git Bash 下向 Windows 程序传路径形环境变量必须加 MSYS_NO_PATHCONV=1；验收断言禁止无锚定子串匹配（写入 DEC-079 与回归报告）。
