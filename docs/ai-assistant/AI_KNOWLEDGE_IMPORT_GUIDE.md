# 知识数据导入指南

> 项目：药安鉴（Drug Allergy Check）
> 阶段：阶段二
> 日期：2026-12-03
> 适用：管理员 / 项目验收人员
> 入口：`POST /api/admin/knowledge/import`（ADMIN）或命令行 Runner

---

## 1. 支持范围

| 项 | 说明 |
| --- | --- |
| 文件格式 | `.csv`（UTF-8，可带 BOM）、`.xlsx`、`.xls` |
| 导入类型 | `GRAPH`：药品-成分-类别-过敏原-规则-反应-证据；`INSTRUCTION`：药品说明书段落 |
| 单次行数 | ≤ 5000 行 |
| 单文件大小 | ≤ 10 MB |
| 事务 | 先全量校验；无致命错误时在**单事务**内写入；任一行写入失败则整体回滚 |
| 重复 | 文件内重复行跳过并记录；数据库已有数据按自然键更新，不新增重复记录 |
| 错误 | 返回批次统计，可下载 `errors.csv` |
| 权限 | `/api/admin/**` 仅 ADMIN；命令行需指定操作人 |

---

## 2. 文件模板

### 2.1 GRAPH（每行一条药品-成分关系）

必需列：

- `drug_generic_name`
- `ingredient_name`

常用列：

| 列名 | 说明 | 示例 |
| --- | --- | --- |
| `drug_brand_name` | 商品名 | 阿莫仙 |
| `drug_dosage_form` | 剂型 | 胶囊剂 |
| `drug_strength` | 规格 | 0.25g |
| `drug_manufacturer` | 生产厂商 | 示例制药 |
| `drug_approval_no` | 批准文号 | 国药准字 H12345 |
| `drug_region_code` | 地区 | CN（默认） |
| `drug_status` | 1/0 | 1 |
| `label_version` | 说明书版本 | 2025-01 |
| `ingredient_type` | ACTIVE/EXCIPIENT | ACTIVE |
| `ingredient_role` | ACTIVE/EXCIPIENT | ACTIVE |
| `ingredient_english_name` | 英文名 | Amoxicillin |
| `ingredient_description` | 成分说明 | 青霉素类抗生素 |
| `category_code` | 类别编码 | PENICILLIN |
| `category_name` | 类别名称 | 青霉素类 |
| `category_type` | PHARMACOLOGIC/CHEMICAL/THERAPEUTIC/OTHER | PHARMACOLOGIC |
| `category_review_status` | PENDING/APPROVED/REJECTED | APPROVED |
| `allergen_name` | 过敏原标准名 | 青霉素类 |
| `allergen_category` | DRUG/FOOD/OTHER | DRUG |
| `match_type` | DIRECT/CROSS_REACTIVITY/RELATED/UNCERTAIN | DIRECT |
| `risk_level` | HIGH/MEDIUM/LOW/UNKNOWN | HIGH |
| `match_basis` | 匹配依据（有过敏原时必填） | 说明书：阿莫西林属青霉素类 |
| `review_status` | PENDING/APPROVED/REJECTED | APPROVED |
| `reaction_code` | 反应编码 | RASH |
| `reaction_name` | 反应名称 | 皮疹 |
| `reaction_type` | CUTANEOUS/RESPIRATORY/SYSTEMIC/GASTROINTESTINAL/OTHER | CUTANEOUS |
| `reaction_severity` | LOW/MEDIUM/HIGH/UNKNOWN | LOW |
| `reaction_relation_type` | ASSOCIATED/TYPICAL/SEVERE | TYPICAL |
| `reaction_review_status` | PENDING/APPROVED/REJECTED | APPROVED |
| `source_name` | 来源名称 | 国家药品监督管理局 |
| `source_type` | REGULATORY_LABEL/OFFICIAL_DATABASE/PUBLIC_DATABASE/MANUAL_REVIEW/OTHER | REGULATORY_LABEL |
| `source_publisher` | 发布机构 | 国家药品监督管理局 |
| `source_url` | 来源地址 | https://... |
| `document_title` | 文件/说明书标题 | 阿莫西林胶囊说明书 |
| `document_no` | 文件编号 | 国药准字... |
| `revision_date` | 版本日期 `yyyy-MM-dd` | 2025-01-01 |
| `license_note` | 使用限制 | 仅用于演示项目 |
| `source_verified_status` | PENDING/VERIFIED/REJECTED | VERIFIED |
| `source_item_ref` | 来源条目定位 | 第 3 页 |

> 只有 `allergen_name` 存在时才创建成分-过敏原规则；没有过敏原时只建药品-成分关系。
> 只有 `reaction_code` 存在时才创建过敏原-反应关联。

### 2.2 INSTRUCTION（每行一个说明书段落）

必需列：

- `section_code`
- `content`
- 药品标识：`drug_generic_name` 或 `drug_approval_no` 至少一个

| 列名 | 说明 |
| --- | --- |
| `drug_generic_name` | 药品通用名 |
| `drug_approval_no` | 批准文号（优先匹配） |
| `section_code` | INDICATIONS/USAGE/CONTRAINDICATIONS/ADVERSE_REACTIONS/PRECAUTIONS/STORAGE |
| `section_title` | 段落标题 |
| `content` | 原文内容 |
| `label_version` | 说明书版本，默认 `unspecified` |
| `review_status` | PENDING/APPROVED/REJECTED |
| `source_name` / `source_type` / `publisher` / `source_url` / `document_title` | 来源信息 |

---

## 3. 校验规则

### 3.1 必填与格式

