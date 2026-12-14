# AI 知识数据字典

> 项目：药安鉴（Drug Allergy Check）
> 阶段：阶段二
> 日期：2026-12-03
> 版本：V002
> 范围：AI 知识图谱涉及的现有表与新增表；字段类型以 MySQL 8.0 实际迁移为准

---

## 1. 表清单

### 1.1 复用现有表（不修改结构）

| 表 | 用途 | 关键字段 |
| --- | --- | --- |
| `drug` | 药品主数据 | `drug_id`、`generic_name`、`brand_name`、`approval_no`、`dosage_form`、`strength`、`manufacturer`、`label_version`、`drug_status` |
| `drug_alias` | 商品名/别名映射 | `drug_id`、`alias_name`、`alias_type`、`source_id` |
| `ingredient` | 成分主数据 | `ingredient_id`、`standard_name`、`english_name`、`ingredient_type`、`record_status` |
| `ingredient_alias` | 成分别名 | `ingredient_id`、`alias_name` |
| `allergen` | 过敏原主数据 | `allergen_id`、`standard_name`、`category_code`、`description`、`risk_note`、`record_status` |
| `allergen_alias` | 过敏原别名 | `allergen_id`、`alias_name` |
| `drug_ingredient` | 药品-成分 | `drug_id`、`ingredient_id`、`ingredient_role`、`content_desc`、`sort_no` |
| `ingredient_allergen` | 成分-过敏原规则 | `relation_id`、`ingredient_id`、`allergen_id`、`match_type`、`risk_level`、`match_basis`、`source_id`、`review_status`、`reviewed_by`、`reviewed_at` |
| `knowledge_source` | 证据来源 | `source_id`、`source_name`、`source_type`、`publisher`、`source_url`、`document_title`、`document_no`、`published_date`、`revision_date`、`license_note`、`source_status` |
| `drug_source` | 药品-证据 | `drug_id`、`source_id`、`source_item_ref`、`is_primary`、`verified_status`、`verified_by`、`verified_at` |
| `screening_record` / `screening_detail` | 现有筛查结果 | 不由本模块写入；保留快照 |
| `ai_advice_record` | 结果页 AI 建议 | 与知识导入分离 |
| `knowledge_audit_log` | 审计 | 本模块写入 `DRUG/INGREDIENT/CATEGORY/RULE/...` 变更 |

### 1.2 新增表

| 表 | 用途 |
| --- | --- |
| `drug_category` | 药物/成分类别 |
| `ingredient_category` | 成分-类别关联 |
| `knowledge_reaction` | 过敏反应知识（区别于用户日志 `adverse_reaction`） |
| `allergen_reaction` | 过敏原-反应关联 |
| `drug_instruction` | 结构化说明书段落 |
| `ingredient_source` | 成分-证据关联 |
| `knowledge_import_batch` | 导入批次 |
| `knowledge_import_error` | 导入错误/警告 |
| `knowledge_schema_version` | 迁移版本记录 |

---

## 2. 新增表字段

### 2.1 `drug_category`

| 字段 | 类型 | 空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `category_id` | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | 主键 |
| `category_code` | VARCHAR(50) | 否 | — | 唯一业务编码 |
| `category_name` | VARCHAR(100) | 否 | — | 类别名称 |
| `category_type` | VARCHAR(30) | 否 | PHARMACOLOGIC | PHARMACOLOGIC/CHEMICAL/THERAPEUTIC/OTHER |
| `description` | VARCHAR(500) | 是 | NULL | 说明 |
| `record_status` | TINYINT UNSIGNED | 否 | 1 | 1 启用 / 0 停用 |
| `created_at` | DATETIME | 否 | CURRENT_TIMESTAMP | 创建时间 |
| `updated_at` | DATETIME | 否 | CURRENT_TIMESTAMP | 更新时间 |

唯一键：`category_code`；索引：`category_type`、`record_status`。

### 2.2 `ingredient_category`

| 字段 | 类型 | 空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `ingredient_category_id` | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | 主键 |
| `ingredient_id` | BIGINT UNSIGNED | 否 | — | FK `ingredient` |
| `category_id` | BIGINT UNSIGNED | 否 | — | FK `drug_category` |
| `is_primary` | TINYINT UNSIGNED | 否 | 0 | 是否主要类别 |
| `source_id` | BIGINT UNSIGNED | 是 | NULL | FK `knowledge_source` |
| `review_status` | VARCHAR(20) | 否 | PENDING | PENDING/APPROVED/REJECTED |
| `created_at` / `updated_at` | DATETIME | 否 | CURRENT_TIMESTAMP | 时间 |

