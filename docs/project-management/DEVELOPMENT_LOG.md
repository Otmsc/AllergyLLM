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
