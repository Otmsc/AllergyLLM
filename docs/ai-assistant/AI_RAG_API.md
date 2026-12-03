# 药物知识混合 RAG 检索接口文档

> 版本：V1.0（2026-12-03）
> 服务：Spring Boot 3.2.5，默认 `http://127.0.0.1:8080`
> 鉴权：JWT Bearer Token；`/api/rag/**` 需登录，`/api/admin/rag/**` 需 ADMIN
> 统一响应：`{ "code": 0, "message": "ok", "data": ... }`

## 1. 通用约定

### 1.1 请求头

```http
Authorization: Bearer <JWT>
Content-Type: application/json
```

上传文档使用 `multipart/form-data`，不要手动设置 `Content-Type` 边界。

### 1.2 统一错误码

| code | HTTP | 含义 |
| --- | --- | --- |
| 40001 | 400 | 参数不合法（问题为空、topK 越界、日期格式错误等） |
| 40101 | 401 | 未登录或令牌失效 |
| 40301 | 403 | 无权访问（普通用户使用 `includeUnreviewed=true`，或访问管理端） |
| 40401 | 404 | 文档/药品/来源不存在 |
| 40901 | 409 | 数据冲突（如审核通过时没有可用分段） |
| 50001 | 500 | 系统内部错误 |

错误响应示例：

```json
{ "code": 40001, "message": "query 不能为空", "data": null }
```

## 2. 混合检索

### 2.1 `POST /api/rag/search`

执行“问题理解 → 改写 → BM25 → 向量 → RRF 融合 → 图谱增强 → 证据整理”，返回结构化检索结果。

#### 请求体

| 字段 | 类型 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| query | string | 是 | — | 原始问题，1–500 字符 |
| topK | integer | 否 | 5 | 返回文档数，1–20 |
| docType | string | 否 | — | 过滤文档类型：DRUG_LABEL / PHARMACOPOEIA / GUIDELINE / DATABASE_ENTRY / OTHER |
| drugId | long | 否 | — | 只检索该适用药品的文档 |
| includeUnreviewed | boolean | 否 | false | 是否包含 PENDING 文档与关系；仅 ADMIN，普通用户传 true 返回 403 |
| minVectorScore | number | 否 | 自动 | 覆盖向量相似度阈值；不传时本地哈希 0.10、远程语义模型 0.30 |

```json
{
  "query": "青霉素过敏的人能吃阿莫仙吗",
  "topK": 5
}
```

#### 响应 `data`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| query | string | 原始问题 |
| rewrittenQuery | string | 改写后的问题，可能追加规范名/别名/同义词 |
| documents | DocumentHit[] | 检索命中的文档（每个文档保留最高分分段） |
| entities | EntityItem[] | 识别出的实体 |
| relations | RelationItem[] | 知识图谱关系路径 |
| evidence | EvidenceItem[] | 去重后的证据来源 |
| confidence | Confidence | 检索质量、模型与阈值信息 |
| insufficientEvidence | boolean | 是否证据不足；true 时不得据此判断安全 |

#### `DocumentHit`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| documentId | long | 文档 ID |
| chunkId | long | 命中的分段 ID |
| chunkNo | integer | 分段序号 |
| title | string | 文档名称 |
| docType | string | 文档类型 |
| applicableDrugId | long/null | 主要适用药品 ID |
| applicableDrugNames | string/null | 适用药品名称 |
| sourceId | long | `knowledge_source` 来源 ID |
| sourceName | string | 来源名称 |
| sourceType | string | REGULATORY_LABEL / OFFICIAL_DATABASE / PUBLIC_DATABASE 等 |
| publisher | string/null | 发布方 |
| documentTitle | string/null | 来源原始文档标题 |
| sourceUrl | string/null | 来源 URL |
| publishDate | date/null | 发布或更新日期 |
| revisionDate | date/null | 修订日期 |
| version | string | 文档版本 |
| reviewStatus | string | APPROVED / PENDING / REJECTED |
| formal | boolean | 是否已审核通过（仅 APPROVED 为 true） |
| snippet | string | 命中摘要，最多约 260 字 |
| score | number | RRF 融合分 |
| bm25Score | number | BM25 原始分 |
| vectorScore | number | 余弦相似度 |
| retrievalSources | string[] | BM25 / VECTOR |
| matchedEntities | string[] | 该分段命中的实体名称 |