唯一键：`(ingredient_id, category_id)`。分类关系不推导临床交叉过敏。

### 2.3 `knowledge_reaction`

| 字段 | 类型 | 空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `reaction_id` | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | 主键 |
| `reaction_code` | VARCHAR(50) | 否 | — | 唯一编码，如 RASH |
| `reaction_name` | VARCHAR(100) | 否 | — | 名称 |
| `reaction_type` | VARCHAR(30) | 否 | OTHER | CUTANEOUS/RESPIRATORY/SYSTEMIC/GASTROINTESTINAL/OTHER |
| `severity_code` | VARCHAR(20) | 否 | UNKNOWN | LOW/MEDIUM/HIGH/UNKNOWN |
| `description` | VARCHAR(500) | 是 | NULL | 说明 |
| `record_status` | TINYINT UNSIGNED | 否 | 1 | 1 启用 / 0 停用 |
| `created_at` / `updated_at` | DATETIME | 否 | CURRENT_TIMESTAMP | 时间 |

### 2.4 `allergen_reaction`

| 字段 | 类型 | 空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `allergen_reaction_id` | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | 主键 |
| `allergen_id` | BIGINT UNSIGNED | 否 | — | FK `allergen` |
| `reaction_id` | BIGINT UNSIGNED | 否 | — | FK `knowledge_reaction` |
| `relation_type` | VARCHAR(30) | 否 | ASSOCIATED | ASSOCIATED/TYPICAL/SEVERE |
| `source_id` | BIGINT UNSIGNED | 是 | NULL | FK `knowledge_source` |
| `review_status` | VARCHAR(20) | 否 | PENDING | 审核状态 |
| `created_at` / `updated_at` | DATETIME | 否 | CURRENT_TIMESTAMP | 时间 |

唯一键：`(allergen_id, reaction_id, relation_type)`。`ASSOCIATED` 仅表示资料关联，不是个体诊断。

### 2.5 `drug_instruction`

| 字段 | 类型 | 空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `instruction_id` | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | 主键 |
| `drug_id` | BIGINT UNSIGNED | 否 | — | FK `drug` |
| `section_code` | VARCHAR(40) | 否 | — | INDICATIONS/USAGE/CONTRAINDICATIONS/ADVERSE_REACTIONS/PRECAUTIONS/STORAGE |
| `section_title` | VARCHAR(100) | 是 | NULL | 标题 |
| `content` | TEXT | 否 | — | 原文内容 |
| `source_id` | BIGINT UNSIGNED | 是 | NULL | FK `knowledge_source` |
| `label_version` | VARCHAR(50) | 否 | unspecified | 说明书版本 |
| `review_status` | VARCHAR(20) | 否 | PENDING | 审核状态 |
| `record_status` | TINYINT UNSIGNED | 否 | 1 | 1 启用 / 0 停用 |
| `created_at` / `updated_at` | DATETIME | 否 | CURRENT_TIMESTAMP | 时间 |

唯一键：`(drug_id, section_code, label_version)`。

### 2.6 `ingredient_source`

| 字段 | 类型 | 空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `ingredient_source_id` | BIGINT UNSIGNED | 否 | AUTO_INCREMENT | 主键 |
| `ingredient_id` | BIGINT UNSIGNED | 否 | — | FK `ingredient` |
| `source_id` | BIGINT UNSIGNED | 否 | — | FK `knowledge_source` |
| `source_item_ref` | VARCHAR(200) | 是 | NULL | 来源条目定位 |
| `is_primary` | TINYINT UNSIGNED | 否 | 0 | 是否主要来源 |
| `verified_status` | VARCHAR(20) | 否 | PENDING | PENDING/VERIFIED/REJECTED |
| `verified_by` | BIGINT UNSIGNED | 是 | NULL | FK `sys_user` |
| `verified_at` | DATETIME | 是 | NULL | 核验时间 |
| `created_at` | DATETIME | 否 | CURRENT_TIMESTAMP | 创建时间 |

唯一键：`(ingredient_id, source_id)`。

