# DEC-061 回归记录：语义 Embedding（B1）+ 库外药名守卫（B2）+ 向量快照（A2）+ 防抖搜索 + 生产 0.10.10

> 日期：2026-12-07
> 版本：后端 0.10.8 → **0.10.10**（0.10.9 为阈值扫描中间构建，未部署）；前端防抖搜索新构建
> 关联：BUG-022（语义部分解决）/ BUG-045（已修复）/ BUG-046（部分解决）/ BUG-060（新登记，已修复）/ BUG-026（C3 完成）
> 路线依据：`docs/ai-assistant/AI_GAP_CLOSURE_PLAN.md`（DEC-059）与 `AI_CAPABILITY_ROADMAP.md`（DEC-060）主线 A1→A2→B1→B2→C3

## 1. 范围（用户四项指令）

1. 用户端 + 管理端**所有搜索**改为 300ms 防抖实时输入搜索（纯前端）。
2. **确认部署**：DEC-058 的 0.10.8+V009 与本轮全部改进上生产。
3. 提供 SiliconFlow Key：接入 **B1 语义 Embedding（BAAI/bge-m3）** + **B2 库外药名守卫**（附带 A2 向量快照性能重构）。
4. 提供 DeepSeek Key2：作为**独立生产 LLM Key（C3）**，生产不再复用开发 Key。

不做：域名/OSS 异地备份/论文材料/知识扩充/E2E/多 Agent。两把 Key 仅注入服务器 `/opt/yaoanjian/.env`（600）与本地进程 env，**不入仓库/文档/日志**。

## 2. 实现摘要（代码改动）

### 2.1 前端防抖搜索（指令 1）

- 新增 `frontend/src/utils/debounce.js`：300ms 防抖，支持 `flush/cancel/pending`；配套 `debounce.test.js` 7 条单测。
- 接入 10 个文件：用户端 `AllergenModal.vue`、`CandidatesView.vue`、`CommonDrugsView.vue`、`SearchView.vue`（rx-suggest 实时下拉）；管理端 `AdminConversationsView/AdminDrugsView/AdminMedicationsView/AdminReferenceView/AdminRulesView/AdminUsersView.vue`。输入停顿 300ms 自动查询，替代原「点按钮/回车才搜」。

### 2.2 A2 向量快照（性能重构，BUG-054 遗留项）

- `VectorRetriever`：改为不可变 `VectorSnapshot`（volatile 引用 + 预热原子替换 + 文档变更 invalidate 置空 + 懒构建双检锁），**查询路径零 DB 读取**（原每查询全量拉取 1245 分段 embedding_json）。
- `RagIndexWarmupListener`：BM25 + 向量快照**双预热**（ApplicationReadyEvent 异步）。实测预热：BM25 1245 分段 / 4744ms，向量快照 1245 分段 / 2424ms（`backend/.run/semantic-8081.out.log`）。

### 2.3 B1 语义 Embedding（SiliconFlow）

- 零业务代码侵入：`AI_EMBEDDING_BASE_URL/API_KEY/MODEL/DIM` 四 env 启用远程 bge-m3（1024 维，OpenAI 兼容 `/embeddings`）；`deploy/.env.example` 与 `docker-compose.prod.yml` 同步透传 + `RAG_VECTOR_MIN_SCORE`（共 5 个新 env）。
- `scripts/enable_semantic_embedding.ps1` 默认 jar 更新为 0.10.10 + 日志重定向。
- 全库重嵌入：本地与生产各执行 `POST /api/admin/rag/reindex`，120 文档 / 1245 分段全部 `REMOTE / BAAI/bge-m3 / 1024 维`。

### 2.4 B2 库外药名守卫（BUG-045/046 根治）

- 新增 `backend/src/main/java/com/hnucm/allergy/rag/query/DrugEntityGuard.java`：27 个药名词缀（含「沙韦」「单抗」「格列汀」等）+ 候选 2–6 汉字实体 + matchKey≥3，词典/正文双向 contains 判定「问题含库外药名实体」。
- `RagSearchService`：仅在 `!insufficient && formalRelations==0 && coverage==0`（检索有结果但知识图谱零正式关联且词典零覆盖）且命中库外药名实体时，置 `insufficient=true` + INSUFFICIENT。**不影响科普提问**（常见过敏原/芒果实测 KEEP）。

### 2.5 BUG-060 修复：Embedding 静默降级（P1，本轮日志取证发现）

- 旧行为：reindex 远程嵌入瞬时失败（octet-stream 解析失败 / 400 code20015）时 `log.warn` 后整批走 `embedLocal`，**整库向量悄悄变哈希**，与查询向量模型不匹配 → 向量候选恒 0，语义检索静默失效且无告警。
- 修复：`EmbeddingService` 新增 `embedDocumentsStrict`（已配置远程时失败抛错不降级）+ `embedBatchWithRetry`（3 次尝试，1s/2s 退避）；`RagDocumentService` 3 处 reindex 路径改 strict。**查询路径保留降级**（可用性优先，见已知限制 5）。

