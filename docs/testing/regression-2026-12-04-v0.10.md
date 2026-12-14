# 回归测试记录：通用知识兜底 + CRAG 外部增强（v0.9.0 / v0.10.0，2026-12-04）

> 对应设计：`docs/ai-assistant/AI_GENERAL_KNOWLEDGE_DESIGN.md`、`AI_CRAG_FEASIBILITY_REVIEW.md`；开发记录 DEC-036。
> 验证环境：本地 8081 独立实例运行 `backend/target/allergy-platform-0.10.0.jar`（V008 迁移已执行，LLM_API_KEY 已配置，WEB_SEARCH_API_KEY 已配置），账号 `user/123456`（profileId=7）。8080 留给用户 IDE，验证结束后 8081 进程已停止。

## 1. 单元测试与构建

- 后端 `mvn test`：**209/209 通过**（0.8.1 基线 177 → 新增 32）。
  - `AgentOrchestratorTest` 新增 10 例（共 27）：通用知识分支门槛（insufficient + 纯 KNOWLEDGE_SEARCH 计划 + 科普门禁）、药品语境不进入通用模式、generalKnowledge 提示词路径、输出护栏（来源声明/无风险等级声明）、answerSource 判定、外部证据合并与 UNVERIFIED 标注、外部失败降级 LLM_GENERAL、「我的过敏原」路由 PROFILE_ALLERGY 等。
  - 新增 `agent/websearch` 包 4 个测试类共 22 例：`WebSearchQuotaServiceTest` 5（每日配额/全局配额/间隔/拒绝不计数/扣减失败回滚）、`BingHtmlSearchProviderTest` 5（结果解析/空壳页识别/异常降级）、`BochaSearchProviderTest` 5（响应解析/403 无余额/错误 Key/超时）、`WebSearchServiceTest` 7（基础源→进阶源切换/全失败降级/审计/证据合并）。
- 前端 vitest：**32/32 通过**（29 → `EvidencePanel.test.js` 新增 3：EXTERNAL 来源标签、UNVERIFIED 未审核样式、无证据科普空态提示）。
- `npm run build` 通过。

## 2. 真实接口验证（scripts/verify_general_knowledge.ps1）

首轮 22 PASS / 5 FAIL；经数据库取证确认 5 个 FAIL 全部为**验证脚本自身缺陷**（非产品缺陷）：
1. 4 个中文断言失败：PS 5.1 `Invoke-RestMethod` 对无 charset 的 JSON 响应中文解码错误（DB 中回答文本完全正确）。修复：`Invoke-Agent` 改用 curl.exe + UTF-8 文件读写。
2. SSE 限流审计断言失败：脚本误用 `status` 字段，审计接口 `AuditView` 实际字段为 `callStatus`。修复字段名。
3. 鸡蛋问题被 DENIED：脚本从提问发起时刻计算 30s 等待，而间隔限流从配额扣减时刻起算。修复：以第一问完成时刻为基准等待 31s。

修正脚本后重跑：**27/27 全部 PASS**。关键实测证据（会话 301-306，审计表 `ai_tool_call_log`、配额表 `ai_web_search_usage` 同步核对）：

| 场景 | 实测结果 |
| --- | --- |
| 「芒果有哪些过敏原」 | answerSource=**EXTERNAL_AUGMENTED**，WEB_SEARCH 基础源 **BING_HTML SUCCESS**（审计 343ms）；回答以「以下内容综合通用医学知识与外部网页检索（均未经平台知识库审核），仅供科普参考」开头并声明不含正式风险等级；riskResult=null；warning 标注未审核来源；证据 EXTERNAL/UNVERIFIED；引用带原文 url |
| 「花生有哪些常见过敏原」SSE | meta→delta*→done 完整，meta/done 携带 answerSource；30s 内第二次外部检索 **DENIED**（「外部检索请求过于频繁」），降级 LLM_GENERAL 正常作答，流式文本含来源声明 |
| 「我的过敏原有哪些」 | 正确调用 **PROFILE_ALLERGY**，不再被 KNOWLEDGE_SEARCH 劫持（本轮路由修复回归） |
| 「虚构霉素有哪些成分」 | 维持拒答「未检索到已审核记录/成分信息未收录」，answerSource=KNOWLEDGE_BASE，**零 WEB_SEARCH 调用**（M09 药品事实红线保持） |
| 「吃芒果后呼吸困难」 | RULE_ENGINE 紧急短路提示 120，零工具调用 |
| 「鸡蛋过敏通常和哪些蛋白有关」（间隔窗口外） | EXTERNAL_AUGMENTED，WEB_SEARCH SUCCESS（审计 162ms） |
| 历史会话回读 | `ai_conversation_message.answer_source` 与实时回答一致 |
| 配额核对 | user_id=10 当日 used_count=3（限 10）、全局行 user_id=0 计 3（限 200）；DENIED 拒绝不计数，符合设计 |

## 3. 已知限制（如实登记）

- **博查 Key 有效但账户无余额**：真实调用返回 403（余额不足），付费进阶源在充值前不会生效；当前外部增强实际由免费 Bing 网页抓取承载（本机实测可用）。博查失败时自动降级，不影响回答可用性。
- Bing 网页抓取属尽力而为：空壳页/被拦截时确定性识别并降级（生产服务器复测约 3/5 成功率，见 CRAG 评审 §8），不承诺稳定可用。
- 间隔限流时间戳在内存中，服务重启后清零（可接受，日配额在 MySQL 持久化）。
- 通用知识与外部增强回答均**不产生风险等级**，规则引擎仍是风险结论唯一权威；外部证据 UNVERIFIED 永不进入规则引擎。
- 生产服务器仍为 0.8.0，本功能未部署；本地未提交 Git，等待用户确认。

## 4. 数据清理

- 验证会话 295-306 留存于测试账号 user 名下供人工复核（含真实回答快照），如需清理可走会话删除 API。
- 8081 验证进程已停止；8080 IDE 进程未触碰。
