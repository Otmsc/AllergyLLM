# 回归记录：知识库数据丰富与药品图片补齐（DEC-044，2026-12-05）

## 1. 范围与性质

- **纯数据丰富，无业务代码改动**：后端保持 **0.10.4**（pom 未动），前端源码未改（仅新增 `frontend/public/img/drugs/*.jpg` 静态资源），无表结构变更、无新迁移。
- 数据写入全部走既有管理端 API（成分/药成分关联/规则审核/RAG 上传与审核），图片 URL 走 SQL 更新 `drug.image_url`。
- 审核边界（用户授权「有权威证明的直接审核通过」）：DIRECT 类教科书级药理分类与核实过的科普直接 APPROVED；含糊 CROSS/RELATED 留 PENDING 待人工审核。**PENDING 规则不进风险判定，规则引擎仍是风险结果唯一权威。**
- 密钥红线：本轮博查 Key 仅存 `backend/.run/dec044.env.json`（git 忽略），未写入仓库/文档/日志。

## 2. 数据写入结果（真实执行，失败 0）

执行脚本 `scripts/enrich_knowledge_2026.mjs`（幂等，走管理端 API），结果存 `scripts/_dec044_enrich_result.json`；计划在 `scripts/_dec044_plan.json`。

| 项目 | 数量 | 说明 |
| --- | --- | --- |
| 新建成分 | **87**（203→290） | 复方感冒药/中成药/OTC 外用等缺失成分，id 408-494 |
| 新建药-成分关联 | **201**（19→220） | 覆盖 117 个药；有成分药 **133/139** |
| 既有 PENDING 规则批准 | **60** | 权威药理分类明确（青霉素类/头孢类/NSAID/喹诺酮/大环内酯等 DIRECT） |
| 新建规则 | **18**（15 批准 / 3 留 PENDING） | APPROVED 合计 **78**（3+75），PENDING 合计 **10**（7 旧 + 3 新） |
| 新科普 RAG 文档 | **15 篇全部 APPROVED** | APPROVED 文档 **116**（101+15），分段 **1230**（1185+45） |
| 知识来源 | +1（**160**） | source_id=163「药安鉴科普知识汇编（权威来源整理）」MANUAL_REVIEW |
| drug 146 数据修复 | 1 | 开塞露适应症/用法误存英文滴眼液文本 → 核实后甘油灌肠内容（BUG-043） |

- 复方组成依据博查多源核验：证据 `scripts/_dec044_bocha_results.json`、摘要 `scripts/_dec044_bocha_digest.txt`。
- 15 篇科普原文 `scripts/knowledge-2026/01-common-allergens.txt` … `15-allergy-daily-care.txt`（常见过敏原总览/芒果/花生/牛奶vs乳糖/鸡蛋/海鲜/小麦麸质WDEIA/大豆/坚果种子/口腔过敏综合征/药物过敏vs不良反应/严重过敏反应急救/辅料过敏原/过敏原检测/日常注意），每篇文末列权威参考（中国药典2020、WHO/IUIS、WAO、EAACI/NIAID、中华医学会变态反应学分会共识等），平台整理撰写不复制来源正文。
- 审核意见统一模板：「药理分类与说明书禁忌明确（权威教科书/说明书级证据），经用户授权（DEC-044）审核通过；风险判定仍以规则引擎为唯一权威。」
- **留 PENDING（10 条）**：旧 relation_id 18（氨曲南 CROSS）、24（柳氮磺吡啶 RELATED）、46（塞来昔布 RELATED）、69-72（乳糖/花生油/大豆油/卵磷脂 RELATED）；新 3 条：水杨酸→NSAID RELATED、格列吡嗪/格列美脲→磺胺类 CROSS。
- 跳过成分的 6 个顺势疗法 US 药（200/201/210/211/215/226）：成分为顺势疗法母酊混合物，无标准过敏原映射依据，登记已知限制。

## 3. 药品图片补齐（DailyMed NLM 公开接口）

脚本 `scripts/fetch_images_dec044.mjs`（350ms 限速）+ 修正脚本 `scripts/fix_images_dec044.mjs`；清单 `scripts/_dec044_image_manifest.json`、SQL `scripts/_dec044_image_updates.sql`（已执行）。

- 39 个无图目标 → **38 张 jpg 成功**，1 个未匹配（drug 211，DailyMed 0 候选）。
- 主跑 37 张后发现 2 处问题并修正：
  1. **drug 9（ASPIRIN 81 MG）误配**：宽松 contains 匹配把「GREEN GUARD MAXIMUM **NON-ASPIRIN**（对乙酰氨基酚）」当成阿司匹林。修正脚本按「括号内活性成分单一且排除 NON- 前缀」严格重抓 → 「ASPIRIN 81MG ADULT LOW DOSE (ASPIRIN) TABLET, DELAYED RELEASE [PHARMAMED USA INC]」，已人工看图核实为阿司匹林 Drug Facts 标签。
  2. **drug 3（布洛芬缓释胶囊，演示药）首轮未匹配**：按胶囊剂型重抓 → 「IBUPROFEN MINIS (IBUPROFEN) CAPSULE, LIQUID FILLED [CVS PHARMACY]」，已人工看图核实。