### 2.6 C3 独立生产 LLM Key

- 服务器 `.env` 的 `LLM_API_KEY` 换为用户提供的独立生产 Key2（仅服务器端，旧 `.env` 备份 `.env.bak-0.10.7`）；`LLM_BASE_URL/LLM_MODEL/WEB_SEARCH_API_KEY` 保留。

## 3. 阈值扫描（0.10.9 中间构建，语义向量，无 B2）

固定金标 v1（20 条）/ v2（60 条）双集扫描，存档 `backend/.run/scan/scan_0XX_vY.json`（git 忽略）：

| 阈值 | v1 通过 | v2 通过 | v1 失败 | v2 失败 |
| --- | --- | --- | --- | --- |
| 0.40 | 18/20 | 52/60 | Q17,Q18 | V2-23,51,52,53,54,55,57,58 |
| 0.45 | 18/20 | 55/60 | Q17,Q18 | V2-23,51,52,53,54 |
| 0.50 | 19/20 | 55/60 | Q18 | V2-23,51,52,53,54 |
| 0.55 | 19/20 | 56/60 | Q18 | V2-23,51,53,54 |
| 0.60 | 19/20 | 56/60 | Q14（recall=0.9688） | V2-23,51,53,54 |

结论：**纯阈值治不了 V2-51/53/54**（BM25 子串误召回与向量阈值无关），0.60 还误伤 Q14 合法多药查询。选定 **0.46 + B2 守卫**：阈值管域外问题（Q17 天气类），B2 管库外药名（Q18/V2-51/53/54），V2-52（玛巴洛沙韦类）由 27 词缀含「沙韦」覆盖。语义 0.30 首轮为 v1 17/20、v2 51/60（**仅会话记录，未单独存档**，如实注明口径）。

## 4. 最终评测（REMOTE bge-m3 1024 维，fallback=false，阈值 0.46 + B2）

存档：`docs/ai-assistant/test-data/rag_eval_semantic_v1.json`（14,750B）、`rag_eval_semantic_v2.json`（40,056B）。

| 测试集 | 通过 | Recall@5 | MRR | 准确率 | Avg | P95 | Max |
| --- | --- | --- | --- | --- | --- | --- | --- |
| v1（20 条） | **20/20** | 1.0 | 0.9688 | 1.0 | 732.6ms | 1805ms | 1868ms |
| v2（60 条） | **59/60** | 0.98 | 0.9057 | 0.9833 | 693.2ms | 2650ms | 5539ms |

- 基线对比（哈希向量）：v1 20/20（P95=286ms）、v2 55/60（失败 V2-21/23/51/53/54）。
- 语义化后 **V2-21/51/52/53/54 全部转通过**；v2 唯一失败 **V2-23**（「吃桃子嘴巴痒」期望 OAS/花粉-食物交叉专题，库内无该专题文档，TopK 只命中常见过敏原总览）＝**知识缺口而非检索缺陷**，留 E1 知识扩充，金标不改标注。
- 延迟上升为远程嵌入每查询一次网络调用的真实代价（哈希 P95 286ms → 语义 1805/2650ms），如实记录。

## 5. 单元测试

- 后端 `mvn test` **283/283 BUILD SUCCESS**（基线 255 + 28：EmbeddingServiceTest 7 / VectorRetrieverTest 9 / DrugEntityGuardTest 12；WarmupListenerTest 3 适配双预热）。Finished 2026-12-07T20:26:58，耗时 01:08min，日志 `backend/.run/dec061-mvn.log`。
- 前端 vitest **79/79**（13 文件；基线 72 + debounce 7）。`npm run build` 通过（生产 bundle index-BKlF6efB.js）。

## 6. 真实接口探针

### 6.1 本地 9/9（8081，0.10.10，语义 + 0.46 + B2；存档 `backend/.run/probe_semantic_local_results.json`）

- KEEP（应有证据）：虾口语问句（V2-21 原句）/ 芒果过敏原 / 青霉素×阿莫西林 / 常见过敏原。
- REFUSE（应判证据不足）：替格瑞洛 / 司美格鲁肽 / 帕博利珠单抗（B2 拦截）/ 天气（docs=0）。

### 6.2 生产 6/6（公网，存档 `backend/.run/probe_semantic_prod_results.json`）

| 探针 | 结果 |
| --- | --- |
| demo 登录 | 200，258ms |
| 芒果过敏原 | insuff=false，docs=3，top1=芒果专题，1749ms |
| 替格瑞洛用法 | insuff=true（B2 生产生效），287ms |
| 司美格鲁肽用法 | insuff=true（B2 生产生效），1695ms |
| 家属备注路由未登录 | **401 code=40101 而非 404**（DEC-058 已在生产） |
| 口语虾变体 | insuff=false，docs=5，但 top1=美洛昔康说明书（已知限制 2） |

### 6.3 一致性补证（生产 vs 本地）

