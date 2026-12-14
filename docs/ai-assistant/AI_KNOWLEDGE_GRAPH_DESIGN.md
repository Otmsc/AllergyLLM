# AI 知识图谱设计（阶段二）

> 项目：药安鉴（Drug Allergy Check）
> 阶段：阶段二「药物知识库与知识图谱开发」
> 日期：2026-12-03
> 状态：**开发完成，待人工验收**；本阶段未开发完整 AI 对话、未部署云服务器
> 数据库：MySQL 8.0，迁移脚本 `deploy/migrations/V002__knowledge_graph.sql`

---

## 1. 目标与边界

### 1.1 目标

在现有 20 张业务表基础上，补齐 AI 助手所需的药物知识模型：

- 药品、成分、过敏原、类别、过敏反应、证据来源、药品说明书七个实体。
- 药品→成分、成分→类别、成分→过敏原、过敏原→反应、药品→证据、成分→证据六类关系。
- 为后续混合 RAG、图谱查询与 Agent 工具提供稳定的只读数据基础。

### 1.2 本阶段不做

- 不开发完整 AI 对话、不接大模型、不做流式。
- 不引入 Neo4j、向量数据库、Redis。
- 不自动抓取未授权网页。
- 不把模型生成内容自动作为正式知识。
- 不修改或删除现有 20 表业务数据。

### 1.3 正式知识判定

| 状态 | 含义 | 是否可作为正式结论 |
| --- | --- | --- |
| `APPROVED` | 已审核，且有可追溯来源 | 是 |
| `PENDING` | 待审核 | 否，只能显示“待审核/不确定” |
| `REJECTED` | 已驳回 | 否 |
| 无来源 | 来源缺失 | 不得作为正式知识；`APPROVED` 导入会被拒绝 |
| 成分缺失 | 药品没有成分记录 | 返回 `INGREDIENT_MISSING`，不得默认无风险 |

---

## 2. 实体模型

| 实体 | 物理表 | 类型 | 说明 |
| --- | --- | --- | --- |
| 药品 Drug | `drug` | 复用 | 通用名、商品名、剂型、规格、厂商、批准文号、状态 |
| 药物成分 Ingredient | `ingredient` | 复用 | 标准名、英文名、ACTIVE/EXCIPIENT、状态 |
| 过敏原 Allergen | `allergen` | 复用 | 标准名、类别、说明、风险提示 |
| 药物类别 Category | `drug_category` | **新增** | 药理/化学/治疗类别 |
| 过敏反应 Reaction | `knowledge_reaction` | **新增** | 反应编码、名称、类型、严重程度 |
| 证据来源 Evidence | `knowledge_source` | 复用 | 监管说明书、官方数据库、公开数据库、人工审核 |
| 药品说明书 DrugInstruction | `drug_instruction` | **新增** | 按段落结构化的说明书内容 |
| 成分-类别 | `ingredient_category` | **新增** | 多对多；仅分类，不推导临床交叉过敏 |
| 过敏原-反应 | `allergen_reaction` | **新增** | 多对多，带关系类型、来源、审核状态 |
| 成分-证据 | `ingredient_source` | **新增** | 成分级证据来源 |
| 药品-证据 | `drug_source` | 复用 | 药品级证据来源与核验状态 |
| 成分-过敏原 | `ingredient_allergen` | 复用 | 核心规则边；仅 APPROVED 参与正式结论 |
| 药品-成分 | `drug_ingredient` | 复用 | 药品成分及角色/含量 |

### 2.1 属性要点

- 所有新增知识表包含 `created_at`、`updated_at`（适用时）与状态字段。
- 所有正式关系包含 `source_id`、`review_status`（或 `verified_status`）。
- `drug_category`、`knowledge_reaction` 使用稳定业务编码（`category_code`、`reaction_code`）作为去重键。
- `drug_instruction` 以 `(drug_id, section_code, label_version)` 唯一，保留版本。
- `ingredient_allergen` 以 `(ingredient_id, allergen_id, match_type)` 唯一，避免重复规则。

### 2.2 关系模型

