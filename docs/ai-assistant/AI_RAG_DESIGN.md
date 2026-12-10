# 药物知识混合 RAG 检索系统设计

> 版本：V1.0（2026-12-03）
> 阶段：AI 助手阶段三「药物知识混合 RAG 检索系统」
> 范围：独立 RAG 检索服务；不开发完整 Agent，不部署云服务器
> 关联文档：`AI_RAG_API.md`、`AI_RAG_EVALUATION.md`、`AI_KNOWLEDGE_GRAPH_DESIGN.md`

## 1. 目标与边界

本阶段实现一条可独立调用、可追溯、可评测的药物知识混合检索链路：

```text
用户问题
  → 问题理解与查询改写
  → BM25 关键词检索
  → 向量语义检索
  → RRF 结果融合、去重、来源加权与低质量过滤
  → 知识图谱关联查询
  → 证据整理
  → 结构化检索结果
```

本阶段**不做**：

- 不开发完整单 Agent，不实现工具白名单、会话记忆、SSE 流式回答。
- 不部署云服务器，不引入 Neo4j、独立向量数据库、Redis、Spring AI。
- 不让检索结果或大模型改写规则引擎的风险结论。
- 不把未审核文档、未审核关系当作正式证据。
- 不把模型生成的医学内容自动写入正式知识库。

## 2. 总体架构

```text
┌──────────────────────────── 文档管理 ────────────────────────────┐
│ 上传 TXT/MD/CSV/DOCX/PDF → 解析 → 清洗 → 分段 → 元数据 → 向量化 │
│ 来源校验 → 版本号/上一版本 → PENDING → 人工审核 APPROVED/REJECTED │
└───────────────────────────────┬──────────────────────────────────┘
                                │ ai_rag_document + ai_rag_chunk
┌───────────────────────────────▼──────────────────────────────────┐
│                         检索服务层                                │
│ QueryUnderstanding → EntityRecognizer（药名/商品名/成分/过敏原）  │
│        ├─ Bm25Retriever（中文二元组 + 实体精确加权）              │
│        └─ VectorRetriever（Embedding + 余弦 Top-K）               │
│                    → RrfFusionService（RRF/来源权重/去重/过滤）   │
│                    → RagGraphEnhancer（调用第二阶段图谱查询）      │
│                    → ConflictDetector → Confidence/Evidence       │
└───────────────────────────────┬──────────────────────────────────┘
                                │
                      POST /api/rag/search
```

关键设计原则：

1. **精确名称优先**：药品通用名、商品名、成分名、过敏原名与别名走词典精确匹配和结构化加权；语义相似不能覆盖药名/成分精确匹配。
2. **证据可追溯**：每个检索结果携带文档、来源、版本、审核状态、原始文件哈希；每条图谱关系携带来源与 `reviewStatus`。
3. **未知不补全**：只返回知识库中真实存在且满足可见性要求的关系；没有证据时返回 `insufficientEvidence=true`，不生成“看似合理”的答案。
4. **审核隔离**：普通用户只检索 `APPROVED` 文档与 `APPROVED` 关系；管理员可通过 `includeUnreviewed=true` 查看待审核数据，且返回值明确 `formal=false`。
5. **模型可替换**：Embedding 通过 `EmbeddingProvider` 抽象；生产配置真实中文语义模型，离线无 Key 时明确降级为本地哈希向量，不伪装成语义模型。

## 3. 数据模型

迁移脚本：`deploy/migrations/V003__rag_documents.sql`，只新增表，不修改或删除现有业务数据。