#### `EntityItem`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| type | string | DRUG / INGREDIENT / ALLERGEN / CATEGORY |
| id | long | 实体 ID |
| name | string | 命中名称（可能是别名/商品名/核心名） |
| matchedBy | string | GENERIC_NAME / BRAND_NAME / FULL_NAME / ENGLISH_NAME / ALIAS / CORE_NAME / SUFFIX_NAME / CATEGORY_NAME |
| confidence | number | 0–1，精确名称 1.0，别名/核心名递减 |

#### `RelationItem`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| relationId | long | `ingredient_allergen.relation_id` |
| drugId / drugName | long/null, string/null | 由药品实体查询时带出；由成分/过敏原查询时可为空 |
| ingredientId / ingredientName | long, string | 成分 |
| allergenId / allergenName | long, string | 过敏原 |
| matchType | string | DIRECT / CROSS_REACTIVITY / RELATED / UNCERTAIN |
| riskLevel | string | HIGH / MEDIUM / LOW / UNKNOWN |
| matchBasis | string/null | 匹配依据说明 |
| path | string | 知识路径，如“阿莫西林胶囊 → 阿莫西林 → 青霉素类” |
| reviewStatus | string | APPROVED / PENDING / REJECTED |
| formal | boolean | 是否已审核；PENDING 不自动补全为确定关系 |
| source | EvidenceItem/null | 关系来源；无来源时为 null |

#### `EvidenceItem`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| evidenceType | string | RAG_DOCUMENT / KNOWLEDGE_SOURCE |
| documentId | long/null | RAG 文档 ID |
| chunkId | long/null | 分段 ID |
| sourceId | long | 来源 ID |
| sourceName | string | 来源名称 |
| sourceType | string | 来源类型 |
| publisher | string/null | 发布方 |
| documentTitle | string/null | 原始文档标题 |
| documentNo | string/null | 文档编号 |
| sourceUrl | string/null | 来源 URL |
| revisionDate | date/null | 修订日期 |
| licenseNote | string/null | 授权/使用说明 |
| linkedEntityType | string | RAG_DOCUMENT / RULE / INSTRUCTION / DRUG / INGREDIENT / REACTION |
| linkedEntityId | long | 关联实体 ID |
| verifiedStatus | string | APPROVED / PENDING / VERIFIED 等 |
| formal | boolean | 是否正式证据 |

#### `Confidence`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| level | string | HIGH / MEDIUM / LOW / INSUFFICIENT |
| topScore | number | 最高相关度，0–1 |
| coverage | number | 查询实体在返回文档中的覆盖率，0–1 |
| documentCount | integer | 返回文档数 |
| relationCount | integer | 返回关系数 |
| bm25Candidates | integer | BM25 候选数 |
| vectorCandidates | integer | 向量候选数 |
| returnedDocuments | integer | 最终返回文档数 |
| conflictingEvidence | boolean | 是否发现相互矛盾的证据 |
| conflictNotes | string[] | 矛盾提示；为空数组表示未发现 |
| reason | string | 检索质量说明 |
| embeddingProvider | string | LOCAL_HASH / REMOTE / LOCAL_FALLBACK |
| embeddingModel | string | 实际查询向量模型名称 |
| embeddingVersion | string | 模型版本 |
| embeddingDimension | integer | 向量维度 |
| embeddingFallback | boolean | 远程模型失败并降级时为 true |
| bm25Weight / vectorWeight / rrfK | number/int | 融合参数 |
| vectorMinScore | number | 本次实际使用的向量阈值 |
| vectorStore | string | 向量存储说明 |

