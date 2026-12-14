# 界面设计阶段 · 交付说明

本目录是“药物过敏风险智能筛查平台（药安）”界面设计阶段的完整交付物，对应任务要求：

1. 管理系统的界面原型截图
2. 其他端（用户 Web / 移动 H5）的界面原型截图
3. PDF 功能文档：详细描述预计需要实现的功能

## 一、先看什么

- **提交主文件**：[界面设计与功能说明书.pdf](computer:///c:/Users/tom/Desktop/软件工程课程设计/docs/interface-design/界面设计与功能说明书.pdf)
- **截图目录**：[screenshots](file:///c:/Users/tom/Desktop/软件工程课程设计/docs/interface-design/screenshots)
- **管理端可交互原型**：[admin-prototype.html](file:///c:/Users/tom/Desktop/软件工程课程设计/docs/interface-design/admin-prototype.html)
- **功能文档源文件（可编辑）**：[functional-document.html](file:///c:/Users/tom/Desktop/软件工程课程设计/docs/interface-design/functional-document.html)

PDF 共 40 页，包含文档信息、章节导航、三端功能详述、权限矩阵、状态机、数据表、接口清单、截图索引与验收清单。

## 二、交付材料对照

| 任务要求 | 对应文件 | 说明 |
| --- | --- | --- |
| 管理系统的界面原型截图 | `screenshots/admin-*.png`（8 张） | 登录、总览、药品、过敏原、规则、筛查、用户、日志 |
| 其他端的界面原型截图 | `screenshots/user-*.png`（8 张） | 登录、同意、档案、查药、候选（2 张）、结果、记录 |
| 移动端界面 | `screenshots/mobile-*.png`（5 张） | 登录、档案、查药、结果、记录；390px 宽度 |
| PDF 功能文档 | `界面设计与功能说明书.pdf` | 详细功能、流程、权限、状态、接口、验收 |
| 补充 UML 图 | `screenshots/diagram-use-case.png`、`diagram-sequence.png` | 用例图（严格 UML）与筛查顺序图 |

## 三、截图清单

### 管理端（高保真原型，未接后端）

| 文件 | 页面 | 内容 |
| --- | --- | --- |
| `admin-login.png` | 管理员登录 | 品牌区、登录纸页、审计提示 |
| `admin-dashboard.png` | 运行总览 | 指标、筛查台账、待处理、结论分布、数据质量 |
| `admin-drugs.png` | 药品知识库 | 筛选、药品台账、成分/来源登记卡、最近变更 |
| `admin-allergens.png` | 过敏原字典 | 标准名、别名、关联规则/档案 |
| `admin-rules.png` | 交叉反应规则 | 待审、证据等级、审核人、证据链与审核动作 |
| `admin-screenings.png` | 筛查记录 | 台账检索、高风险证据卡、规则版本追溯 |
| `admin-users.png` | 用户与档案 | 账号、档案、同意记录、家属授权规划提示 |
| `admin-logs.png` | 操作日志 | 登录、规则提交、药品更新、查询与拒绝记录 |

### 用户 Web（真实运行截图，1440px）

| 文件 | 页面 | 内容 |
| --- | --- | --- |
| `user-login.png` | 登录 | 品牌宣言 + 登录纸页 |
| `user-consent.png` | 单独同意 | 同意书版本、处理目的、保存期限、勾选状态 |
| `user-profile.png` | 我的档案 | 身份、完整度、过敏账页、家庭档案未接入、右侧风险谱 |
| `user-search.png` | 查药品 | 检索台、最近查询、最近筛查药品 |
| `user-candidates-list.png` | 候选药品 | 同名不同规格、按剂型/厂商筛选、历史结论 |
| `user-candidates.png` | 候选药品（单结果） | 阿莫西林单结果状态 |
| `user-result.png` | 筛查报告 | 判定印章、四段标尺、命中明细、急救提示、AI 未接入 |
| `user-records.png` | 筛查记录 | 日期台账、复诊摘要、最近筛查、用药记录未接入 |

### 移动 H5（真实运行截图，390×844）

| 文件 | 页面 |
| --- | --- |
| `mobile-login.png` | 登录 |
| `mobile-profile.png` | 我的档案 |
| `mobile-search.png` | 查药品 |
| `mobile-result.png` | 筛查报告 |
| `mobile-records.png` | 筛查记录 |

## 四、已实现与规划的边界

- **已实现**：用户端注册/登录、单独同意页、档案与过敏史、药品检索、候选确认、筛查、报告、记录、工具与无障碍偏好。
- **高保真原型**：管理端 8 个页面，仅定义界面与功能，未接入后端；截图中的数字、账号、日志为演示数据。
- **规划**：家属授权（P4b）、管理端接口、规则双人审核、同意记录服务端化、用药记录与 AI 解释。文档中均明确标注，不把原型当作已实现功能。
- **安全红线**：风险结论只来自结构化规则引擎；AI 不参与判定；「未完成筛查」不写成「安全」。

## 五、如何查看与提交

1. 直接打开 `界面设计与功能说明书.pdf` 查看完整文档与截图。
2. 用 Chrome / Edge 打开 `admin-prototype.html`，通过左侧导航或地址栏 hash（如 `#drugs`、`#rules`）查看各管理端页面。
3. 提交时建议：
   - PDF：`界面设计与功能说明书.pdf`
   - 管理端截图：`screenshots/admin-*.png`
   - 其他端截图：`screenshots/user-*.png`、`screenshots/mobile-*.png`
   - 如平台支持压缩包，可直接提交 `界面设计阶段交付.zip`。

## 六、截图与文档一致性

- 文档中的图号与 `screenshots/` 文件名一一对应，详见 PDF 第十章“界面原型索引”。
- 用户端截图使用测试账号 `verify_9353` 的真实数据；管理端截图使用原型演示数据，已在文档与截图中标注“原型”。
- PDF 内图片为 2× 截图，A4 打印下文字可读；表格不跨页断裂。