### 3.1 `ai_rag_document`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| document_id | BIGINT UNSIGNED PK | 文档主键 |
| document_title | VARCHAR(200) | 文档名称 |
| source_id | BIGINT UNSIGNED FK | 关联 `knowledge_source`，必须存在且启用 |
| doc_type | VARCHAR(30) | DRUG_LABEL / PHARMACOPOEIA / GUIDELINE / DATABASE_ENTRY / OTHER |
| applicable_drug_id | BIGINT UNSIGNED FK | 主要适用药品，可空 |
| applicable_drug_names | VARCHAR(500) | 适用药品名称，多个以“、”分隔 |
| publish_date / revision_date | DATE | 发布/更新日期；不能核实时留空，不猜测 |
| version | VARCHAR(50) | 文档版本，如 `v1`、`kb-2026.12-v1` |
| review_status | VARCHAR(20) | PENDING / APPROVED / REJECTED |
| review_comment / reviewed_by / reviewed_at | — | 审核意见、审核人、审核时间 |
| original_file_name | VARCHAR(255) | 原始文件名 |
| file_hash | CHAR(64) | 原始文件或原始文本 SHA-256 |
| stored_path / file_size | — | 原始文件落盘路径与字节数 |
| raw_text / clean_text | LONGTEXT | 原始解析文本与清洗后文本 |
| metadata_json | JSON | 元数据快照 |
| previous_document_id | BIGINT UNSIGNED | 同标题同来源的上一版本 |
| record_status | TINYINT | 1 有效 / 0 停用（软删除） |
| created_by / created_at / updated_at | — | 创建人与时间戳 |

### 3.2 `ai_rag_chunk`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| chunk_id | BIGINT UNSIGNED PK | 分段主键 |
| document_id | BIGINT UNSIGNED FK | 所属文档，`ON DELETE CASCADE` |
| chunk_no | INT UNSIGNED | 文档内序号，从 1 开始 |
| content | TEXT | 分段正文 |
| content_hash | CHAR(64) | 正文 SHA-256，用于去重 |
| char_count / token_count | INT UNSIGNED | 字符数与检索词数量 |
| embedding_json | LONGTEXT | 向量 JSON 数组 |
| embedding_model / embedding_version | VARCHAR | 实际生成该向量的模型名称与版本 |
| embedding_dim | INT UNSIGNED | 向量维度 |
| metadata_json | JSON | 分段元数据（药品、来源、版本、序号） |
| record_status | TINYINT | 1 有效 / 0 停用 |

索引：文档审核状态+记录状态、来源、适用药品、文件哈希；分段所属文档、`(embedding_model, embedding_version)`、内容哈希。唯一键 `(document_id, chunk_no)`。

## 4. 文档管理设计

### 4.1 上传与解析

接口：`POST /api/admin/rag/documents`（仅 ADMIN）。

支持格式：

| 格式 | 解析器 | 说明 |
| --- | --- | --- |
| TXT / MD / CSV / TSV / JSON / XML / LOG | `TextDocumentParser` | UTF-8/BOM/UTF-16/GB18030 自动识别 |
| DOCX | `DocxDocumentParser` | Apache POI，段落 + 表格 |
| PDF | `PdfDocumentParser` | Apache PDFBox 3；扫描版/加密 PDF 明确报错，不伪造文本 |

上传必须提供 `sourceId`，且来源在 `knowledge_source` 中存在并启用；不新建来源，来源管理沿用第二阶段。管理端可通过 `GET /api/admin/rag/sources` 查询可用来源，通过 `GET /api/admin/rag/documents` 的 `previousDocumentId` 追溯版本链。

### 4.2 清洗

`TextCleaner`：

- NFKC 标准化、统一换行、移除零宽字符与控制字符。
- 压缩行内空白，删除纯页码行。
- 删除重复出现 3 次以上的短页眉/页脚；保留含“：”“【】”等有意义段落。
- 合并连续空行，去除相邻重复行。
- 清洗后有效内容少于 30 字时拒绝上传。

### 4.3 分段

`DocumentChunker`：

- 默认块大小 450 字，重叠 80 字（可配置）。
- 先按行/段落切分；超长段落按句号、问号、叹号、分号切分；单句仍超长时硬切。
- 相邻块保留尾部重叠，提升跨段语义连续性。
- 合并过短的尾块，避免无意义碎片。

### 4.4 元数据提取

`DocumentMetadataExtractor`：

- 标题：请求参数优先，其次首行（去除 Markdown 标题符），最后文件名。
- 文档类型：请求参数合法时优先；否则按“药典/指南/共识/说明书/数据库”等关键词推断，默认 OTHER。
- 适用药品：优先 `applicableDrugId`；否则从正文前 5000 字识别药品实体；识别到唯一药品时写入 `applicable_drug_id`。
- 发布/修订日期只接受请求参数，不从正文猜测。

### 4.5 版本与审核

