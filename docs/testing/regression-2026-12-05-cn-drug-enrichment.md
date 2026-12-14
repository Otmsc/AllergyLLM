# 回归记录：国内药品占位图与缺失字段补全（DEC-045，2026-12-05）

## 1. 范围与性质

- **数据丰富为主 + 一处前端小修**：后端保持 **0.10.4**（pom 未动、无表结构变更、无新迁移）；前端仅改 `frontend/src/views/DrugDetailView.vue`（图片来源标注区分 + 说明书提示前缀匹配，BUG-044）。
- 文本字段写入全部走既有管理端 API（幂等脚本 `scripts/enrich_drugs_dec045.mjs`，只补空字段）；图片 URL 走 SQL 更新 `drug.image_url`（`scripts/_dec045_image_updates.sql`）。
- 医疗红线：**不编造字段**。凡证据缺失（OTC 标签无对应段落、多成分无单一剂量、无可靠商品图）一律留空/保留占位并登记已知限制。
- 密钥红线：博查 Key 仅存 `backend/.run/dec044.env.json`（git 忽略），未写入仓库/文档/日志。

## 2. 国内药品商品图补齐（博查付费图片搜索）

脚本 `scripts/dec045_bocha_image_probe.mjs`（候选探测）+ `scripts/dec045_fetch_cn_images.mjs`（下载）+ `scripts/_dec045_finalize_images.mjs`（判错清理与 SQL 定稿）；清单 `scripts/_dec045_image_manifest.json`（含每张图来源 URL 与宿主页面）。

- 目标：DEC-044 后仍为 SVG 占位的 37 个中文药 + 无图药。**27 张确认可用并写库**（`frontend/public/img/drugs/cn-*.jpg`，与 DB `image_url LIKE '/img/drugs/cn-%'` 计数 27 一一对应）：
  101, 109, 112, 117, 120, 122, 130, 132, 136, 138, 139, 141, 142, 143, 144, 147, 150, 151, 152, 155, 174, 176, 177, 178, 192, 193, 199。
- **每张图均经人工看图复核**（厂商/批准文号/剂型必须与 DB 一致）；典型确认：109 扬子江头孢拉定说明书图、151 太极藿香正气水（Z51022004，含酒精安瓿，与不含酒精的口服液严格区分）。
- **11 个药判错或无可靠图，删除下载文件并保留占位/原图**（manifest ok:false）：
  111（无匹配）、134（赤峰赛特莱 ≠ DB 东北制药）、148（仅保健食品图，复方甘草片必须是药品）、149（招标广告非商品图）、179（南昌济生 Z36020364 ≠ DB 江西民济）、184（无准确优泌林R图）、190（广东恒健 ≠ DB 北京益民）、191 / 195（DB 演示厂商组合市场不存在，195 为赛诺菲普通片组合）、198、211（无候选）。
- 写库后 `drug.image_url` 分布（139 药，SQL 实测）：**jpg 128 / svg 占位 10 / 无图 1**（drug 211，前端回退占位图）。
- 前端访问实测：`http://localhost:5173/img/drugs/cn-101.jpg`、`cn-151.jpg` 均 HTTP 200。

## 3. 缺失文本字段补全（管理端 API，失败 0）

执行脚本 `scripts/enrich_drugs_dec045.mjs`（幂等可重跑：只补空字段 + RAG 按标题去重），结果 `scripts/_dec045_enrich_result.json`。

| 项目 | 内容 | 证据 |
| --- | --- | --- |
| CN 药 1/2/3/184 | 英文名 + 用法用量/适应症/禁忌/不良反应/贮藏五字段（中文，依据公开说明书博查多源核验） | `scripts/_dec045_text_digest.txt`、`_dec045_storage_digest.txt` |
| CN 药 179 | 英文名 Fufang Xianzhuli Ye | 同上 |
| CN 药 184 | 英文名强制修正为 Recombinant Human Insulin Injection（优泌林R 常规型；可静注为 R 特性，NPH/70-30 不可静注，文本已限定） | 同上 |
| US 药 36 个 | 按 openFDA 标签补全空字段：厂商归一化匹配才采用；顺势疗法药适应症前加「FDA 未评估疗效」英文声明；OTC 无禁忌段时用 Warnings 段并加 `[FDA label Warnings section...]` 前缀；规格仅单一剂量时填 | `scripts/_dec045_openfda_evidence.json` |
| openFDA 证据修正 | drug 6 / 211 首轮证据品牌错配，重查修正（6=Aurobindo 处方标签、211=Net Remedies 原标签） | `scripts/_dec045_openfda_fix.json` |
| RAG 说明书文档 | 4 篇 CN 说明书（阿莫西林胶囊/头孢克肟片/布洛芬缓释胶囊/优泌林R）上传（sourceId=29 药品说明书公开资料，DRUG_LABEL，applicableDrugId，version 2.0）并审核通过 | `scripts/dec045-labels/*.md` |