#### 成功示例（节选）

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "query": "阿莫西林胶囊有什么禁忌？",
    "rewrittenQuery": "阿莫西林胶囊有什么禁忌? 阿莫仙 Amoxicillin",
    "documents": [
      {
        "documentId": 1,
        "chunkId": 1,
        "chunkNo": 1,
        "title": "阿莫西林胶囊（阿莫仙）药品说明书要点",
        "docType": "DRUG_LABEL",
        "applicableDrugId": 1,
        "applicableDrugNames": "阿莫西林胶囊、阿莫仙",
        "sourceId": 1,
        "sourceName": "国家药品监督管理局药品说明书",
        "sourceType": "REGULATORY_LABEL",
        "publisher": "国家药品监督管理局",
        "documentTitle": "阿莫西林胶囊说明书",
        "publishDate": "2023-01-01",
        "revisionDate": "2023-06-01",
        "version": "kb-2026.12-v1",
        "reviewStatus": "APPROVED",
        "formal": true,
        "snippet": "药品名称:阿莫西林胶囊 ... 禁忌 ...",
        "score": 0.0503,
        "bm25Score": 53.2866,
        "vectorScore": 0.1736,
        "retrievalSources": ["BM25", "VECTOR"],
        "matchedEntities": ["阿莫西林胶囊", "阿莫西林"]
      }
    ],
    "entities": [
      {"type": "DRUG", "id": 1, "name": "阿莫西林胶囊", "matchedBy": "GENERIC_NAME", "confidence": 1.0}
    ],
    "relations": [
      {
        "relationId": 1,
        "drugName": "阿莫西林胶囊",
        "ingredientId": 1,
        "ingredientName": "阿莫西林",
        "allergenId": 1,
        "allergenName": "青霉素类",
        "matchType": "DIRECT",
        "riskLevel": "HIGH",
        "path": "阿莫西林胶囊 → 阿莫西林 → 青霉素类",
        "reviewStatus": "APPROVED",
        "formal": true,
        "source": {
          "evidenceType": "KNOWLEDGE_SOURCE",
          "sourceId": 1,
          "sourceName": "国家药品监督管理局药品说明书",
          "verifiedStatus": "VERIFIED",
          "formal": true
        }
      }
    ],
    "evidence": [
      {
        "evidenceType": "RAG_DOCUMENT",
        "documentId": 1,
        "chunkId": 1,
        "sourceId": 1,
        "sourceName": "国家药品监督管理局药品说明书",
        "verifiedStatus": "APPROVED",
        "formal": true
      }
    ],
    "confidence": {
      "level": "HIGH",
      "topScore": 0.9882,
      "coverage": 1.0,
      "documentCount": 3,
      "relationCount": 1,
      "conflictingEvidence": false,
      "conflictNotes": [],
      "embeddingProvider": "LOCAL_HASH",
      "embeddingModel": "local-hash-ngram-v1",
      "embeddingVersion": "1.0.0",
      "embeddingDimension": 512,
      "vectorMinScore": 0.1,
      "vectorStore": "MySQL ai_rag_chunk.embedding_json（余弦相似度）"
    },
    "insufficientEvidence": false
  }
}
```

#### 证据不足示例

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "query": "替格瑞洛片有什么禁忌",
    "rewrittenQuery": "替格瑞洛片有什么禁忌",
    "documents": [],
    "entities": [],
    "relations": [],
    "evidence": [],
    "confidence": {
      "level": "INSUFFICIENT",
      "topScore": 0,
      "coverage": 0,
      "documentCount": 0,
      "relationCount": 0,
      "conflictingEvidence": false,
      "conflictNotes": [],
      "reason": "未检索到足够的已审核证据，不能据此判断用药安全；未命中不等于安全。",
      "embeddingProvider": "LOCAL_HASH",
      "embeddingModel": "local-hash-ngram-v1",
      "embeddingVersion": "1.0.0",
      "embeddingDimension": 512
    },
    "insufficientEvidence": true
  }
}
```