```mermaid
erDiagram
  DRUG ||--o{ DRUG_INGREDIENT : contains
  INGREDIENT ||--o{ DRUG_INGREDIENT : in
  INGREDIENT ||--o{ INGREDIENT_CATEGORY : classified_as
  DRUG_CATEGORY ||--o{ INGREDIENT_CATEGORY : includes
  INGREDIENT ||--o{ INGREDIENT_ALLERGEN : triggers
  ALLERGEN ||--o{ INGREDIENT_ALLERGEN : matched_by
  ALLERGEN ||--o{ ALLERGEN_REACTION : causes
  KNOWLEDGE_REACTION ||--o{ ALLERGEN_REACTION : observed_in
  DRUG ||--o{ DRUG_SOURCE : evidence
  INGREDIENT ||--o{ INGREDIENT_SOURCE : evidence
  KNOWLEDGE_SOURCE ||--o{ DRUG_SOURCE : source
  KNOWLEDGE_SOURCE ||--o{ INGREDIENT_SOURCE : source
  KNOWLEDGE_SOURCE ||--o{ INGREDIENT_ALLERGEN : basis
  DRUG ||--o{ DRUG_INSTRUCTION : has
  KNOWLEDGE_SOURCE ||--o{ DRUG_INSTRUCTION : source
```

### 2.3 关系与医学依据约束

| 关系 | 表 | 建立依据 | 禁止事项 |
| --- | --- | --- | --- |
| 药品→成分 | `drug_ingredient` | 说明书/批准信息 | 不得把不同药品成分混用；同名不同规格须区分 |
| 成分→类别 | `ingredient_category` | 药理分类资料 | **不得由类别相同推导交叉过敏** |
| 成分→过敏原 | `ingredient_allergen` | 说明书、权威数据库、人工审核 | 不得由结构相似自动生成；不得把 PENDING 当事实 |
| 过敏原→反应 | `allergen_reaction` | 临床/说明书资料 | `ASSOCIATED` 不等于必然发生；需来源与审核 |
| 药品→证据 | `drug_source` | 说明书/监管来源 | 无来源不得标记 VERIFIED |
| 成分→证据 | `ingredient_source` | 专业资料 | 无来源不得标记 VERIFIED |
| 药品→说明书 | `drug_instruction` | 说明书原文 | 不得用模型生成内容替代原文 |

---

## 3. 图谱查询路径

```text
1) 药名 → 药品
   drug / drug_alias → drug

2) 药品 → 成分
   drug → drug_ingredient → ingredient

3) 成分 → 类别
   ingredient → ingredient_category → drug_category

4) 成分 → 过敏原
   ingredient → ingredient_allergen (APPROVED) → allergen

5) 过敏原 → 反应
   allergen → allergen_reaction → knowledge_reaction

6) 药品 → 证据
   drug → drug_source → knowledge_source
   drug → drug_instruction → knowledge_source

7) 成分 → 证据
   ingredient → ingredient_source → knowledge_source
   ingredient → ingredient_allergen → knowledge_source

8) 药品 ↔ 过敏原路径
   drug → drug_ingredient → ingredient → ingredient_allergen → allergen
```

### 3.1 正式路径 API

`GET /api/knowledge/drugs/{drugId}/allergens/{allergenId}/path`

- 默认只返回 `APPROVED` 规则。
- 药品无成分：`found=false, status=INGREDIENT_MISSING`。
- 有规则但未审核：`found=false, status=NOT_APPROVED`。
- 无规则：`found=false, status=NOT_FOUND`。
- 管理员可传 `includeUnreviewed=true` 查看待审路径；普通用户返回 403。

---

## 4. 数据库变更

### 4.1 迁移脚本

`deploy/migrations/V002__knowledge_graph.sql`

- 只新增 8 张表（另加 `knowledge_schema_version`）。
- 全部使用 `CREATE TABLE IF NOT EXISTS`，可重复执行。
- 不修改、不删除现有 20 表。
- 新增表：`drug_category`、`ingredient_category`、`knowledge_reaction`、`allergen_reaction`、`drug_instruction`、`ingredient_source`、`knowledge_import_batch`、`knowledge_import_error`。
- 迁移记录写入 `knowledge_schema_version`（V002）。

### 4.2 索引

| 表 | 关键索引 |
| --- | --- |
| `drug_category` | `uk_category_code`、`idx_category_status` |
| `ingredient_category` | `uk_ingredient_category`、`idx_ic_review` |
| `knowledge_reaction` | `uk_reaction_code`、`idx_reaction_type` |
| `allergen_reaction` | `uk_allergen_reaction`、`idx_ar_review` |
| `drug_instruction` | `uk_drug_instruction`、`idx_di_review` |
| `ingredient_source` | `uk_ingredient_source`、`idx_is_verified` |
| `knowledge_import_batch` | `idx_kib_hash`、`idx_kib_status` |
| `knowledge_import_error` | `idx_kie_batch` |