- 同一标题+来源再次上传时，`version` 为空则自动递增为 `v2`、`v3`，并记录 `previous_document_id`。
- 上传后一律 `PENDING`，不因管理员身份自动通过。
- 审核通过时检查来源仍启用、分段存在；如果分段向量缺失或模型/版本与当前配置不一致，自动重新向量化后再置为 `APPROVED`。
- 驳回或退回 PENDING 仅改状态，不删除文档。
- 停用为软删除：`record_status=0`，保留原文、来源与审核记录。

### 4.6 种子文档

`RagSeedService` 从第二阶段结构化知识生成 101 篇种子文档（首批 1185 个分段）。截至 2026-12-05，经通用知识扩充（DEC-044）与药品说明书补充（DEC-045）后，全库共 **120 篇 APPROVED 文档 / 1245 个分段 / 160 个启用来源**：

- 只使用 `drug` 的说明书字段、`drug_source.verified_status=VERIFIED` 的来源、`drug_ingredient` 与 `ingredient_allergen.review_status=APPROVED` 的关系。
- **不是模型生成内容**：文本由固定模板确定性拼接，审核意见明确记录“由已核验药品说明书结构化字段确定性汇编”。
- 成分只列出与药品名称一致的知识库成分，避免把错误的成分映射写入正式文档；例如“氨苄西林胶囊”不会因为错误关联而写入“阿莫西林”。
- 无已核验来源、内容不足 40 字或无法生成分段的药品跳过（本次跳过 38 种）。
- 种子文档审核状态继承来源核验结果，写入 `review_status=APPROVED`；来源未核验的药品不会生成正式文档。

## 5. 问题理解与实体链接

`QueryUnderstandingService`：

1. NFKC 标准化、压缩空白、去掉“请问/帮我查一下”等口语前缀与“吗/呢”等尾缀。
2. 领域同义词扩展（只用于召回，不作为证据）：
   - 消炎药 → 抗生素、抗菌药物
   - 退烧药 → 解热镇痛、布洛芬、对乙酰氨基酚
   - 拉肚子 → 腹泻、蒙脱石
   - 胃不舒服 → 胃、抑酸、胃黏膜、多潘立酮、铝碳酸镁
   - 头孢 → 头孢菌素类、头孢克肟、头孢拉定、头孢氨苄
   - 青霉素 → 青霉素类、阿莫西林
   - β-内酰胺/β内酰胺 → 青霉素类、头孢菌素类、交叉反应
3. 对扩展后的查询再次做实体识别，使“退烧药→布洛芬”等扩展召回也受药名/成分精确实体约束。

`EntityRecognizer` + `KnowledgeDictionary`：

- 词典来自启用的药品（通用名、商品名、全名、英文名、别名）、成分（标准名、英文名、别名）、过敏原（标准名、别名）、药物类别。
- 名称匹配使用 NFKC + 去标点小写紧凑形式；长名称优先，同类型重叠匹配只保留最长。
- 支持剂型后缀剥离：“阿莫西林”可匹配“阿莫西林胶囊”。
- 支持过敏原类别后缀：“青霉素”可匹配“青霉素类”。
- 不进行拼音模糊匹配或模型猜测，未收录名称不会被硬猜成某个药品。

## 6. BM25 关键词检索

实现：`ChineseTokenizer` + `Bm25Index` + `Bm25Retriever`。

- 中文按连续汉字二元组（bigram）+ 完整短语（≤10 字）切分；ASCII 按单词/数字切分。
- BM25 参数默认 `k1=1.2`、`b=0.75`，可配置。
- 索引由 `APPROVED` 与 `PENDING` 分段构建；普通用户查询时过滤器只保留 `APPROVED`，管理员 `includeUnreviewed=true` 时才可见待审核文档。
- 结构化加权：
  - 药品实体命中 `applicable_drug_id`：+6.0；命中标题/适用药品名：按精确命中处理。
  - 成分名命中：+2.5；过敏原名命中：+2.0；类别名命中：+1.2。
  - 标题与适用药品名在索引中重复加权，提升药名精确匹配。
- 返回字段包含 `bm25Score`、命中实体、摘要片段。

## 7. 向量检索与 Embedding 模型选择

### 7.1 模型评估与选择