- 缺少必需列：整批失败。
- 缺少必填字段：该行 ERROR，整批不写入。
- 枚举值非法：该行 ERROR。
- `drug_status`、`record_status` 必须为整数。
- `revision_date` 必须为 `yyyy-MM-dd`。
- `category_code` 有值时 `category_name` 必填。
- 有 `allergen_name` 时 `match_basis` 必填。
- 有 `source_name` 时 `source_type` 必填。

### 3.2 来源与审核

- `review_status=APPROVED` 必须有 `source_name` 与 `source_type`。
- `category_review_status=APPROVED`、`reaction_review_status=APPROVED` 同样必须有来源。
- 导入默认写入 `PENDING`；只有显式 APPROVED 且来源齐全才写 APPROVED。
- 已有 `APPROVED` 规则不会被导入静默降级为 PENDING。
- 模型生成内容不得作为正式知识；导入前需人工核对来源。

### 3.3 重复

| 场景 | 行为 |
| --- | --- |
| 文件内重复（自然键相同） | 后续行跳过，记 `DUPLICATE_IN_FILE`（WARNING） |
| 数据库已有药品（批准文号或通用名+品牌+剂型+规格） | 更新非空字段，不新增 |
| 数据库已有成分（标准名） | 更新非空字段 |
| 已有药品-成分关系 | 更新角色/含量/排序 |
| 已有成分-过敏原规则（唯一键） | 更新依据/风险/来源；不降级已 APPROVED |
| 同一文件重复导入 | 幂等更新，计数不变 |

自然键：

- GRAPH：批准文号或通用名 + 成分名。
- INSTRUCTION：药品标识 + `section_code` + `label_version`。

### 3.4 事务

- 校验阶段不写业务表（只写导入批次与错误）。
- 无致命错误时，所有行在单事务中写入；任一行异常 → 回滚全部业务写入，批次 FAILED。
- 有致命错误时，整批不写入，返回错误清单。

---

## 4. API 使用

### 4.1 登录管理员

```bash
curl -s -X POST http://127.0.0.1:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"123456"}'
```

### 4.2 导入

```bash
curl -s -X POST "http://127.0.0.1:8080/api/admin/knowledge/import?type=GRAPH" \
  -H "Authorization: Bearer <token>" \
  -F "file=@docs/ai-assistant/test-data/knowledge-graph-test.csv"
```

返回示例：

```json
{
  "code": 0,
  "data": {
    "batchId": 12,
    "status": "SUCCESS",
    "totalRows": 3,
    "successRows": 3,
    "skippedRows": 0,
    "failedRows": 0,
    "errors": []
  }
}
```

### 4.3 查询批次

```bash
curl -s http://127.0.0.1:8080/api/admin/knowledge/import/batches/12 \
  -H "Authorization: Bearer <token>"
```

### 4.4 下载错误

```bash
curl -s -o errors.csv \
  http://127.0.0.1:8080/api/admin/knowledge/import/batches/12/errors.csv \
  -H "Authorization: Bearer <token>"
```

错误列：`row_no,column_name,error_code,error_message,severity,raw_data`。

---

## 5. 命令行导入

```bash
java -jar backend/target/allergy-platform-0.3.0.jar \
  --spring.main.web-application-type=none \
  --app.knowledge.import-file=/opt/yaoanjian/import/knowledge.csv \
  --app.knowledge.import-type=GRAPH \
  --app.knowledge.import-operator=1
```

- `import-operator` 为管理员 user_id；可省略，省略时不写审计操作人。
- 导入完成后进程退出；批次与错误仍可在数据库查询。
- 生产环境不要用测试 CSV。

---

## 6. 测试数据

- 文件：`docs/ai-assistant/test-data/knowledge-graph-test.csv`、`knowledge-instruction-test.xlsx`
- 命名统一 `TEST-KG-*`，与正式数据区分。
- 使用 `scripts/verify_knowledge_graph.ps1` 自动导入、查询、校验并清理。
- 验收后应清理测试数据；脚本在设置 `DB_PASSWORD` 后会自动清理。

### 6.1 集成验证

```powershell
$env:DB_PASSWORD="1234"
pwsh -NoProfile -File scripts/verify_knowledge_graph.ps1
```

覆盖：CSV 导入、分页查询、多成分、类别、已审核/未审核、路径、证据、成分缺失、403、无来源拒绝、错误导出、清理。

---

## 7. 常见错误

| error_code | 原因 | 处理 |
| --- | --- | --- |
| `MISSING_COLUMN` | 缺少必需列 | 检查表头 |
| `MISSING_FIELD` | 必填字段为空 | 补全后重试 |
| `INVALID_ENUM` | 枚举值非法 | 使用文档中的枚举 |
| `INVALID_NUMBER` | 状态/排序不是整数 | 改为整数 |
| `INVALID_DATE` | 日期格式错误 | `yyyy-MM-dd` |
| `SOURCE_REQUIRED` | APPROVED 无来源 | 补来源或改为 PENDING |
| `DUPLICATE_IN_FILE` | 文件内重复 | 保留一行，删除重复 |
| `IMPORT_FAILED` | 写入异常 | 查看批次错误与后端日志 |
| `NO_VALID_ROWS` | 全部行无效 | 修正数据 |
| `EMPTY_FILE` | 无数据行 | 检查文件 |

---

## 8. 安全要求

- 只导入公开、可信、已核对来源的说明书/数据库资料。
- 不导入模型生成的医学结论。
- 不导入未授权抓取内容。
- 来源字段保留标题、发布方、版本日期与使用限制。
- 不把 API Key、数据库口令写入 CSV 或日志。