**写库后全库字段统计（139 药，SQL 实测）**：英文名空 **0**、用法用量空 **0**、适应症空 **0**、禁忌空 **0**；不良反应空 **31**、贮藏空 **27**（OTC 标签无对应段落，证据缺失不编造）；规格空 **18**（多成分/无明确单剂量）。US 药批准文号全库统一 NULL 属既有约定，不硬填。

**RAG 库计数（SQL 实测）**：APPROVED 文档 **116→120**、分段 **1230→1245**、启用来源 **160**。

## 4. 前端小修（BUG-044，P3）

`frontend/src/views/DrugDetailView.vue`：

1. **图片来源标注错配**：原逻辑 `imageUrl.endsWith('.jpg')` 一律标「DailyMed (NLM)」，本轮新增的博查商品图（cn-*.jpg）会被错误标注。改为 `imgSourceNote` computed：URL 含 `/cn-` → 「图片来源：博查检索公开商品图 · 仅供参考」；其他 .jpg → 保持 DailyMed 文案；否则「示意图 · 暂无实拍图片」。
2. **说明书来源提示永不显示**：`api-note` 条件 `labelVersion === 'openFDA'` 与实际存量值 `'openFDA:fetch'` 不匹配，改为 `startsWith('openFDA')`。

## 5. 回归验证（真实执行）

| 项 | 结果 |
| --- | --- |
| RAG 固定测试集 `scripts/evaluate_rag.ps1`（8080 IDE 后端，LOCAL_HASH） | **20/20 PASS**，Recall@5=**1.0**、MRR=**1.0**、准确率=**1.0**，P95=**793ms**、Max=799ms（报告 `docs/ai-assistant/test-data/rag_eval_results.json`，2026-12-05 22:20） |
| 前端单测 `npx vitest run` | **48/48**（9 文件） |
| 前端构建 `npm run build` | 通过（33.8s） |
| 图片静态访问 | 5173 cn-101.jpg / cn-151.jpg 均 HTTP 200 |
| DB 计数核对 | cn 图 27 与本地文件一一对应；jpg 128/svg 10/无图 1；RAG 120/1245/160 |

后端无代码改动，`mvn test` 未重跑（沿用 DEC-043 基线 233/233）。

## 6. 已知限制

1. **11 个药无可靠商品图保留占位/原图**（§2 列表）：厂商错配（134/179/190）、演示组合市场不存在（191/195）、仅保健食品/广告图（148/149）、无候选（111/184/198/211）。
2. 不良反应空 31 / 贮藏空 27：OTC 公开标签无对应段落，按「不编造」原则留空。
3. 规格空 18：多成分或标签无明确单一剂量。
4. 顺势疗法 US 药适应症已加「FDA 未评估疗效」声明，无标准过敏原映射（承接 DEC-044 限制）。
5. 博查商品图为公开网络图片，非平台实拍，前端已固定标注「仅供参考」免责。
6. 未做浏览器人工实测（接口/静态资源/单测/构建层已验证）；未提交 Git、未部署，生产仍 0.8.0 不含本轮数据。

## 7. 文档同步

`docs/ai-assistant/AI_RAG_DESIGN.md`（§4.6/§7/§15 计数更新为 120/1245/160）、`AI_ASSISTANT_HANDOVER.md`（数据规模行）、`AI_GENERAL_KNOWLEDGE_DESIGN.md`（背景计数注明已扩充）；四份管理文档见 DEC-045 条目。