#### 矛盾证据示例

当查询包含明确药品+过敏原，且不同已审核文档给出相反倾向时：

```json
{
  "confidence": {
    "conflictingEvidence": true,
    "conflictNotes": [
      "《TEST-RAG-冲突验证A》出现禁用/不宜等否定表述，而《TEST-RAG-冲突验证B》出现可用/安全等肯定表述，证据相互矛盾，请人工核对原始资料。"
    ],
    "level": "MEDIUM"
  }
}
```

矛盾检测是提示，不是裁决；接口不会自动选择“正确”文档。

## 3. RAG 运行状态

### 3.1 `GET /api/rag/status`

返回当前文档统计、Embedding 模型/版本、BM25 实现与阈值配置。

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "embeddingRemoteConfigured": false,
    "embeddingProvider": "LOCAL_HASH",
    "embeddingModel": "local-hash-ngram-v1",
    "embeddingVersion": "1.0.0",
    "embeddingDimension": 512,
    "approvedDocuments": 101,
    "approvedChunks": 1185,
    "pendingDocuments": 0,
    "vectorStore": "MySQL ai_rag_chunk.embedding_json",
    "bm25Implementation": "Java BM25 (k1=1.2, b=0.75, 中文二元组)",
    "dictionaryTerms": 1002,
    "thresholds": "bm25Weight=1.2, vectorWeight=1.0, rrfK=60, vectorMinScore=auto(local 0.10 / remote 0.30), high=0.55, medium=0.3",
    "generatedAt": "2026-12-03T13:40:04.7810257"
  }
}
```

## 4. 管理端文档接口

以下接口全部要求 `ROLE_ADMIN`。

### 4.1 查询可用知识来源

`GET /api/admin/rag/sources`

返回所有启用状态（`source_status=1`）的 `knowledge_source`，用于上传文档时选择 `sourceId`。字段：`sourceId`、`sourceName`、`sourceType`、`publisher`、`documentTitle`、`documentNo`、`sourceUrl`、`revisionDate`、`licenseNote`。

### 4.2 上传文档

`POST /api/admin/rag/documents`，`multipart/form-data`。

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| file | file | 否 | TXT/MD/CSV/DOCX/PDF；与 `rawText` 二选一 |
| rawText | string | 否 | 直接粘贴文本；与 `file` 二选一 |
| documentTitle | string | 否 | 文档名称；为空时从首行/文件名推断 |
| sourceId | long | 是 | 必须存在于启用状态的 `knowledge_source` |
| docType | string | 否 | 合法类型；为空时自动推断 |
| applicableDrugId | long | 否 | 主要适用药品 |
| applicableDrugNames | string | 否 | 适用药品名称，多个以“、”分隔 |
| publishDate | string | 否 | `yyyy-MM-dd`；不能核实时不传 |
| revisionDate | string | 否 | `yyyy-MM-dd` |
| version | string | 否 | 为空时同标题同来源自动递增 |

响应 `DocumentDetail`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| summary | DocumentSummary | 文档元数据与审核状态 |
| cleanText | string | 清洗后文本 |
| chunks | ChunkView[] | 分段内容与向量模型/维度 |
| metadata | object | 元数据 JSON |

上传后 `reviewStatus=PENDING`，普通检索不可见。

### 4.3 文档列表

`GET /api/admin/rag/documents?keyword=&reviewStatus=&docType=&page=1&size=10`

返回 `PageView<DocumentSummary>`，字段包括文档名称、类型、来源、适用药品、版本、`previousDocumentId`、审核状态、审核意见、原始文件名、SHA-256、分片数、Embedding 模型/版本、记录状态与时间。

### 4.4 文档详情

`GET /api/admin/rag/documents/{documentId}`

返回 `DocumentDetail`。文档不存在或已停用返回 404。

### 4.5 审核文档

`PUT /api/admin/rag/documents/{documentId}/review`

```json
{ "reviewStatus": "APPROVED", "comment": "来源与内容已核对" }
```

| reviewStatus | 行为 |
| --- | --- |
| APPROVED | 校验来源与分段；若向量缺失或模型版本不一致，自动重新向量化；通过后参与普通检索 |
| REJECTED | 驳回，不参与普通检索 |
| PENDING | 退回待审核，不参与普通检索 |

### 4.6 停用文档

`DELETE /api/admin/rag/documents/{documentId}`

软删除：`record_status=0`，保留原文、来源、版本与审核记录；停用后不参与检索。

### 4.7 生成种子文档

`POST /api/admin/rag/seed?version=kb-2026.12-v1`

从已核验结构化药品知识确定性汇编种子文档；幂等，已存在同版本种子时跳过。

响应：

```json
{
  "createdDocuments": 101,
  "skippedDocuments": 38,
  "createdChunks": 1185,
  "approvedDocuments": 101,
  "pendingDocuments": 0,
  "version": "kb-2026.12-v1"
}
```

### 4.8 重建向量

`POST /api/admin/rag/reindex`

按当前 Embedding 配置重建全部有效文档分段向量，并清理检索缓存。

```json
{
  "documents": 101,
  "chunks": 1185,
  "embeddingModel": "local-hash-ngram-v1",
  "embeddingVersion": "1.0.0"
}
```

## 5. 调用示例

### 5.1 登录并检索（PowerShell）

```powershell
$login = Invoke-RestMethod http://127.0.0.1:8080/api/auth/login -Method Post `
  -ContentType "application/json" -Body (@{ username = "admin"; password = "123456" } | ConvertTo-Json)