### 2.7 `knowledge_import_batch`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `batch_id` | BIGINT UNSIGNED PK | 批次 |
| `import_type` | VARCHAR(30) | GRAPH/INSTRUCTION |
| `file_name` | VARCHAR(255) | 原始文件名 |
| `file_hash` | CHAR(64) | SHA-256 |
| `total_rows` | INT UNSIGNED | 总数据行 |
| `success_rows` | INT UNSIGNED | 成功行 |
| `skipped_rows` | INT UNSIGNED | 文件内重复跳过 |
| `failed_rows` | INT UNSIGNED | 失败行 |
| `status` | VARCHAR(20) | RUNNING/SUCCESS/PARTIAL/FAILED |
| `operator_user_id` | BIGINT UNSIGNED | 操作人 |
| `error_file_name` | VARCHAR(255) | 错误文件下载名 |
| `started_at` / `finished_at` / `created_at` | DATETIME | 时间 |

### 2.8 `knowledge_import_error`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `error_id` | BIGINT UNSIGNED PK | 主键 |
| `batch_id` | BIGINT UNSIGNED FK | 批次 |
| `row_no` | INT UNSIGNED | 文件行号（含表头） |
| `column_name` | VARCHAR(100) | 字段 |
| `error_code` | VARCHAR(50) | 错误码 |
| `error_message` | VARCHAR(500) | 说明 |
| `severity` | VARCHAR(20) | ERROR/WARNING |
| `raw_data` | TEXT | 原始行摘要 |
| `created_at` | DATETIME | 时间 |

### 2.9 `knowledge_schema_version`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `version` | VARCHAR(50) PK | 如 V002 |
| `description` | VARCHAR(255) | 说明 |
| `applied_at` | DATETIME | 执行时间 |

---

## 3. 枚举字典

| 枚举 | 值 | 说明 |
| --- | --- | --- |
| `review_status` | PENDING / APPROVED / REJECTED | 规则/说明书/类别/反应审核 |
| `verified_status` | PENDING / VERIFIED / REJECTED | 药品/成分来源核验 |
| `match_type` | DIRECT / CROSS_REACTIVITY / RELATED / UNCERTAIN | 成分-过敏原关系类型；结构相似不得自动填 CROSS |
| `risk_level` | HIGH / MEDIUM / LOW / UNKNOWN | 规则提示级别，不是临床概率 |
| `ingredient_type` | ACTIVE / EXCIPIENT | 有效成分/辅料 |
| `ingredient_role` | ACTIVE / EXCIPIENT | 药品中的角色 |
| `allergen_category` | DRUG / FOOD / OTHER | 过敏原类别 |
| `source_type` | REGULATORY_LABEL / OFFICIAL_DATABASE / PUBLIC_DATABASE / MANUAL_REVIEW / OTHER | 证据类型 |
| `category_type` | PHARMACOLOGIC / CHEMICAL / THERAPEUTIC / OTHER | 类别类型 |
| `reaction_type` | CUTANEOUS / RESPIRATORY / SYSTEMIC / GASTROINTESTINAL / OTHER | 反应类型 |
| `relation_type` | ASSOCIATED / TYPICAL / SEVERE | 过敏原-反应关系 |
| `section_code` | INDICATIONS / USAGE / CONTRAINDICATIONS / ADVERSE_REACTIONS / PRECAUTIONS / STORAGE | 说明书段落 |

---

## 4. 正式性判定

```text
formal = true 仅当：
  - ingredient_allergen.review_status = APPROVED
  - 且 source_id 指向可用 knowledge_source
```

- `formal=false` 的数据必须在前端标注“待审核/不确定”，不得作为确定事实。
- `drug_source.verified_status=VERIFIED` 才视为药品来源已核验。
- `ingredient_source.verified_status=VERIFIED` 才视为成分来源已核验。
- 无成分 → `INGREDIENT_MISSING`；无规则 → `NOT_FOUND`；有待审规则 → `NOT_APPROVED`。

---

## 5. 兼容性说明

- 不修改现有 20 表；`drug` 的说明书文本字段仍保留，`drug_instruction` 为新增结构化补充。
- 现有 `adverse_reaction` 是用户个人日志；`knowledge_reaction` 是知识库字典，二者不混用。
- 现有 `ai_advice_record` 是结果页 AI 建议记录；知识导入不写入该表。
- 现有 `knowledge_audit_log` 继续承接导入的变更审计。