| 候选模型 | 中文药学适配 | 维度/上下文 | 部署成本 | 结论 |
| --- | --- | --- | --- | --- |
| BAAI/bge-m3 | 强；中英混排、长文本、检索任务表现好 | 1024 / 8192 | 开源可自部署，也可用 OpenAI 兼容服务 | **推荐生产使用** |
| text2vec-large-chinese | 中文通用语义较好 | 1024 / 512 | 开源，长说明书需切分 | 备选 |
| m3e-base | 中文语义可用 | 768 / 512 | 轻量 | 备选，药学专有名词弱于 BGE-M3 |
| OpenAI text-embedding-3-large | 多语言强 | 3072 / 8191 | 按量付费，数据出境与合规需评估 | 不推荐作为默认 |
| local-hash-ngram-v1 | **仅词面哈希，不是语义模型** | 512 / — | 零依赖、离线 | 仅无 Key 时兜底，已明确标注 |

选择 **BAAI/bge-m3（版本标记 2024-01，1024 维）** 作为生产推荐模型，通过 OpenAI 兼容 `/embeddings` 接口调用。选择理由：中文/英文混合药品说明书多、专业术语多、文档段落长；BGE-M3 在中文检索与长文本上更稳，开源可私有化，避免把药品知识发送到不可控服务。

> 阶段七验收时未配置 Embedding API Key（`AI_EMBEDDING_API_KEY` 为空），实际运行与评测使用 `local-hash-ngram-v1` 1.0.0（512 维）兜底（历史口径，仅词面相似，非语义模型）。**2026-12-07 DEC-061 已接入 SiliconFlow BAAI/bge-m3（1024 维，REMOTE）**：生产与本地均启用，1245 分段全量重嵌入，阈值 0.46+库外药名守卫，重评测 v1 **20/20**、v2 **59/60**（见 `docs/testing/regression-2026-12-07-semantic-b2-deploy.md`）。无 Key 环境仍自动降级本地哈希；文档与接口均如实返回模型名称、版本与 `embeddingProvider`，不冒充语义模型；模型切换后必须重新评测。

### 7.2 向量化与存储

- `EmbeddingService` 统一封装远程模型与本地兜底；批量大小默认 16，超时 8 秒。
- 每个分段保存 `embedding_json`、`embedding_model`、`embedding_version`、`embedding_dim`。
- 向量存储在 MySQL `ai_rag_chunk.embedding_json`，不引入独立向量库；当前 1245 个分段规模下（2026-12-05），Java 内存余弦计算足够。
- `VectorRetriever` 只比较与查询向量相同模型/版本的分段；模型切换后通过 `POST /api/admin/rag/reindex` 重建，避免新旧向量混用。
- Top-K 召回后返回文档、分段、来源与审核状态。

### 7.3 相似度阈值

不使用固定余弦 0.5。默认：

- 本地哈希向量：0.10。
- 远程语义模型：**0.46**（2026-12-07 DEC-061 实测选定；初始设计值 0.30）。
- 可通过请求 `minVectorScore` 或环境变量 `RAG_VECTOR_MIN_SCORE` 覆盖。

阈值来源见 `AI_RAG_EVALUATION.md`：在 20 条测试集上扫描 0.00/0.05/0.10/0.15/0.20/0.30/0.50；0.10 与 0.15 准确率均为 1.0，0.20 起丢失“奥美拉唑+氯吡格雷”联用查询中的氯吡格雷文档。因此本地兜底选 0.10，保留召回安全边际；远程语义模型建议从 0.30 起步并在阶段七重新评测。

2026-12-07 DEC-061 语义接入后实测：0.30 首轮 v1 17/20、v2 51/60（仅会话记录未存档）；扫描 0.40/0.45/0.50/0.55/0.60（v1 18–19/20、v2 52–56/60，0.60 误伤 Q14），纯阈值无法消除库外药名的 BM25 子串误召回，最终选 **0.46 + DrugEntityGuard 实体守卫**（v1 20/20、v2 59/60）。0.46 为 120 文档库经验值，扩库需重扫。

## 8. 混合检索与融合

实现：`RrfFusionService`。

- RRF 公式：`score = Σ weight_i / (k + rank_i)`，默认 `k=60`，BM25 权重 1.2，向量权重 1.0。
- 来源权重：
  - 监管说明书 / 官方数据库：1.0
  - 公开数据库：0.85
  - 其他/未知：0.80