$headers = @{ Authorization = "Bearer $($login.data.token)" }
$body = @{ query = "阿莫西林胶囊的禁忌是什么"; topK = 5 } | ConvertTo-Json
Invoke-RestMethod http://127.0.0.1:8080/api/rag/search -Method Post `
  -Headers $headers -ContentType "application/json" -Body $body
```

### 5.2 上传并审核文档（PowerShell）

```powershell
$form = @{
  sourceId         = "1"
  documentTitle    = "示例药品说明书"
  docType          = "DRUG_LABEL"
  applicableDrugId = "1"
  rawText          = "阿莫西林胶囊 禁忌：对青霉素类过敏者禁用。"
}
$doc = Invoke-RestMethod http://127.0.0.1:8080/api/admin/rag/documents -Method Post `
  -Headers $headers -Form $form
$id = $doc.data.summary.documentId
Invoke-RestMethod "http://127.0.0.1:8080/api/admin/rag/documents/$id/review" -Method Put `
  -Headers $headers -ContentType "application/json" `
  -Body (@{ reviewStatus = "APPROVED"; comment = "人工审核通过" } | ConvertTo-Json)
```

### 5.3 cURL 检索

```bash
curl -X POST http://127.0.0.1:8080/api/rag/search \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"query":"头孢菌素类过敏能吃头孢克肟吗","topK":5}'
```

## 6. 使用约束

1. `insufficientEvidence=true` 时，调用方不得把空结果解释为“安全”或“无过敏风险”。
2. `reviewStatus=PENDING/REJECTED` 或 `formal=false` 的内容不得作为正式医学结论。
3. `relations` 中不存在的关系不得由调用方自行补全；未知就是未知。
4. 文档审核通过前不会进入普通用户检索；管理员查看未审核数据时必须显式传 `includeUnreviewed=true`。
5. 检索结果仅用于知识整理与用药安全提示，不构成诊断或处方；风险判定以规则引擎和医生/药师意见为准。
