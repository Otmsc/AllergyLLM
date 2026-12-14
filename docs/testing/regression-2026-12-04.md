# 回归测试记录：AI 助手实测问题修复（2026-12-04）

来源：用户浏览器实测（会话 289，12:22-12:23）反馈两类问题：完整回答后仍提示「流式连接意外结束」；「每次吃芒果都会过敏 这是怎么回事」被回复「请告诉我药品名称」且标注「模型服务不可用」。

## BUG-027（P1）SSE 正常收尾被误报为意外中断

- 复现步骤：登录 → AI 助手提问任意问题（如「青霉素过敏，用药要注意什么？」）→ 回答完整生成后，消息仍出现黄色横幅「流式连接意外结束」并显示「错误重试」。
- 根因：后端 `AgentOrchestrator.finishStream` 发送 `event:done` 后 `emitter.complete()` 关闭连接（`Connection: close`）；前端 `frontend/src/api/ai.js` 读流循环在 reader `done`（连接正常关闭）时无条件回调 `onError('流式连接意外结束')`，未判断是否已收到终态事件，`AssistantView` 将已完成消息覆盖为 error 状态。
- 修复：`ai.js` 增加 `settled` 标记（收到 `done`/`error` 即置位），连接关闭与读取异常时仅在未收到终态事件才报错；`AssistantView.vue` 无涉逻辑改动。
- 回归：
  - 前端单测 `ai.test.js` 新增 4 例：done 后关闭不报错、无终态关闭报错、error 后关闭不重复报错、done 跨 chunk 拆包正确收尾。vitest **29/29 通过**。
  - 真实接口：`POST /api/ai/agent/chat/stream`（0.8.1，8085）返回 200，原始流含 `event:meta → event:delta* → event:done` 完整序列后正常关闭（4004 字节，2495ms）。

## BUG-028（P1）弱筛查关键词劫持通用提问 + 误导性降级警告

- 复现步骤：提问「每次吃芒果都会过敏 这是怎么回事」→ 回复「要进行过敏风险筛查，请告诉我药品名称…」，头部显示「本地模板 · 模型降级」，警告称「模型服务不可用」。
- 根因：`AgentOrchestrator` 的 `SCREENING_KW` 含弱关键词「会过敏」，无药品实体时无条件短路到「追问药名」分支，未调用模型；`buildWarning` 对所有 fallback 一律追加「模型服务不可用」，把确定性路由直答误报为模型故障。
- 修复（不动架构，仅路由门槛与文案）：
  - 新增 `SCREENING_STRONG_KW`（筛查/风险/禁忌/能不能/能否/敢不敢/能吃/能用/可用/安全）与 `DRUG_CONTEXT_KW`（药/服用/服药/用药/胶囊/片剂/颗粒/注射液/口服液/冲剂/糖浆/针剂）；无药品的筛查追问仅在强意图或药品语境下触发，否则放行走知识库检索 + LLM 通用问答。
  - `buildWarning` 区分：`directAnswer != null`（确定性路由直答）→「本次回答由平台确定性规则生成」；真实模型失败才提示「模型服务不可用」。
  - 前端横幅改为「本次回答由本地确定性模板生成，具体原因见下方说明」，头部标签「本地模板 · 模型降级」改为「本地模板」，具体原因由后端 warning 脚注承载。
- 回归：
  - 后端单测 `AgentOrchestratorTest` 新增 3 例：芒果问题路由 KNOWLEDGE_SEARCH、「这个药会过敏吗」仍追问且警告不含「模型服务不可用」、「有过敏风险吗」强意图仍追问。`mvn test` **177/177 通过**（0.8.1）。
  - 真实接口（0.8.1，8085，admin）：
    - 芒果问题 → provider=DEEPSEEK、fallback=false、needClarification=false、tools=KNOWLEDGE_SEARCH；回答如实说明知识库无芒果过敏已审核资料、证据不足不编造机制、建议咨询医生（符合「无证据拒答」安全约束）。
    - 「这个药会过敏吗」→ needClarification=true、警告含「确定性规则」、不含「模型服务不可用」。
    - 「阿莫西林胶囊能用吗」→ tools=RISK_SCREENING（admin 无档案，按预期进入档案澄清；引擎权威逻辑由单测与阶段七 48/48 覆盖）。
    - 「维生素C片的作用是什么」SSE → DRUG_LOOKUP+INGREDIENT_LOOKUP 成功、DEEPSEEK 流式回答、done 完整。
  - `npm run build` 通过（含 VITE_BASE=/yaoanjian/ 生产参数重建）。
- 测试数据清理：回归产生的会话 290-293 已通过 API 删除，admin 会话计数复核为 0；8085 验证进程已停止，8080 留给 IDE。

## 遗留与生效条件

- 本地 IDE 后端需重启（Rebuild 后运行 `AllergyApplication`）才能加载 0.8.1 修复；前端 dev server 刷新即生效。
- 生产服务器仍运行 0.8.0 镜像（含此两问题），需重新构建镜像并走 `deploy.sh` 升级后生效；按约定等待用户确认后再部署。
- 知识库未收录主题的通用提问仍按「证据不足拒答」安全策略回答（如芒果过敏机制），属设计约束而非缺陷；扩充知识需走审核流程（BUG-022）。