- 精确实体命中（药名/成分/过敏原出现在标题、适用药品或命中 `applicable_drug_id`）乘以 1.5。
- 去重：
  1. 相同 `content_hash` 只保留最高分。
  2. 相同 `document_id` 只保留最高分分段。
  3. 相同文档标题只保留最高分文档，避免同名不同记录的重复展示。
- 低质量过滤：
  - 融合分低于最高分 20% 且无精确实体命中，丢弃。
  - 无任何实体命中且 BM25 < 8、向量 < 0.35，丢弃。
  - 查询已识别出实体时，完全不含这些实体的文档不得仅凭通用词入选。
- Top-K：请求 `topK` 1–20，默认 5；候选池为 `max(topK×5, 20)`，上限 60。
- 证据排序：正式证据优先，其次文档/来源 ID，最多返回 60 条。

## 9. 知识图谱增强

`RagGraphEnhancer` 调用第二阶段 `KnowledgeQueryService`：

- 药品实体 → `listDrugRelations(drugId, includeUnreviewed)`：药品 → 成分 → 过敏原。
- 成分实体 → `listIngredientRelations(ingredientId, includeUnreviewed)`。
- 过敏原实体 → `listAllergenRelations(allergenId, includeUnreviewed)`。
- 关系按 `relationId` 去重，返回 `path`（药品 → 成分 → 过敏原）、`matchType`、`riskLevel`、`matchBasis`、`reviewStatus`、`formal` 与来源。
- 默认仅 APPROVED；管理员查看未审核关系时 `formal=false`，不会把 PENDING 自动补全为确定关系。
- 关系没有来源时 `source=null`，不伪造来源。

## 10. 统一返回结构

`POST /api/rag/search` 返回：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| query | string | 原始问题 |
| rewrittenQuery | string | 改写后的问题（含同义词/规范名扩展） |
| documents | DocumentHit[] | 检索文档与分段 |
| entities | EntityItem[] | 识别出的药品/成分/过敏原/类别 |
| relations | RelationItem[] | 图谱关系路径与来源 |
| evidence | EvidenceItem[] | 文档与关系证据去重后的来源 |
| confidence | Confidence | 检索质量、模型、阈值、矛盾提示 |
| insufficientEvidence | boolean | 是否证据不足 |

字段级类型与示例见 `AI_RAG_API.md`。

`insufficientEvidence=true` 的判定：

1. 没有已审核文档，且没有正式图谱关系；或
2. 没有正式关系、实体覆盖率为 0，且最高相关度低于中等阈值。

此时必须明确返回“未检索到足够已审核证据”，不得输出确定结论。

## 11. 配置项

| 配置 | 默认值 | 说明 |
| --- | --- | --- |
| app.rag.default-top-k | 5 | 默认 Top-K |
| app.rag.max-top-k | 20 | 请求上限 |
| app.rag.chunk-size / chunk-overlap | 450 / 80 | 分段参数 |
| app.rag.bm25.k1 / b | 1.2 / 0.75 | BM25 参数 |
| app.rag.fusion.bm25-weight / vector-weight | 1.2 / 1.0 | RRF 权重 |
| app.rag.fusion.rrf-k | 60 | RRF 平滑常数 |
| app.rag.fusion.min-relative-score | 0.20 | 低质量相对阈值 |
| app.rag.fusion.high-threshold / medium-threshold | 0.55 / 0.30 | 置信度阈值 |
| app.rag.embedding.base-url | https://api.openai.com/v1 | OpenAI 兼容服务 |
| app.rag.embedding.api-key | 空 | 为空时本地哈希兜底 |
| app.rag.embedding.model / version | BAAI/bge-m3 / 2024-01 | 生产推荐模型与版本 |
| app.rag.embedding.dimension | 1024 | 远程模型维度 |
| app.rag.embedding.min-score | -1 | 小于 0 时按本地 0.10/远程 0.30 自动选择 |
| app.rag.upload-dir | data/rag/uploads | 原始文件存储目录 |

环境变量示例：`AI_EMBEDDING_API_KEY`、`AI_EMBEDDING_BASE_URL`、`AI_EMBEDDING_MODEL`、`AI_EMBEDDING_VERSION`、`RAG_VECTOR_MIN_SCORE`。