### 4.3 数据安全

- 新增表均使用外键，防止孤儿关系。
- 导入默认写 PENDING；APPROVED 必须有来源。
- 已有 APPROVED 规则不允许被导入静默降级。
- 导入不删除任何已有数据，只做插入或更新。

---

## 5. 查询 API

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/knowledge/drugs` | 按名称/商品名/别名分页模糊查询 |
| GET | `/api/knowledge/drugs/{drugId}` | 药品详情：成分、说明书、证据 |
| GET | `/api/knowledge/drugs/{drugId}/ingredients` | 药品成分 |
| GET | `/api/knowledge/ingredients/{ingredientId}` | 成分详情：类别、涉及药品、过敏原关系 |
| GET | `/api/knowledge/ingredients/{ingredientId}/allergens` | 成分关联过敏原（含审核状态） |
| GET | `/api/knowledge/allergens/{allergenId}` | 过敏原详情：反应、证据 |
| GET | `/api/knowledge/allergens/{allergenId}/evidence` | 过敏原证据分页 |
| GET | `/api/knowledge/drugs/{drugId}/allergens/{allergenId}/path` | 已审核关系路径 |
| GET | `/api/knowledge/relations/{relationId}` | 单条关系来源与审核状态 |
| GET | `/api/knowledge/categories` | 启用类别列表 |

统一响应 `ApiResponse`，分页使用 `PageView`；药品/过敏原不存在返回 404；非法参数 400。

---

## 6. 医学准确性设计

1. **不推断临床关系**：类别相同、结构相似只作为检索线索，不自动生成 `ingredient_allergen`。
2. **审核优先**：只有 `APPROVED` 规则进入正式路径与筛查；`PENDING` 明确标记 `formal=false`。
3. **来源必填**：APPROVED 关系、说明书、反应关联必须有 `source_id`；导入校验强制执行。
4. **缺失即未知**：药品无成分返回 `INGREDIENT_MISSING`；无规则返回 `NOT_FOUND`；不得默认“无风险”。
5. **反应不是诊断**：`allergen_reaction` 表示“资料中报告/关联”，不表示个体必然发生。
6. **商品名/通用名映射**：优先 `drug_alias`；导入按批准文号或通用名+品牌+剂型+规格去重，避免混药。
7. **可追溯**：每条关系返回来源标题、类型、版本日期、审核状态；证据缺失时如实为空。

---

## 7. 实现与验收状态

| 项 | 状态 |
| --- | --- |
| V002 迁移 | 已在本地 MySQL 8.0 执行，29 表（20 + 8 + 版本表） |
| 实体/Mapper | 已实现 8 个实体与 Mapper |
| 查询服务/API | 已实现 10 个只读接口 |
| CSV/XLSX 导入 | 已实现 GRAPH、INSTRUCTION 两类 |
| 校验/重复/错误导出 | 已实现 |
| 单元测试 | 新增 11 个测试，全量 87/87 通过 |
| 真实接口集成 | 16 项断言通过（`scripts/verify_knowledge_graph.ps1`） |
| 测试数据清理 | 已清理 `TEST-KG-*` 数据 |

验收接口链路：

```text
药品查询 → 成分查询 → 过敏原关联查询 → 证据来源查询
```

每条正式关系均可返回 `source` 与 `reviewStatus`。

---

## 8. 相关文件

- 迁移：`deploy/migrations/V002__knowledge_graph.sql`
- 数据字典：`AI_KNOWLEDGE_DATA_DICTIONARY.md`
- 导入指南：`AI_KNOWLEDGE_IMPORT_GUIDE.md`
- 查询服务：`backend/src/main/java/com/hnucm/allergy/kg/KnowledgeQueryService.java`
- 查询控制器：`backend/src/main/java/com/hnucm/allergy/kg/KnowledgeGraphController.java`
- 导入服务：`backend/src/main/java/com/hnucm/allergy/kg/importer/KnowledgeImportService.java`
- 集成验证：`scripts/verify_knowledge_graph.ps1`