- 写库后 `drug.image_url` 分布（139 药）：**jpg 101 / svg 占位 37 / 无图 1**（drug 211）。
- 6 个顺势疗法药按「标题含目标成分」宽松匹配到同成分类产品标签图（前端固定标注「图片来源：DailyMed (NLM) · 非本药实拍，仅供参考」，`DrugDetailView.vue` 既有逻辑）。
- 前端访问实测：`http://localhost:5173/img/drugs/9.jpg`、`3.jpg`、`226.jpg` 均 HTTP 200。

## 4. RAG 固定测试集回归（不回归验证）

`scripts/evaluate_rag.ps1`（测试集 `docs/ai-assistant/test-data/rag_testset.json`，结果 `scripts/_dec044_rag_eval_results.json`）：

- **20/20 PASS**，Recall@5=**1.0**、MRR=**1.0**、准确率=**1.0**，P95=**744ms**、Max=749ms（本机 8080 IDE 后端）。
- 无关问题/不存在知识正确判定证据不足（Q17-Q19），矛盾证据提示正常（Q20）。

## 5. 新科普检索命中验证（真实接口）

`scripts/verify_dec044_search.mjs`（user 登录 → `POST /api/rag/search`，结果 `scripts/_dec044_search_check.json`）：**5/5 PASS**

| 查询 | top1 命中 |
| --- | --- |
| 常见过敏原有哪些 | 常见过敏原总览：食物、药物与吸入性过敏原 |
| 芒果有哪些过敏原 | 芒果过敏的可能过敏原与漆树科交叉反应 |
| 牛奶过敏和乳糖不耐受有什么区别 | 牛奶过敏与乳糖不耐受的区别 |
| 严重过敏反应怎么急救 | 前 5 含「严重过敏反应的识别与急救处理」 |
| 口腔过敏综合征是什么 | 口腔过敏综合征与花粉-食物交叉反应 |

## 6. Agent 端到端 + 风险筛查回归

`scripts/verify_dec044_agent.mjs`（8080 真实接口，结果 `scripts/_dec044_agent_check.json`）：**9/9 PASS**

1. 「常见过敏原有哪些」→ **answerSource=KNOWLEDGE_BASE**（此前为 LLM_GENERAL/拒答），KNOWLEDGE_SEARCH SUCCESS，回答含具体过敏原内容、无「未检索到」话术、零 PROFILE_ALLERGY 劫持。
2. 「芒果有哪些过敏原」→ **KNOWLEDGE_BASE**，证据引用新芒果科普文档（此前只能走通用知识/外部增强）。
3. 风险筛查回归：profileId=7（青霉素档案）→ 阿莫西林胶囊（drug 1）仍 **MATCHED/HIGH**（screeningId=25）。
4. **新批准规则真实生效**：青霉素V钾片（drug 104，本轮新增成分链接+规则）→ **MATCHED/HIGH**，matchedCount=1，「检测到高风险关联，命中 1 条已审核规则」（screeningId=26）。

测试会话 394/395 已删除（DELETE code=0）；筛查记录 25/26 为测试账号 user 的正常业务记录，与此前回归留痕口径一致。

## 7. 已知限制与遗留

1. 6 个顺势疗法 US 药无成分/规则映射（200/201/210/211/215/226），其中 211 也无图片；37 个中文药仍用 SVG 占位图（无公开可核实图源）。
2. 10 条 PENDING 规则（含糊 CROSS/RELATED）待人工审核，未进风险判定。
3. 图片为 DailyMed 公开标签图，非本药实拍（前端已固定免责标注）；顺势疗法药为同成分类产品图。
4. `scripts/verify_general_knowledge.ps1` 中「芒果/常见过敏原 → LLM_GENERAL/EXTERNAL_AUGMENTED」的旧断言基于知识缺口时代预期，本轮科普入库后这些话题改走 KNOWLEDGE_BASE（**预期行为改善**），该脚本相关断言待下轮同步更新；本轮以 `verify_dec044_search.mjs` + `verify_dec044_agent.mjs` 覆盖。
5. 未做浏览器人工实测（接口层全量验证 + 图片人工看图核实）；未提交 Git、未部署（生产仍 0.8.0，不含本轮数据）。

## 8. 环境

- 8080 IDE 后端（0.10.4）、5173 前端 dev、本机 MySQL 8.0 `allergy_llm`，全部真实运行。
- 数据计数核对 `scripts/_dec044_counts.txt`：ingredient 290 / drug_ingredient 220 / 有成分药 133 / 规则 APPROVED 78 / PENDING 10 / RAG APPROVED 116 / chunks 1230 / sources 160。