## 12. 权限与安全

- `/api/rag/**`：需要登录；普通用户只能检索 APPROVED 文档与 APPROVED 关系。
- `/api/admin/rag/**`：需要 ADMIN；上传、审核、停用、种子、重建均受保护。
- `includeUnreviewed=true` 仅 ADMIN，普通用户返回 403。
- 文档必须关联已存在且启用的 `knowledge_source`。
- 原始文件按 SHA-256 记录；上传文件保存在服务端目录，不对外暴露静态下载。
- 返回内容不包含用户档案、手机号、姓名等个人信息；RAG 层不读取用户过敏档案。
- 不把检索结果直接写入筛查记录；是否进入 Agent/规则引擎由后续阶段决定。

## 13. 代码模块

| 模块 | 路径 |
| --- | --- |
| 实体与 Mapper | `backend/src/main/java/com/hnucm/allergy/rag/RagDocument.java`、`RagChunk.java`、`com.hnucm.allergy.mapper.Rag*Mapper` |
| 文档管理 | `rag/document/`：`DocumentParseService`、`TextCleaner`、`DocumentChunker`、`DocumentMetadataExtractor`、`RagDocumentService`、`RagSeedService` |
| 查询理解 | `rag/query/`：`KnowledgeDictionary`、`EntityRecognizer`、`QueryUnderstandingService`、`RagGraphEnhancer`、`ConflictDetector` |
| 检索与融合 | `rag/retrieval/`：`ChineseTokenizer`、`Bm25Index`、`Bm25Retriever`、`VectorRetriever`、`RrfFusionService` |
| Embedding | `rag/embedding/`：`EmbeddingProvider`、`LocalHashEmbeddingProvider`、`OpenAiCompatibleEmbeddingProvider`、`EmbeddingService` |
| API | `RagSearchController`、`RagAdminController`、`RagSearchService`、`RagStatusService` |
| 迁移 | `deploy/migrations/V003__rag_documents.sql` |
| 测试 | `backend/src/test/java/com/hnucm/allergy/rag/`、`scripts/evaluate_rag.ps1`、`docs/ai-assistant/test-data/rag_testset.json` |

## 14. 阶段验收对照

| 验收要求 | 实现与证据 |
| --- | --- |
| 可独立调用的 RAG 测试接口 | `POST /api/rag/search`、`GET /api/rag/status`；真实接口评测 20/20 |
| 返回真实知识库结果、原始来源与审核状态 | `documents[].sourceName/sourceUrl/reviewStatus/formal`、`evidence[]` |
| 证据不足明确返回 | 无关问题、不存在药品均返回 `insufficientEvidence=true` 且无文档 |
| 不自动编造 | 无证据时不生成答案；图谱只返回已存在关系；未审核关系 `formal=false` |
| 文档管理 | 上传、解析、清洗、分段、元数据、来源、版本、审核、停用全部实现 |
| BM25 | 中文二元组 + 实体精确加权 |
| 向量检索 | OpenAI 兼容 Embedding 抽象 + 本地兜底；记录模型/版本；余弦 Top-K |
| 混合检索 | RRF + 来源权重 + 去重 + 低质量过滤 + Top-K 配置 |
| 知识图谱增强 | 调用第二阶段查询服务，返回路径、来源、审核状态 |
| 测试 | 20 条领域测试集，Recall@5=1.0、MRR=1.0、准确率=1.0、P95=128ms（详见评测报告） |

## 15. 已知限制（2026-12-10 DEC-069 更新）

1. ~~实际评测仍使用本地哈希向量~~：**2026-12-07 DEC-061 已接入 SiliconFlow BAAI/bge-m3（1024 维 REMOTE）**，
   生产+本地启用，1245 分段全量重嵌入（生产 reindex 61,973ms），阈值 0.46+库外药名守卫；重评测 v1 **20/20**（P95=1805ms）、
   v2 **59/60**（P95=2650ms），见 `docs/testing/regression-2026-12-07-semantic-b2-deploy.md`。无 Key 环境仍降级本地哈希并如实标注；
   reindex 路径已改 strict+重试（BUG-060 修复），查询路径持续失败仍降级哈希保可用。
