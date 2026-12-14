# 回归测试记录：前端丰富方案 1/3/4/6（2026-12-05，DEC-041）

## 范围

纯前端功能增强，后端与数据库未改动（后端保持 **0.10.3**，pom 未动，生产仍 0.8.0，未提交未部署）。用户从 DEC-040 构思方案中确认实施 4 项：

1. 会话搜索与导出（AssistantView）
3. 过敏反应时间线（RecordsView）
4. 药品成分关系图（DrugDetailView）
6. 骨架屏（CommonDrugsView / DrugDetailView / AssistantView）

## 改动清单

新增（frontend/src/）：

- `utils/conversationExport.js`：Markdown 导出纯函数（标题/导出时间/角色+时间+正文/riskTagText 风险摘要/warning 引用块/免责脚注；过滤 streaming 与空消息；**不含 toolCalls 内部工具明细**）+ Blob 下载。
- `utils/conversationExport.test.js`：4 用例。
- `utils/ingredientGraph.js`：buildIngredientGraph 纯函数，仅 reviewStatus=APPROVED，活性成分优先，MAX_INGREDIENTS=10、每成分过敏原上限 6，过敏原按 allergenId 去重。
- `utils/ingredientGraph.test.js`：4 用例。
- `components/ReactionTimeline.vue`：时间线组件（severity 色点 HIGH红/MEDIUM琥珀/LOW绿/UNKNOWN灰；canEdit 控制编辑删除）。
- `components/ReactionTimeline.test.js`：3 用例。
- `components/IngredientGraph.vue`：ECharts GraphChart 三列关系图（echarts/core tree-shake；failed 降级"仅展示成分"；无 APPROVED 空态"未收录已审核关联。未查询到关联不等于安全"；常驻"正式风险以筛查为准"）。
- `components/SkeletonBlock.vue`：骨架屏（variant=lines/table/detail/chat + rows，复用全局 shimmer）。

修改（frontend/src/）：

- `api/index.js`：新增 `listIngredientAllergens(ingredientId, page, size)` → GET `/knowledge/ingredients/{id}/allergens`（后端已有接口，未改后端）。
- `views/AssistantView.vue`：历史抽屉标题搜索（historyKeyword/filteredConversations）、「导出」按钮（exportConversation，空内容 warning）、历史消息与抽屉骨架屏、loadingConversations 状态。
- `views/RecordsView.vue`：反应日志「列表/时间线」切换（reactionView），时间线分支接 ReactionTimeline，编辑删除沿用 openReaction/removeReaction 与 canEdit。
- `views/DrugDetailView.vue`：loadRelations（Promise.allSettled 并行取成分关联，全失败置 failed）、IngredientGraph 接入（仅有成分时渲染）、详情骨架屏。
- `views/CommonDrugsView.vue`：药库加载提示换表格骨架屏。

## 真实验证结果

- `npm test`（vitest，frontend/）：**43/43 通过**，8 个测试文件（基线 32 + 新增 11：conversationExport 4、ingredientGraph 4、ReactionTimeline 3）。stderr 中 router-link/el-button 解析警告为既有 ConfirmCard 测试基线噪音，非本轮引入。
- `npm run build`（vite 5.4.21）：**通过**，2331 modules，27.32s；仅既有大包提示（index 1.22MB / installCanvasRenderer 414KB，ECharts 共享 chunk，本轮前已存在）。
- 5173 dev server（node PID 40072）HMR 生效；8080 IDE 后端（PID 1708）未触碰。

## 红线核对

- 规则引擎唯一风险权威：关系图与导出仅整理已审核信息，不生成风险结论；关系图常驻"正式风险以筛查为准"。
- 仅展示 APPROVED 关联（ingredientGraph 过滤 + 单测覆盖）。
- 未命中不等于安全：关系图空态明示"未查询到关联不等于安全"。
- 导出与关系图不含内部工具调用明细/项目机制话术。

## 手工验收步骤（浏览器，待用户执行）

1. 助手页发起对话后点「导出」：应下载 `药安鉴对话-YYYYMMDD-HHmm.md`，内容含双方消息与合规脚注，无工具明细；空会话点导出应提示无可导出内容。
2. 历史抽屉输入关键词：列表按标题实时过滤，无匹配显示空态。
3. 档案页反应日志切「时间线」：色点与严重程度对应，编辑/删除与列表视图行为一致；只读共享档案无操作按钮。
4. 药品详情（含成分且有已审核关联的药品）：三列图 药品→成分→过敏原，悬停显示匹配类型/风险等级；无关联药品显示空态提示。
5. 刷新药库/详情/助手历史：加载期间显示骨架屏而非文字提示。

## 已知限制

- 本轮验证为单测 + 生产构建，**未做浏览器人工实测**；关系图渲染、导出下载、时间线切换的页面实际表现待用户按上述步骤确认。
- 关系图仅覆盖数据库已有 APPROVED 关联；数据缺乏时为空态提示（数据建设属另一任务）。
- 剩余构思方案（②证据来源预览、⑤记录筛选导出、⑦深色模式、⑧风险对比）未实施，实施前需按 SKILL §1b 再次确认。
