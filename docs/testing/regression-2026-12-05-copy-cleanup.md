# 回归测试记录：全站页面标题说明性小字移除（2026-12-05，DEC-042）

## 范围

纯前端文案清理（用户请求，附用药记录页截图示例「这次用药，后来怎么样了」下方副文）。后端与数据库未改动（保持 **0.10.3**，生产仍 0.8.0，未提交未部署）。

## 删除清单（14 处文案）

用户端 6 页标题副文：

- `SearchView.vue`：lede-sub（成分逐项比对说明）。
- `RecordsView.vue`：rec-sub（「筛查只是事前…」）。
- `CommonDrugsView.vue`：lede-sub（本地库/openFDA 回填说明）。
- `DrugDetailView.vue`：lede-sub（「仅展示本地药库…」）。
- `AssistantView.vue`：页头 p（「助手会调用平台药品库…规则引擎…」）+ 首页 home__desc（功能简介）。
- `LoginView.vue`：login-sub（品牌宣传段）。

管理端 6 页 admin-sub：AdminOverviewView、AdminDrugsView、AdminUsersView、AdminRulesView、AdminReferenceView、AdminMedicationsView。

RecordsView 侧栏 2 条：「复诊摘要」功能说明（side-body）、「统计窗口为最近 90 天；颜色只标风险，不标装饰。」注释。

同步清理死样式：SearchView .lede-sub、RecordsView .rec-sub/.side-body、LoginView .login-sub（含媒体查询）、AssistantView .home__desc、admin.css .admin-sub。

## 刻意保留（合规红线）

- ConsentView 同意书全部法定告知文案（个保法单独同意说明、处理规则）。
- 各页空态提示（「还没有用药记录」等）、只读共享提示、CandidatesView 规格选择安全提示。
- SearchView 输入 hint、ResultView 与 AI 助手的合规免责及「未命中不等于安全」文案。
- eyebrow 编号行与数据 meta 行（档案号/规格/厂商等事实信息）。
- 「生成并复制摘要」按钮行为不变（摘要本就不含身份信息）。

## 真实验证结果

- rg 全仓复核 `lede-sub|rec-sub|admin-sub|login-sub|home__desc|side-body`：模板与样式残留 **0 处**。
- `npm test`（vitest）：**43/43 通过**（8 文件；ConfirmCard 的 router-link/el-button 警告为既有基线噪音）。
- `npm run build`（vite 5.4.21）：**通过**，2331 modules，30.75s；LoginView/SearchView/RecordsView/AssistantView CSS 体积下降（如 LoginView 3.75→3.57 kB），仅既有大包提示。
- 5173 dev server HMR 生效；8080 IDE 后端未触碰。

## 手工验收步骤（浏览器，待用户执行）

1. 逐页查看 查药/用药记录/常见药品/药品详情/AI 助手/登录页 与 6 个管理页：主标题下不再出现说明性小字。
2. 用药记录页右侧「复诊摘要」只剩标题与按钮，「近 90 天」底部注释消失；按钮功能正常。
3. AI 助手首页问候语保留，功能简介段消失；常见问题与快捷入口正常。
4. 同意书页文案完整未动。

## 已知限制

- 本轮验证为残留扫描 + 单测 + 生产构建，未做浏览器人工实测；删除后标题与正文间距的观感待用户确认（如觉得留白过大可再微调 margin）。
