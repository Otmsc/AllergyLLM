# 回归记录：界面模式开关移除，完整界面保留为唯一体验（DEC-050）

- 日期：2026-12-07
- 范围：纯前端；后端零改动保持 **0.10.5**；生产仍 **0.8.0**，未提交 Git、未部署。
- 关联：DEVELOPMENT_LOG DEC-050；非缺陷，不立 BUG 编号（沿用 DEC-042/046 先例）。

## 1. 背景与需求转折

1. 用户先询问用户端右侧工具栏「完整界面 / 默认界面」的差别。核实：唯一差别是结果页 ScanRitual 比对过程演示动画，风险结论、证据、交互完全一致。
2. 用户判定该切换功能多余，要求「直接全部删掉」，并另请构思右侧工具栏可替代的功能（仅构思）。
3. 首轮按「开关 + ScanRitual 组件全删」执行并通过回归；用户随即澄清「**需要只保留完整的界面**」。最终意图确认为：**删除开关，完整界面体验（比对演示）保留为唯一界面行为**。

## 2. 最终行为

- 「默认/完整」开关从工具抽屉移除，`uiMode` 偏好不再读写；抽屉仅剩账号组（当前用户、敏感信息单独同意状态、退出登录）+ 免责声明。
- 结果页比对演示无条件可用：非灰态（tone ≠ gray）进入页面自动播放一次（sessionStorage `allergy.ritual.<id>` 防刷新重复）；「查看比对过程 / 收起比对过程」按钮常驻，可随时重看。
- 灰态（信息不完整）不播放演示，「未完成比对 ≠ 安全」文案不变。
- 规则引擎风险结论与证据展示不受影响；导航收起/恢复（navCollapsed）保留。

## 3. 过程记录（真实踩坑）

- 首轮误解需求将 `ScanRitual.vue` 一并删除；用户澄清后执行 `git restore --source=HEAD -- frontend/src/components/ScanRitual.vue` 恢复，行号指纹与删除前一致、git status 干净（= HEAD 版本）。
- 随后恢复 `ResultView.vue` 的重看按钮、ritual-wrap 挂载、closeRitual 与 .ritual-wrap 样式，仅保留开关相关删除。
- 教训：删「功能开关」与删「功能体验」是两件事，动手前应确认保留哪一半。

## 4. 文件清单（按目录）

- `frontend/src/stores/prefs.js`：删 KEY_MODE/readMode/uiMode/setUiMode/toggleUiMode；保留 navCollapsed/collapseNav/expandNav。
- `frontend/src/components/ToolDrawer.vue`：删「阅读偏好」组与 prefs 导入；副标题「阅读偏好 · 账号」→「账号」。
- `frontend/src/components/ScanRitual.vue`：保留（恢复至 HEAD 版本，无净改动）。
- `frontend/src/views/ResultView.vue`：删 prefs 导入与 isFull；`canPlayRitual = computed(() => !isIncomplete.value)`；自动播放条件仅 `displayMeta.tone !== 'gray'`。
- `frontend/src/styles/ledger.css`：删 .seg-pill 三块死样式。
- `docs/design/page-design-spec.md`：§6.7 删「流动点仅完整版开启，2s 循环」（代码从未实现流动点动画，rg 核实无对应实现，属文档超前描述，此次一并修正）；§6.9 标题与条目改「唯一界面」；§8 工具面板改现状仅账号组；§10 动效表「完整版」→「结果页（唯一界面）」。§6.6「灰态不播放扫描仪式」保留。
- `docs/interface-design/functional-document.html`：U-10「界面模式」「工具抽屉」两条改为现状描述。
- `docs/project-management/`：DEVELOPMENT_LOG（DEC-050）、CURRENT_CONTEXT（头部/§F/§I，§F 顺带修正过期的「点击震动」描述——DEC-040 已移除）、PROJECT_PROGRESS（§9 更新行）。
- 本记录。

## 5. 验证（真实执行）

| 项 | 结果 | 说明 |
| --- | --- | --- |
| vitest（12:30:15，全删版） | **53/53**（10 文件） | 首轮误删版亦通过，说明无测试依赖被删文件 |
| vitest（12:32:59，最终版） | **53/53**（10 文件） | 恢复 ScanRitual 后复跑 |
| `npm run build`（首轮 / 最终版） | 通过（37.32s / **33.37s**） | 仅既有大包体积警告 |
| `rg "uiMode\|seg-pill\|isFull" frontend/src` | 残留 **0** | 开关相关代码无遗漏 |
| ScanRitual.vue 恢复核对 | git status 干净、指纹一致 | = HEAD 版本 |

日志临时文件：`backend/.run/dec050-vitest.txt`、`dec050-build.txt`、`dec050-vitest2.txt`、`dec050-build2.txt`（git 忽略，可清理）。

## 6. 已知限制

1. 旧浏览器 localStorage 可能残留 `allergy.uiMode` 键：已无代码读取、无副作用，未做清理迁移。
2. 未做浏览器人工实测（自动播放/重看按钮的实际观感），由 vitest + build 覆盖逻辑与编译正确性。
3. `archive/ui-audit-report`、design-direction 等历史设计档案不改写，保留当时结论。
4. 后端未动，`mvn test` 未重跑（沿用 247/247 基线）。

## 7. 右侧工具栏候选功能构思（仅构思，实施前需 SKILL §1b 用户确认）

| # | 候选 | 说明 | 参考 | 成本 |
| --- | --- | --- | --- | --- |
| ① | 深色模式 | tokens.css 设计 token 体系已就绪，补一套暗色 token + prefers-color-scheme 跟随；DEC-040 候选⑦延续 | GitHub / Notion | 中 |
| ② | 字号 / 长辈模式 | 原 spec §8 规划项：放大字号行高、增大触控目标、减弱动态 | 微信 / 支付宝关怀模式 | 中 |
| ③ | 快捷操作入口 | 新筛查 / 我的档案 / 用药记录 / AI 助手四个纯路由入口，零后端改动 | 飞书侧栏快捷区 | 低 |
| ④ | 急救信息卡 | 120 指引 + 本人已确认过敏原摘要一键复制（复用 copyClinic 逻辑），急诊场景直接给医生看 | 丁香医生急救卡 | 低 |
| ⑤ | 最近查看 | 最近浏览药品 / 最近筛查结果快速返回（localStorage 或既有记录接口） | 电商最近浏览 | 低-中 |
| ⑥ | 帮助与反馈 | 常见问题 + 免责说明入口 | 通用 | 低 |

推荐：**③ + ④** 最贴合医疗工具定位且成本低；**①** 是原「阅读偏好」槽位的自然替代。均待用户确认后实施。