2. ~~测试集仅 20 条~~：已新增 **60 条独立金标 v2**（`test-data/rag_testset_v2.json`，9 类别，先标注后冻结）。
   2026-12-06 哈希基线 v1 20/20、v2 **55/60**（Recall@5=0.96、MRR=0.8807），5 失败登记 BUG-045/046。
   **2026-12-07 DEC-061 语义重测 v2 59/60**：V2-21（单字「虾」）与 V2-51/52/53/54（库外药名）已修复
   （BUG-045 已修复、BUG-046 部分解决）；唯一失败 **V2-23**＝库内无桃子 OAS/花粉-食物交叉专题（知识缺口非检索缺陷），
   留 E1 知识扩充；金标不为通过率改标注，单字守卫不放松。
   **2026-12-10 DEC-069 再扩充 v3 70 条（含对抗 30，三集合计 150 条）+ NDCG + 九组通道消融**：混合通道 v3 **61/70**（MRR 0.9328、NDCG@5 0.9392）；
   BUG-045 复证降级**部分解决**（Guard 27 词缀表缺「洛韦/氮平/硫平/曲林/西汀」等，5 条库外误召回 V3-44..48），
   剂型陷阱新登记 **BUG-061**（V3-56/58/59），V3-54 奶茶口语仍属 BUG-046；详见 `AI_RAG_EVALUATION_V3.md`。
3. ~~首查承担索引重建~~：BM25 **启动预热已实现**（ApplicationReadyEvent 异步构建 + 原子替换，RAG_WARMUP_ENABLED 可关）。
   2026-12-06 实测 v1 P95 **793→286ms**、v2 P95=156ms（1245 分段）。文档变更后仍整库重建（单文档增量为后续工作）；
   独立索引服务在当前规模仍属过度设计，暂缓。
4. 冲突检测覆盖“同一药品+同一过敏原”相反表述，2026-12-06 起提示附**来源权威分级**（监管来源/官方数据库/公开资料/人工整理）
   与发布/修订日期、版本；同药多 DRUG_LABEL 版本差异仅在检出冲突时追加提示。**仍提示而非裁决**；
   剂量/规格/禁忌人群维度未覆盖（多规格合法差异误报风险，需先设计保守规则）。
5. 扫描版 PDF：已实现外部 OCR 命令分支（`RAG_OCR_ENABLED` 默认 **false**，每页<50 字符触发，`RAG_OCR_COMMAND` 含 {file}，
   超时强杀；产物 metadataJson 标 ocr=true，**人工审核不放松**）+ `scripts/ocr_pdf.py`（PaddleOCR）。
   真实引擎待 Python 3.10–3.12 环境验证（本机 3.15 无 paddle wheel）；默认关闭时扫描件仍明确报错。
6. ~~未做并发压测~~：2026-12-06 k6 v2.4.0 开发机实测（1→5→20 VU，SSE 1→3→5，3m20.7s）：
   checks 3826/3826、失败请求 0/1940、drug p95=16ms、rag p95=119ms、SSE p95=3.37s 零错误、RSS 峰值 913MB、MySQL 连接稳定 11
   （`test-data/loadtest/`）。**开发机短程口径，不代表生产 1.8GB 共享服务器容量**；~~未做小时级浸泡，HikariCP 内部指标未采集~~
   （DEC-067 已补：100 VU 23539 请求 0 失败、60min 浸泡 overallPass=true、Hikari 峰 3/10；BUG-021 已于 DEC-069 全部收口）。
7. **语义接入后的新限制（2026-12-07 DEC-061）**：口语变体排序不稳定（「吃完虾嗓子痒」Top5 全药品说明书，留 rerank/金标 v3）；
   远程嵌入延迟高于哈希（v1 P95=1805ms、v2 P95=2650ms vs 哈希 286ms，含 SiliconFlow 网络往返与偶发重试；
   DEC-067 LRU 缓存后热态 v1 both P95=435ms，1805ms 为冷态口径）；
   查询路径远程持续失败仍降级哈希（BM25 仍工作，可用性优先）；阈值 0.46 为 120 文档库经验值，扩库需重扫；
   B2 守卫对无识别实体的口语药类问句可能过拒（保守取舍）。