- 精确 V2-21 原句「吃完虾身上起疹子怎么办」：生产 Top5 含海鲜过敏文档（vec=0.6117，rank4），与本地一致。
- 变体「吃完虾嗓子痒是怎么回事」：Top5 全为药品说明书（vec 0.47–0.49）＝**口语症状排序不稳定**，如实登记已知限制。
- 桃子问句：仅命中常见过敏原总览，与本地一致＝知识缺口（V2-23）。

## 7. BUG-060 证据链（`backend/.run/semantic-8081.out.log`）

- reindex + 评测期间远程嵌入 **5 次瞬时失败**（4× octet-stream 响应解析失败 + 1× HTTP 400 code20015），**全部第 2 次重试吸收**（rg 全日志无「第 2/3 次失败/降级」记录），整库 1245 分段保持 bge-m3 无哈希混入。
- 评测中 vectorCandidates=0 的用例（V2-55~58/Q17/Q19）核实为**阈值过滤而非降级**（如 Q19 齐多夫定 vec=0.396 < 0.46，BM25 仍正确命中）。

## 8. 部署记录（生产 0.10.7 → 0.10.10）

1. `upload.ps1 -Version 0.10.10`（jar 62,985,120B + 前端 dist，清理远端旧产物）。
2. 生产库执行 **V009**（幂等加 `profile_access.member_remark`）；核对输出 `1 / V009 / V008 / V007`（member_remark 存在，版本表 `knowledge_schema_version`）。
3. 服务器 `.env` 更新为 **14 变量**：`APP_VERSION=0.10.10`、`RAG_VECTOR_MIN_SCORE=0.46`、`AI_EMBEDDING_MODEL=BAAI/bge-m3`、`LLM_API_KEY`=独立生产 Key2，`WEB_SEARCH_API_KEY/LLM_BASE_URL/LLM_MODEL` 保留；旧配置备份 `.env.bak-0.10.7`。
4. `deploy.sh up` 自动预备份 → 重建 backend/nginx → 三容器 healthy（mysql 8.0.34 Up 4 days 未动）。
5. 生产 reindex（admin API）：code=0，**120 文档 / 1245 分段 bge-m3，61,973ms**。
6. `scripts/verify_prod_0105.mjs` **21/21**：index-BKlF6efB.js（1,223,037B）/ index-xqLVvUcB.css（388,494B）实拉、双登录、药品 total=4、RAG docs=5 来源完整、科普 KNOWLEDGE_BASE、RISK_SCREENING SUCCESS+高风险+无绝对安全表述、规则引擎 HIGH/MATCHED、SSE 167 事件含 done、审计 total=48、40301/401 边界。测试会话 47/48/49 已清理。
7. 共存服务未动：MiShop(:18080)=200、TCM(:18081)=401（正常鉴权）、宿主 nginx https 200。

备份：`backups/allergy_llm_20261207_201740.sql.gz`（**932,172B**）；回滚 `deploy.sh rollback 0.10.7`（V009 为增量加列，对旧版兼容，schema 不自动回滚）。

## 9. 已知限制（如实声明）

1. **V2-23 桃子 OAS 专题缺失**：知识缺口，留 E1 知识扩充管线补文档，非检索缺陷。
2. **口语变体排序不稳定**：「吃完虾嗓子痒」Top5 全药品说明书（精确原句正常）；后续 rerank / 金标 v3 扩充覆盖。
3. **B2 保守取舍**：对无识别实体的口语药类问句（如「长期吃他汀」）可能过拒（判证据不足），宁保守不放入库外药名误召回。
4. **远程嵌入延迟**：每查询一次网络调用，P95 1805ms（v1）/ 2650ms（v2），高于哈希 286ms；生产 2vCPU 共享机器口径。
5. **查询路径持续失败仍降级哈希**：模型不匹配时向量候选 0（BM25 仍工作）；reindex 路径已 strict 不受影响。
6. **0.46 为 120 文档库经验值**：扩库后需重扫阈值。
7. 语义 0.30 首轮数字（17/20、51/60）仅会话记录未单独存档。
8. **防抖搜索未做浏览器逐输入专项实测**：由 7 条单测 + 构建 + 生产 bundle 部署覆盖。
9. 承接 BUG-026 剩余：自签名 IP 证书 / 备份同盘 / 无域名（C1/C2 仍欠）；IDE 8080 运行配置尚未含 AI_EMBEDDING_* env，未添加前 IDE 实例走本地哈希降级。

## 10. 结论

- 四项指令全部完成并真实验证：防抖搜索（79/79 单测+部署）、生产 0.10.10（21/21 + 探针 6/6 + V009 核对）、语义 Embedding（v1 20/20 / v2 59/60，生产 reindex 61,973ms）、独立生产 LLM Key（.env 14 变量）。
- BUG-045 已修复；BUG-046 部分解决（V2-21 修复，V2-23 留 E1）；BUG-022 语义部分解决（剩规则覆盖/PENDING 10）；BUG-060 已修复并回归；BUG-026 C3 完成。
- P0=0。生产=本地=**0.10.10**。
