package com.allergyllm.platform.kg.importer;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.admin.KnowledgeAuditLog;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.DrugIngredient;
import com.allergyllm.platform.knowledge.DrugSource;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.kg.AllergenReaction;
import com.allergyllm.platform.kg.DrugCategory;
import com.allergyllm.platform.kg.DrugInstruction;
import com.allergyllm.platform.kg.IngredientCategory;
import com.allergyllm.platform.kg.IngredientSource;
import com.allergyllm.platform.kg.KnowledgeImportBatch;
import com.allergyllm.platform.kg.KnowledgeImportError;
import com.allergyllm.platform.kg.KnowledgeReaction;
import com.allergyllm.platform.kg.dto.KnowledgeViews;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.AllergenReactionMapper;
import com.allergyllm.platform.mapper.DrugCategoryMapper;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugInstructionMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.DrugSourceMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientCategoryMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.KnowledgeAuditLogMapper;
import com.allergyllm.platform.mapper.KnowledgeImportBatchMapper;
import com.allergyllm.platform.mapper.KnowledgeImportErrorMapper;
import com.allergyllm.platform.mapper.KnowledgeReactionMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 知识数据导入：支持 CSV / XLSX / XLS，先全量校验，再在单事务内写入。
 * 正式知识（APPROVED）必须有来源；文件内重复行跳过并记入错误清单；已有数据更新而不删除。
 */
@Service
public class KnowledgeImportService {

    private static final int MAX_ROWS = 5000;
    private static final int MAX_PAGE_SIZE = 50;
    private static final Set<String> BATCH_STATUSES = Set.of("RUNNING", "SUCCESS", "PARTIAL", "FAILED");
    private static final Set<String> REVIEW_STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");
    private static final Set<String> MATCH_TYPES = Set.of("DIRECT", "CROSS_REACTIVITY", "RELATED", "UNCERTAIN");
    private static final Set<String> RISK_LEVELS = Set.of("HIGH", "MEDIUM", "LOW", "UNKNOWN");
    private static final Set<String> INGREDIENT_TYPES = Set.of("ACTIVE", "EXCIPIENT");
    private static final Set<String> ALLERGEN_CATEGORIES = Set.of("DRUG", "FOOD", "OTHER");
    private static final Set<String> SOURCE_TYPES = Set.of("REGULATORY_LABEL", "OFFICIAL_DATABASE",
            "PUBLIC_DATABASE", "MANUAL_REVIEW", "OTHER");
    private static final Set<String> SOURCE_VERIFIED = Set.of("PENDING", "VERIFIED", "REJECTED");
    private static final Set<String> CATEGORY_TYPES = Set.of("PHARMACOLOGIC", "CHEMICAL", "THERAPEUTIC", "OTHER");
    private static final Set<String> REACTION_TYPES = Set.of("CUTANEOUS", "RESPIRATORY", "SYSTEMIC",
            "GASTROINTESTINAL", "OTHER");
    private static final Set<String> SECTION_CODES = Set.of("INDICATIONS", "USAGE", "CONTRAINDICATIONS",
            "ADVERSE_REACTIONS", "PRECAUTIONS", "STORAGE");

    private final DrugMapper drugMapper;
    private final IngredientMapper ingredientMapper;
    private final AllergenMapper allergenMapper;
    private final DrugIngredientMapper drugIngredientMapper;
    private final IngredientAllergenMapper ingredientAllergenMapper;
    private final KnowledgeSourceMapper sourceMapper;
    private final DrugSourceMapper drugSourceMapper;
    private final DrugCategoryMapper categoryMapper;
    private final IngredientCategoryMapper ingredientCategoryMapper;
    private final KnowledgeReactionMapper reactionMapper;
    private final AllergenReactionMapper allergenReactionMapper;
    private final DrugInstructionMapper instructionMapper;
    private final IngredientSourceMapper ingredientSourceMapper;
    private final KnowledgeImportBatchMapper batchMapper;
    private final KnowledgeImportErrorMapper errorMapper;
    private final KnowledgeAuditLogMapper auditMapper;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final SysUserMapper userMapper;

    public KnowledgeImportService(DrugMapper drugMapper, IngredientMapper ingredientMapper,
                                  AllergenMapper allergenMapper, DrugIngredientMapper drugIngredientMapper,
                                  IngredientAllergenMapper ingredientAllergenMapper,
                                  KnowledgeSourceMapper sourceMapper, DrugSourceMapper drugSourceMapper,
                                  DrugCategoryMapper categoryMapper,
                                  IngredientCategoryMapper ingredientCategoryMapper,
                                  KnowledgeReactionMapper reactionMapper,
                                  AllergenReactionMapper allergenReactionMapper,
                                  DrugInstructionMapper instructionMapper,
                                  IngredientSourceMapper ingredientSourceMapper,
                                  KnowledgeImportBatchMapper batchMapper,
                                  KnowledgeImportErrorMapper errorMapper,
                                  KnowledgeAuditLogMapper auditMapper, ObjectMapper objectMapper,
                                  PlatformTransactionManager transactionManager, SysUserMapper userMapper) {
        this.drugMapper = drugMapper;
        this.ingredientMapper = ingredientMapper;
        this.allergenMapper = allergenMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.ingredientAllergenMapper = ingredientAllergenMapper;
        this.sourceMapper = sourceMapper;
        this.drugSourceMapper = drugSourceMapper;
        this.categoryMapper = categoryMapper;
        this.ingredientCategoryMapper = ingredientCategoryMapper;
        this.reactionMapper = reactionMapper;
        this.allergenReactionMapper = allergenReactionMapper;
        this.instructionMapper = instructionMapper;
        this.ingredientSourceMapper = ingredientSourceMapper;
        this.batchMapper = batchMapper;
        this.errorMapper = errorMapper;
        this.auditMapper = auditMapper;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.userMapper = userMapper;
    }

    public KnowledgeViews.ImportBatchView importBytes(byte[] bytes, String fileName, ImportType type,
                                                       Long operatorUserId) {
        return importInternal(bytes, fileName, type, operatorUserId, null, 0);
    }

    /** 失败批次重试：使用上次保留的原始文件重新校验并导入，生成新的批次记录（保留重试链路）。 */
    public KnowledgeViews.ImportBatchView retryBatch(Long operatorUserId, Long batchId) {
        KnowledgeImportBatch source = batchMapper.selectById(batchId);
        if (source == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "导入批次不存在");
        }
        if (source.getFileContent() == null || source.getFileContent().length == 0) {
            throw new BizException(ErrorCode.VALIDATION, "该批次未保留原始文件，无法重试，请重新上传文件");
        }
        ImportType type;
        try {
            type = ImportType.from(source.getImportType());
        } catch (Exception ex) {
            throw new BizException(ErrorCode.VALIDATION, "原批次类型无法识别，请重新上传文件");
        }
        int nextRetry = (source.getRetryCount() == null ? 0 : source.getRetryCount()) + 1;
        return importInternal(source.getFileContent(), source.getFileName(), type, operatorUserId,
                source.getBatchId(), nextRetry);
    }

    public PageView<KnowledgeViews.ImportBatchSummaryView> listBatches(String status, String importType,
                                                                       int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String statusFilter = trimToNull(status);
        if (statusFilter != null) {
            statusFilter = statusFilter.toUpperCase(Locale.ROOT);
            if (!BATCH_STATUSES.contains(statusFilter)) {
                throw new BizException(ErrorCode.VALIDATION, "status 只能是 RUNNING/SUCCESS/PARTIAL/FAILED");
            }
        }
        String typeFilter = trimToNull(importType);
        if (typeFilter != null) {
            typeFilter = typeFilter.toUpperCase(Locale.ROOT);
            if (!"GRAPH".equals(typeFilter) && !"INSTRUCTION".equals(typeFilter)) {
                throw new BizException(ErrorCode.VALIDATION, "type 只能是 GRAPH 或 INSTRUCTION");
            }
        }
        IPage<KnowledgeImportBatch> result = batchMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<KnowledgeImportBatch>lambdaQuery()
                        .eq(statusFilter != null, KnowledgeImportBatch::getStatus, statusFilter)
                        .eq(typeFilter != null, KnowledgeImportBatch::getImportType, typeFilter)
                        .orderByDesc(KnowledgeImportBatch::getBatchId));
        List<KnowledgeImportBatch> records = result.getRecords();
        Map<Long, String> names = new LinkedHashMap<>();
        Set<Long> userIds = new LinkedHashSet<>();
        for (KnowledgeImportBatch batch : records) {
            if (batch.getOperatorUserId() != null) {
                userIds.add(batch.getOperatorUserId());
            }
        }
        if (!userIds.isEmpty()) {
            for (SysUser user : userMapper.selectBatchIds(userIds)) {
                names.put(user.getUserId(), user.getUsername());
            }
        }
        List<KnowledgeViews.ImportBatchSummaryView> items = new ArrayList<>();
        for (KnowledgeImportBatch batch : records) {
            boolean canRetry = batch.getFileContent() != null && batch.getFileContent().length > 0
                    && "FAILED".equals(batch.getStatus());
            items.add(new KnowledgeViews.ImportBatchSummaryView(batch.getBatchId(), batch.getImportType(),
                    batch.getFileName(), batch.getFileHash(), batch.getTotalRows(), batch.getSuccessRows(),
                    batch.getSkippedRows(), batch.getFailedRows(), batch.getStatus(),
                    batch.getOperatorUserId(), names.get(batch.getOperatorUserId()),
                    batch.getErrorFileName(), batch.getStartedAt(), batch.getFinishedAt(),
                    batch.getRetryOfBatchId(), batch.getRetryCount() == null ? 0 : batch.getRetryCount(),
                    canRetry));
        }
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    private KnowledgeViews.ImportBatchView importInternal(byte[] bytes, String fileName, ImportType type,
                                                         Long operatorUserId, Long retryOfBatchId,
                                                         int retryCount) {
        if (bytes == null || bytes.length == 0) {
            throw new BizException(ErrorCode.VALIDATION, "导入文件为空");
        }
        KnowledgeImportBatch batch = new KnowledgeImportBatch();
        batch.setImportType(type.name());
        batch.setFileName(fileName == null ? "unknown" : fileName);
        batch.setFileHash(sha256(bytes));
        batch.setTotalRows(0);
        batch.setSuccessRows(0);
        batch.setSkippedRows(0);
        batch.setFailedRows(0);
        batch.setStatus("RUNNING");
        batch.setOperatorUserId(operatorUserId);
        batch.setFileContent(bytes);
        batch.setRetryOfBatchId(retryOfBatchId);
        batch.setRetryCount(retryCount);
        batch.setStartedAt(LocalDateTime.now());
        batch.setCreatedAt(LocalDateTime.now());
        batchMapper.insert(batch);

        List<ImportErrorItem> errors = new ArrayList<>();
        List<Map<String, String>> validRows = new ArrayList<>();
        int totalRows = 0;
        int skipped = 0;
        try {
            ParsedSheet sheet = parse(bytes, batch.getFileName());
            totalRows = sheet.rows().size();
            if (totalRows > MAX_ROWS) {
                throw new BizException(ErrorCode.VALIDATION, "单次最多导入 " + MAX_ROWS + " 行");
            }
            Validation validation = validate(sheet, type, errors);
            validRows = validation.validRows();
            skipped = validation.skippedRows();
            if (hasFatal(errors)) {
                finish(batch, "FAILED", totalRows, 0, skipped, errors.size(), errors);
                return getBatch(batch.getBatchId());
            }
            if (validRows.isEmpty()) {
                errors.add(new ImportErrorItem(0, null, "NO_VALID_ROWS", "没有可导入的数据行", "ERROR", null));
                finish(batch, "FAILED", totalRows, 0, skipped, 1, errors);
                return getBatch(batch.getBatchId());
            }
            final List<Map<String, String>> rowsToApply = validRows;
            transactionTemplate.executeWithoutResult(status -> {
                for (Map<String, String> row : rowsToApply) {
                    if (type == ImportType.GRAPH) {
                        applyGraph(row, operatorUserId);
                    } else {
                        applyInstruction(row, operatorUserId);
                    }
                }
            });
            String status = skipped > 0 ? "PARTIAL" : "SUCCESS";
            finish(batch, status, totalRows, validRows.size(), skipped, 0, errors);
            return getBatch(batch.getBatchId());
        } catch (Exception ex) {
            errors.add(new ImportErrorItem(0, null, "IMPORT_FAILED",
                    truncate(ex.getMessage() == null ? "导入失败" : ex.getMessage(), 500), "ERROR", null));
            finish(batch, "FAILED", totalRows, 0, skipped, 1, errors);
            return getBatch(batch.getBatchId());
        }
    }

    public KnowledgeViews.ImportBatchView getBatch(Long batchId) {
        KnowledgeImportBatch batch = batchMapper.selectById(batchId);
        if (batch == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "导入批次不存在");
        }
        List<KnowledgeViews.ImportErrorView> errors = errorMapper.selectList(
                        Wrappers.<KnowledgeImportError>lambdaQuery()
                                .eq(KnowledgeImportError::getBatchId, batchId)
                                .orderByAsc(KnowledgeImportError::getRowNo)
                                .orderByAsc(KnowledgeImportError::getErrorId))
                .stream().map(item -> new KnowledgeViews.ImportErrorView(item.getRowNo(), item.getColumnName(),
                        item.getErrorCode(), item.getErrorMessage(), item.getSeverity(), item.getRawData()))
                .toList();
        return new KnowledgeViews.ImportBatchView(batch.getBatchId(), batch.getImportType(),
                batch.getFileName(), batch.getFileHash(), batch.getTotalRows(), batch.getSuccessRows(),
                batch.getSkippedRows(), batch.getFailedRows(), batch.getStatus(), batch.getOperatorUserId(),
                batch.getErrorFileName(), batch.getStartedAt(), batch.getFinishedAt(), errors,
                batch.getRetryOfBatchId(), batch.getRetryCount() == null ? 0 : batch.getRetryCount(),
                batch.getFileContent() != null && batch.getFileContent().length > 0);
    }

    public String errorsCsv(Long batchId) {
        KnowledgeViews.ImportBatchView batch = getBatch(batchId);
        StringWriter writer = new StringWriter();
        try (CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                .setHeader("row_no", "column_name", "error_code", "error_message", "severity", "raw_data")
                .build())) {
            for (KnowledgeViews.ImportErrorView error : batch.errors()) {
                printer.printRecord(error.rowNo(), error.columnName(), error.errorCode(),
                        error.errorMessage(), error.severity(), error.rawData());
            }
        } catch (IOException ex) {
            throw new IllegalStateException("导出错误文件失败", ex);
        }
        return writer.toString();
    }

    // ------------------------------------------------------------------ 校验

    private Validation validate(ParsedSheet sheet, ImportType type, List<ImportErrorItem> errors) {
        if (sheet.rows().isEmpty()) {
            errors.add(new ImportErrorItem(1, null, "EMPTY_FILE", "文件没有数据行", "ERROR", null));
            return new Validation(List.of(), 0);
        }
        Set<String> required = type == ImportType.GRAPH
                ? Set.of("drug_generic_name", "ingredient_name")
                : Set.of("section_code", "content");
        for (String column : required) {
            if (!sheet.headers().contains(column)) {
                errors.add(new ImportErrorItem(1, column, "MISSING_COLUMN",
                        "缺少必需列：" + column, "ERROR", null));
            }
        }
        if (hasFatal(errors)) {
            return new Validation(List.of(), 0);
        }
        List<Map<String, String>> valid = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        int skipped = 0;
        for (RowData rowData : sheet.rows()) {
            Map<String, String> row = rowData.values();
            if (row.values().stream().allMatch(value -> value == null || value.isBlank())) {
                continue;
            }
            int rowNo = rowData.rowNo();
            List<ImportErrorItem> rowErrors = new ArrayList<>();
            String key = naturalKey(row, type);
            if (key != null && !seen.add(key)) {
                errors.add(new ImportErrorItem(rowNo, null, "DUPLICATE_IN_FILE",
                        "文件内重复行，已跳过：" + key, "WARNING", rawSummary(row)));
                skipped++;
                continue;
            }
            validateEnums(row, rowErrors, rowNo);
            if (type == ImportType.GRAPH) {
                validateGraph(row, rowErrors, rowNo);
            } else {
                validateInstruction(row, rowErrors, rowNo);
            }
            if (rowErrors.stream().anyMatch(item -> "ERROR".equals(item.severity()))) {
                errors.addAll(rowErrors);
            } else {
                valid.add(row);
            }
        }
        return new Validation(valid, skipped);
    }

    private void validateGraph(Map<String, String> row, List<ImportErrorItem> errors, int rowNo) {
        String drug = required(row, "drug_generic_name", errors, rowNo);
        String ingredient = required(row, "ingredient_name", errors, rowNo);
        String allergen = value(row, "allergen_name");
        String reviewStatus = defaultIfBlank(value(row, "review_status"), "PENDING");
        if (allergen != null) {
            if (value(row, "match_basis") == null) {
                errors.add(error(rowNo, "match_basis", "MISSING_FIELD", "存在过敏原时必须填写匹配依据"));
            }
            if ("APPROVED".equals(reviewStatus) && value(row, "source_name") == null) {
                errors.add(error(rowNo, "source_name", "SOURCE_REQUIRED",
                        "APPROVED 关系必须提供可追溯来源"));
            }
        }
        if (value(row, "category_code") != null && value(row, "category_name") == null) {
            errors.add(error(rowNo, "category_name", "MISSING_FIELD", "填写类别编码时必须填写类别名称"));
        }
        if (value(row, "reaction_code") != null && value(row, "reaction_name") == null) {
            errors.add(error(rowNo, "reaction_name", "MISSING_FIELD", "填写反应编码时必须填写反应名称"));
        }
        if (value(row, "source_name") != null && value(row, "source_type") == null) {
            errors.add(error(rowNo, "source_type", "MISSING_FIELD", "提供来源名称时必须填写来源类型"));
        }
        if ("APPROVED".equals(defaultIfBlank(value(row, "category_review_status"), "PENDING"))
                && value(row, "source_name") == null) {
            errors.add(error(rowNo, "source_name", "SOURCE_REQUIRED",
                    "APPROVED 类别关联必须提供可追溯来源"));
        }
        if ("APPROVED".equals(defaultIfBlank(value(row, "reaction_review_status"), "PENDING"))
                && value(row, "source_name") == null) {
            errors.add(error(rowNo, "source_name", "SOURCE_REQUIRED",
                    "APPROVED 反应关联必须提供可追溯来源"));
        }
    }

    private void validateInstruction(Map<String, String> row, List<ImportErrorItem> errors, int rowNo) {
        if (value(row, "drug_generic_name") == null && value(row, "drug_approval_no") == null) {
            errors.add(error(rowNo, "drug_generic_name", "MISSING_FIELD",
                    "说明书必须提供药品通用名或批准文号"));
        }
        String reviewStatus = defaultIfBlank(value(row, "review_status"), "PENDING");
        if ("APPROVED".equals(reviewStatus) && value(row, "source_name") == null) {
            errors.add(error(rowNo, "source_name", "SOURCE_REQUIRED",
                    "APPROVED 说明书必须提供可追溯来源"));
        }
    }

    private void validateEnums(Map<String, String> row, List<ImportErrorItem> errors, int rowNo) {
        checkEnum(row, "review_status", REVIEW_STATUSES, errors, rowNo);
        checkEnum(row, "category_review_status", REVIEW_STATUSES, errors, rowNo);
        checkEnum(row, "reaction_review_status", REVIEW_STATUSES, errors, rowNo);
        checkEnum(row, "match_type", MATCH_TYPES, errors, rowNo);
        checkEnum(row, "risk_level", RISK_LEVELS, errors, rowNo);
        checkEnum(row, "ingredient_type", INGREDIENT_TYPES, errors, rowNo);
        checkEnum(row, "ingredient_role", INGREDIENT_TYPES, errors, rowNo);
        checkEnum(row, "allergen_category", ALLERGEN_CATEGORIES, errors, rowNo);
        checkEnum(row, "source_type", SOURCE_TYPES, errors, rowNo);
        checkEnum(row, "source_verified_status", SOURCE_VERIFIED, errors, rowNo);
        checkEnum(row, "category_type", CATEGORY_TYPES, errors, rowNo);
        checkEnum(row, "reaction_type", REACTION_TYPES, errors, rowNo);
        checkEnum(row, "section_code", SECTION_CODES, errors, rowNo);
        checkInteger(row, "drug_status", errors, rowNo);
        checkInteger(row, "record_status", errors, rowNo);
        checkDate(row, "revision_date", errors, rowNo);
    }

    // ------------------------------------------------------------------ 写入

    private void applyGraph(Map<String, String> row, Long operatorUserId) {
        Drug drug = upsertDrug(row, operatorUserId);
        Ingredient ingredient = upsertIngredient(row, operatorUserId);
        upsertDrugIngredient(drug, ingredient, row, operatorUserId);

        KnowledgeSource source = upsertSource(row, operatorUserId);
        if (source != null) {
            upsertDrugSource(drug, source, row, operatorUserId);
            upsertIngredientSource(ingredient, source, row, operatorUserId);
        }

        DrugCategory category = null;
        if (value(row, "category_code") != null) {
            category = upsertCategory(row, operatorUserId);
            upsertIngredientCategory(ingredient, category, source, row, operatorUserId);
        }

        Allergen allergen = null;
        if (value(row, "allergen_name") != null) {
            allergen = upsertAllergen(row, operatorUserId);
            upsertRule(ingredient, allergen, source, row, operatorUserId);
        }

        if (value(row, "reaction_code") != null) {
            KnowledgeReaction reaction = upsertReaction(row, operatorUserId);
            if (allergen != null) {
                upsertAllergenReaction(allergen, reaction, source, row, operatorUserId);
            }
        }
    }

    private void applyInstruction(Map<String, String> row, Long operatorUserId) {
        Drug drug = findDrugForInstruction(row);
        if (drug == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品不存在：" + value(row, "drug_generic_name"));
        }
        KnowledgeSource source = upsertSource(row, operatorUserId);
        String section = value(row, "section_code");
        String version = defaultIfBlank(value(row, "label_version"), "unspecified");
        DrugInstruction instruction = instructionMapper.selectOne(Wrappers.<DrugInstruction>lambdaQuery()
                .eq(DrugInstruction::getDrugId, drug.getDrugId())
                .eq(DrugInstruction::getSectionCode, section)
                .eq(DrugInstruction::getLabelVersion, version));
        boolean insert = instruction == null;
        if (insert) {
            instruction = new DrugInstruction();
            instruction.setDrugId(drug.getDrugId());
            instruction.setSectionCode(section);
            instruction.setLabelVersion(version);
            instruction.setRecordStatus(1);
        }
        instruction.setSectionTitle(defaultIfBlank(value(row, "section_title"), section));
        instruction.setContent(value(row, "content"));
        instruction.setSourceId(source == null ? null : source.getSourceId());
        instruction.setReviewStatus(defaultIfBlank(value(row, "review_status"), "PENDING"));
        instruction.setRecordStatus(integer(row, "record_status", 1));
        if (insert) {
            instructionMapper.insert(instruction);
        } else {
            instructionMapper.updateById(instruction);
        }
        audit(operatorUserId, "INSTRUCTION", instruction.getInstructionId(),
                insert ? "INSERT" : "UPDATE", Map.of("drugId", drug.getDrugId(),
                        "sectionCode", section, "labelVersion", version));
    }

    private Drug upsertDrug(Map<String, String> row, Long operatorUserId) {
        String genericName = value(row, "drug_generic_name");
        String approvalNo = value(row, "drug_approval_no");
        Drug existing = null;
        if (approvalNo != null) {
            existing = drugMapper.selectOne(Wrappers.<Drug>lambdaQuery().eq(Drug::getApprovalNo, approvalNo));
            if (existing != null && !same(existing.getGenericName(), genericName)) {
                throw new BizException(ErrorCode.CONFLICT, "批准文号已对应其他通用名：" + approvalNo);
            }
        }
        if (existing == null) {
            List<Drug> candidates = drugMapper.selectList(Wrappers.<Drug>lambdaQuery()
                    .eq(Drug::getGenericName, genericName));
            existing = candidates.stream().filter(item -> same(item.getBrandName(), value(row, "drug_brand_name"))
                    && same(item.getDosageForm(), value(row, "drug_dosage_form"))
                    && same(item.getStrength(), value(row, "drug_strength"))).findFirst().orElse(null);
        }
        boolean insert = existing == null;
        Drug drug = insert ? new Drug() : existing;
        drug.setGenericName(genericName);
        setIfPresent(drug::setBrandName, value(row, "drug_brand_name"));
        setIfPresent(drug::setDosageForm, value(row, "drug_dosage_form"));
        setIfPresent(drug::setStrength, value(row, "drug_strength"));
        setIfPresent(drug::setManufacturer, value(row, "drug_manufacturer"));
        setIfPresent(drug::setApprovalNo, approvalNo);
        setIfPresent(drug::setLabelVersion, value(row, "label_version"));
        if (insert) {
            drug.setRegionCode(defaultIfBlank(value(row, "drug_region_code"), "CN"));
            drug.setDrugStatus(integer(row, "drug_status", 1));
            drugMapper.insert(drug);
        } else {
            if (value(row, "drug_region_code") != null) {
                drug.setRegionCode(value(row, "drug_region_code"));
            }
            if (value(row, "drug_status") != null) {
                drug.setDrugStatus(integer(row, "drug_status", 1));
            }
            drugMapper.updateById(drug);
        }
        audit(operatorUserId, "DRUG", drug.getDrugId(), insert ? "INSERT" : "UPDATE",
                Map.of("genericName", genericName, "approvalNo", approvalNo == null ? "" : approvalNo));
        return drug;
    }

    private Ingredient upsertIngredient(Map<String, String> row, Long operatorUserId) {
        String name = value(row, "ingredient_name");
        Ingredient ingredient = ingredientMapper.selectOne(Wrappers.<Ingredient>lambdaQuery()
                .eq(Ingredient::getStandardName, name));
        boolean insert = ingredient == null;
        if (insert) {
            ingredient = new Ingredient();
            ingredient.setStandardName(name);
            ingredient.setIngredientType(defaultIfBlank(value(row, "ingredient_type"), "ACTIVE"));
            ingredient.setRecordStatus(1);
        }
        setIfPresent(ingredient::setEnglishName, value(row, "ingredient_english_name"));
        setIfPresent(ingredient::setDescription, value(row, "ingredient_description"));
        if (value(row, "ingredient_type") != null) {
            ingredient.setIngredientType(value(row, "ingredient_type"));
        }
        if (value(row, "record_status") != null) {
            ingredient.setRecordStatus(integer(row, "record_status", 1));
        }
        if (insert) {
            ingredientMapper.insert(ingredient);
        } else {
            ingredientMapper.updateById(ingredient);
        }
        audit(operatorUserId, "INGREDIENT", ingredient.getIngredientId(),
                insert ? "INSERT" : "UPDATE", Map.of("standardName", name));
        return ingredient;
    }

    private void upsertDrugIngredient(Drug drug, Ingredient ingredient, Map<String, String> row,
                                      Long operatorUserId) {
        DrugIngredient link = drugIngredientMapper.selectOne(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drug.getDrugId())
                .eq(DrugIngredient::getIngredientId, ingredient.getIngredientId()));
        boolean insert = link == null;
        if (insert) {
            link = new DrugIngredient();
            link.setDrugId(drug.getDrugId());
            link.setIngredientId(ingredient.getIngredientId());
        }
        link.setIngredientRole(defaultIfBlank(value(row, "ingredient_role"), "ACTIVE"));
        setIfPresent(link::setContentDesc, value(row, "content_desc"));
        link.setSortNo(integer(row, "sort_no", 0));
        if (insert) {
            drugIngredientMapper.insert(link);
        } else {
            drugIngredientMapper.updateById(link);
        }
        audit(operatorUserId, "DRUG_INGREDIENT", link.getDrugIngredientId(),
                insert ? "INSERT" : "UPDATE", Map.of("drugId", drug.getDrugId(),
                        "ingredientId", ingredient.getIngredientId()));
    }

    private DrugCategory upsertCategory(Map<String, String> row, Long operatorUserId) {
        String code = value(row, "category_code");
        DrugCategory category = categoryMapper.selectOne(Wrappers.<DrugCategory>lambdaQuery()
                .eq(DrugCategory::getCategoryCode, code));
        boolean insert = category == null;
        if (insert) {
            category = new DrugCategory();
            category.setCategoryCode(code);
            category.setRecordStatus(1);
        }
        category.setCategoryName(value(row, "category_name"));
        category.setCategoryType(defaultIfBlank(value(row, "category_type"), "PHARMACOLOGIC"));
        setIfPresent(category::setDescription, value(row, "category_description"));
        if (insert) {
            categoryMapper.insert(category);
        } else {
            categoryMapper.updateById(category);
        }
        audit(operatorUserId, "CATEGORY", category.getCategoryId(),
                insert ? "INSERT" : "UPDATE", Map.of("categoryCode", code));
        return category;
    }

    private void upsertIngredientCategory(Ingredient ingredient, DrugCategory category,
                                          KnowledgeSource source, Map<String, String> row,
                                          Long operatorUserId) {
        IngredientCategory link = ingredientCategoryMapper.selectOne(Wrappers.<IngredientCategory>lambdaQuery()
                .eq(IngredientCategory::getIngredientId, ingredient.getIngredientId())
                .eq(IngredientCategory::getCategoryId, category.getCategoryId()));
        boolean insert = link == null;
        if (insert) {
            link = new IngredientCategory();
            link.setIngredientId(ingredient.getIngredientId());
            link.setCategoryId(category.getCategoryId());
        }
        link.setIsPrimary("1".equals(value(row, "category_is_primary")) ? 1 : 0);
        link.setSourceId(source == null ? null : source.getSourceId());
        link.setReviewStatus(defaultIfBlank(value(row, "category_review_status"), "PENDING"));
        if (insert) {
            ingredientCategoryMapper.insert(link);
        } else {
            ingredientCategoryMapper.updateById(link);
        }
        audit(operatorUserId, "INGREDIENT_CATEGORY", link.getIngredientCategoryId(),
                insert ? "INSERT" : "UPDATE", Map.of("ingredientId", ingredient.getIngredientId(),
                        "categoryId", category.getCategoryId()));
    }

    private Allergen upsertAllergen(Map<String, String> row, Long operatorUserId) {
        String name = value(row, "allergen_name");
        Allergen allergen = allergenMapper.selectOne(Wrappers.<Allergen>lambdaQuery()
                .eq(Allergen::getStandardName, name));
        boolean insert = allergen == null;
        if (insert) {
            allergen = new Allergen();
            allergen.setStandardName(name);
            allergen.setRecordStatus(1);
        }
        if (value(row, "allergen_category") != null) {
            allergen.setCategoryCode(value(row, "allergen_category"));
        } else if (insert) {
            allergen.setCategoryCode("DRUG");
        }
        setIfPresent(allergen::setDescription, value(row, "allergen_description"));
        setIfPresent(allergen::setRiskNote, value(row, "allergen_risk_note"));
        if (value(row, "allergen_status") != null) {
            allergen.setRecordStatus(integer(row, "allergen_status", 1));
        }
        if (insert) {
            allergenMapper.insert(allergen);
        } else {
            allergenMapper.updateById(allergen);
        }
        audit(operatorUserId, "ALLERGEN", allergen.getAllergenId(),
                insert ? "INSERT" : "UPDATE", Map.of("standardName", name));
        return allergen;
    }

    private KnowledgeSource upsertSource(Map<String, String> row, Long operatorUserId) {
        String sourceName = value(row, "source_name");
        if (sourceName == null) {
            return null;
        }
        String documentTitle = value(row, "document_title");
        String publisher = value(row, "source_publisher");
        List<KnowledgeSource> candidates = sourceMapper.selectList(Wrappers.<KnowledgeSource>lambdaQuery()
                .eq(KnowledgeSource::getSourceName, sourceName));
        KnowledgeSource source = candidates.stream()
                .filter(item -> same(item.getDocumentTitle(), documentTitle)
                        && same(item.getPublisher(), publisher))
                .findFirst().orElse(null);
        boolean insert = source == null;
        if (insert) {
            source = new KnowledgeSource();
            source.setSourceName(sourceName);
            source.setSourceType(defaultIfBlank(value(row, "source_type"), "OTHER"));
            source.setSourceStatus(1);
            source.setRetrievedAt(LocalDateTime.now());
            source.setCreatedBy(operatorUserId);
        }
        setIfPresent(source::setPublisher, publisher);
        setIfPresent(source::setSourceUrl, value(row, "source_url"));
        setIfPresent(source::setDocumentTitle, documentTitle);
        setIfPresent(source::setDocumentNo, value(row, "document_no"));
        setIfPresent(source::setLicenseNote, value(row, "license_note"));
        if (value(row, "source_type") != null) {
            source.setSourceType(value(row, "source_type"));
        }
        LocalDate revisionDate = date(row, "revision_date");
        if (revisionDate != null) {
            source.setRevisionDate(revisionDate);
        }
        if (insert) {
            sourceMapper.insert(source);
        } else {
            sourceMapper.updateById(source);
        }
        audit(operatorUserId, "SOURCE", source.getSourceId(),
                insert ? "INSERT" : "UPDATE", Map.of("sourceName", sourceName));
        return source;
    }

    private void upsertDrugSource(Drug drug, KnowledgeSource source, Map<String, String> row,
                                  Long operatorUserId) {
        DrugSource link = drugSourceMapper.selectOne(Wrappers.<DrugSource>lambdaQuery()
                .eq(DrugSource::getDrugId, drug.getDrugId())
                .eq(DrugSource::getSourceId, source.getSourceId()));
        boolean insert = link == null;
        if (insert) {
            link = new DrugSource();
            link.setDrugId(drug.getDrugId());
            link.setSourceId(source.getSourceId());
            link.setIsPrimary(0);
            link.setVerifiedStatus(defaultIfBlank(value(row, "source_verified_status"), "PENDING"));
        } else if (value(row, "source_verified_status") != null) {
            link.setVerifiedStatus(value(row, "source_verified_status"));
        }
        setIfPresent(link::setSourceItemRef, value(row, "source_item_ref"));
        if (insert) {
            drugSourceMapper.insert(link);
        } else {
            drugSourceMapper.updateById(link);
        }
        audit(operatorUserId, "DRUG_SOURCE", link.getDrugSourceId(),
                insert ? "INSERT" : "UPDATE", Map.of("drugId", drug.getDrugId(),
                        "sourceId", source.getSourceId()));
    }

    private void upsertIngredientSource(Ingredient ingredient, KnowledgeSource source,
                                        Map<String, String> row, Long operatorUserId) {
        IngredientSource link = ingredientSourceMapper.selectOne(Wrappers.<IngredientSource>lambdaQuery()
                .eq(IngredientSource::getIngredientId, ingredient.getIngredientId())
                .eq(IngredientSource::getSourceId, source.getSourceId()));
        boolean insert = link == null;
        if (insert) {
            link = new IngredientSource();
            link.setIngredientId(ingredient.getIngredientId());
            link.setSourceId(source.getSourceId());
            link.setIsPrimary(0);
            link.setVerifiedStatus(defaultIfBlank(value(row, "source_verified_status"), "PENDING"));
        } else if (value(row, "source_verified_status") != null) {
            link.setVerifiedStatus(value(row, "source_verified_status"));
        }
        setIfPresent(link::setSourceItemRef, value(row, "source_item_ref"));
        if (insert) {
            ingredientSourceMapper.insert(link);
        } else {
            ingredientSourceMapper.updateById(link);
        }
        audit(operatorUserId, "INGREDIENT_SOURCE", link.getIngredientSourceId(),
                insert ? "INSERT" : "UPDATE", Map.of("ingredientId", ingredient.getIngredientId(),
                        "sourceId", source.getSourceId()));
    }

    private void upsertRule(Ingredient ingredient, Allergen allergen, KnowledgeSource source,
                            Map<String, String> row, Long operatorUserId) {
        String matchType = defaultIfBlank(value(row, "match_type"), "DIRECT");
        IngredientAllergen rule = ingredientAllergenMapper.selectOne(Wrappers.<IngredientAllergen>lambdaQuery()
                .eq(IngredientAllergen::getIngredientId, ingredient.getIngredientId())
                .eq(IngredientAllergen::getAllergenId, allergen.getAllergenId())
                .eq(IngredientAllergen::getMatchType, matchType));
        String reviewStatus = defaultIfBlank(value(row, "review_status"), "PENDING");
        boolean insert = rule == null;
        if (!insert && "APPROVED".equals(rule.getReviewStatus()) && !"APPROVED".equals(reviewStatus)) {
            // 已审核的正式规则不允许被导入静默降级
            return;
        }
        if (insert) {
            rule = new IngredientAllergen();
            rule.setIngredientId(ingredient.getIngredientId());
            rule.setAllergenId(allergen.getAllergenId());
            rule.setMatchType(matchType);
        }
        rule.setRiskLevel(defaultIfBlank(value(row, "risk_level"), "UNKNOWN"));
        rule.setMatchBasis(value(row, "match_basis"));
        rule.setSourceId(source == null ? null : source.getSourceId());
        rule.setReviewStatus(reviewStatus);
        if ("APPROVED".equals(reviewStatus) || "REJECTED".equals(reviewStatus)) {
            rule.setReviewedBy(operatorUserId);
            rule.setReviewedAt(LocalDateTime.now());
        }
        if (insert) {
            ingredientAllergenMapper.insert(rule);
        } else {
            ingredientAllergenMapper.updateById(rule);
        }
        audit(operatorUserId, "RULE", rule.getRelationId(), insert ? "INSERT" : "UPDATE",
                Map.of("ingredientId", ingredient.getIngredientId(),
                        "allergenId", allergen.getAllergenId(), "matchType", matchType,
                        "reviewStatus", reviewStatus));
    }

    private KnowledgeReaction upsertReaction(Map<String, String> row, Long operatorUserId) {
        String code = value(row, "reaction_code");
        KnowledgeReaction reaction = reactionMapper.selectOne(Wrappers.<KnowledgeReaction>lambdaQuery()
                .eq(KnowledgeReaction::getReactionCode, code));
        boolean insert = reaction == null;
        if (insert) {
            reaction = new KnowledgeReaction();
            reaction.setReactionCode(code);
            reaction.setRecordStatus(1);
        }
        reaction.setReactionName(value(row, "reaction_name"));
        reaction.setReactionType(defaultIfBlank(value(row, "reaction_type"), "OTHER"));
        reaction.setSeverityCode(defaultIfBlank(value(row, "reaction_severity"), "UNKNOWN"));
        setIfPresent(reaction::setDescription, value(row, "reaction_description"));
        if (insert) {
            reactionMapper.insert(reaction);
        } else {
            reactionMapper.updateById(reaction);
        }
        audit(operatorUserId, "REACTION", reaction.getReactionId(),
                insert ? "INSERT" : "UPDATE", Map.of("reactionCode", code));
        return reaction;
    }

    private void upsertAllergenReaction(Allergen allergen, KnowledgeReaction reaction,
                                        KnowledgeSource source, Map<String, String> row,
                                        Long operatorUserId) {
        String relationType = defaultIfBlank(value(row, "reaction_relation_type"), "ASSOCIATED");
        AllergenReaction link = allergenReactionMapper.selectOne(Wrappers.<AllergenReaction>lambdaQuery()
                .eq(AllergenReaction::getAllergenId, allergen.getAllergenId())
                .eq(AllergenReaction::getReactionId, reaction.getReactionId())
                .eq(AllergenReaction::getRelationType, relationType));
        boolean insert = link == null;
        if (insert) {
            link = new AllergenReaction();
            link.setAllergenId(allergen.getAllergenId());
            link.setReactionId(reaction.getReactionId());
            link.setRelationType(relationType);
        }
        link.setSourceId(source == null ? null : source.getSourceId());
        link.setReviewStatus(defaultIfBlank(value(row, "reaction_review_status"), "PENDING"));
        if (insert) {
            allergenReactionMapper.insert(link);
        } else {
            allergenReactionMapper.updateById(link);
        }
        audit(operatorUserId, "ALLERGEN_REACTION", link.getAllergenReactionId(),
                insert ? "INSERT" : "UPDATE", Map.of("allergenId", allergen.getAllergenId(),
                        "reactionId", reaction.getReactionId()));
    }

    private Drug findDrugForInstruction(Map<String, String> row) {
        String approvalNo = value(row, "drug_approval_no");
        if (approvalNo != null) {
            Drug drug = drugMapper.selectOne(Wrappers.<Drug>lambdaQuery().eq(Drug::getApprovalNo, approvalNo));
            if (drug != null) {
                return drug;
            }
        }
        String genericName = value(row, "drug_generic_name");
        if (genericName == null) {
            return null;
        }
        List<Drug> candidates = drugMapper.selectList(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getGenericName, genericName));
        if (candidates.size() == 1) {
            return candidates.get(0);
        }
        return candidates.stream().filter(item -> same(item.getBrandName(), value(row, "drug_brand_name")))
                .findFirst().orElse(candidates.isEmpty() ? null : candidates.get(0));
    }

    // ------------------------------------------------------------------ 批次/错误

    private void finish(KnowledgeImportBatch batch, String status, int total, int success,
                        int skipped, int failed, List<ImportErrorItem> errors) {
        batch.setStatus(status);
        batch.setTotalRows(total);
        batch.setSuccessRows(success);
        batch.setSkippedRows(skipped);
        batch.setFailedRows((int) errors.stream().filter(item -> "ERROR".equals(item.severity()))
                .map(ImportErrorItem::rowNo).distinct().count());
        batch.setFinishedAt(LocalDateTime.now());
        batch.setErrorFileName(errors.isEmpty() ? null : "batch-" + batch.getBatchId() + "-errors.csv");
        batchMapper.updateById(batch);
        for (ImportErrorItem error : errors) {
            KnowledgeImportError item = new KnowledgeImportError();
            item.setBatchId(batch.getBatchId());
            item.setRowNo(error.rowNo());
            item.setColumnName(error.columnName());
            item.setErrorCode(error.errorCode());
            item.setErrorMessage(truncate(error.message(), 500));
            item.setSeverity(error.severity());
            item.setRawData(truncate(error.rawData(), 2000));
            errorMapper.insert(item);
        }
    }

    private void audit(Long operatorUserId, String entityType, Long entityId, String operation,
                       Map<String, Object> after) {
        if (operatorUserId == null) {
            return;
        }
        try {
            KnowledgeAuditLog log = new KnowledgeAuditLog();
            log.setOperatorUserId(operatorUserId);
            log.setEntityType(entityType);
            log.setEntityId(entityId == null ? 0L : entityId);
            log.setOperationType(operation);
            log.setAfterData(objectMapper.writeValueAsString(after));
            log.setChangeReason("知识数据导入");
            auditMapper.insert(log);
        } catch (Exception ignored) {
            // 审计失败不阻断导入；审计表由数据库保证
        }
    }

    // ------------------------------------------------------------------ 解析/工具

    private ParsedSheet parse(byte[] bytes, String fileName) throws IOException {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
            return parseExcel(bytes);
        }
        return parseCsv(bytes);
    }

    private ParsedSheet parseCsv(byte[] bytes) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true).setTrim(true).build();
        try (CSVParser parser = CSVParser.parse(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8, format)) {
            List<String> headers = parser.getHeaderNames().stream().map(this::normalizeHeader).toList();
            List<RowData> rows = new ArrayList<>();
            int rowNo = 1;
            for (CSVRecord record : parser) {
                rowNo++;
                Map<String, String> values = new LinkedHashMap<>();
                for (int i = 0; i < headers.size(); i++) {
                    values.put(headers.get(i), i < record.size() ? clean(record.get(i)) : null);
                }
                rows.add(new RowData(rowNo, values));
            }
            return new ParsedSheet(headers, rows);
        }
    }

    private ParsedSheet parseExcel(byte[] bytes) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new BizException(ErrorCode.VALIDATION, "Excel 缺少表头");
            }
            List<String> headers = new ArrayList<>();
            for (int i = 0; i < headerRow.getLastCellNum(); i++) {
                headers.add(normalizeHeader(formatter.formatCellValue(headerRow.getCell(i))));
            }
            List<RowData> rows = new ArrayList<>();
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                Map<String, String> values = new LinkedHashMap<>();
                for (int c = 0; c < headers.size(); c++) {
                    values.put(headers.get(c), clean(formatter.formatCellValue(row.getCell(c))));
                }
                rows.add(new RowData(r + 1, values));
            }
            return new ParsedSheet(headers, rows);
        }
    }

    private String normalizeHeader(String header) {
        if (header == null) {
            return "";
        }
        return header.replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\-]+", "_");
    }

    private String naturalKey(Map<String, String> row, ImportType type) {
        if (type == ImportType.GRAPH) {
            return value(row, "drug_approval_no") != null
                    ? "DRUG:" + value(row, "drug_approval_no") + "|" + value(row, "ingredient_name")
                    : "DRUG:" + value(row, "drug_generic_name") + "|" + value(row, "ingredient_name");
        }
        return "INSTRUCTION:" + value(row, "drug_approval_no") + "|" + value(row, "drug_generic_name")
                + "|" + value(row, "section_code") + "|" + defaultIfBlank(value(row, "label_version"), "unspecified");
    }

    private String required(Map<String, String> row, String key, List<ImportErrorItem> errors, int rowNo) {
        String value = value(row, key);
        if (value == null) {
            errors.add(error(rowNo, key, "MISSING_FIELD", "缺少必填字段：" + key));
        }
        return value;
    }

    private void checkEnum(Map<String, String> row, String key, Set<String> allowed,
                           List<ImportErrorItem> errors, int rowNo) {
        String value = value(row, key);
        if (value != null && !allowed.contains(value)) {
            errors.add(error(rowNo, key, "INVALID_ENUM", "非法值：" + value));
        }
    }

    private void checkInteger(Map<String, String> row, String key, List<ImportErrorItem> errors, int rowNo) {
        String value = value(row, key);
        if (value == null) {
            return;
        }
        try {
            Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            errors.add(error(rowNo, key, "INVALID_NUMBER", "必须为整数：" + value));
        }
    }

    private void checkDate(Map<String, String> row, String key, List<ImportErrorItem> errors, int rowNo) {
        String value = value(row, key);
        if (value == null) {
            return;
        }
        try {
            LocalDate.parse(value);
        } catch (DateTimeParseException ex) {
            errors.add(error(rowNo, key, "INVALID_DATE", "日期格式应为 yyyy-MM-dd：" + value));
        }
    }

    private ImportErrorItem error(int rowNo, String column, String code, String message) {
        return new ImportErrorItem(rowNo, column, code, message, "ERROR", null);
    }

    private boolean hasFatal(List<ImportErrorItem> errors) {
        return errors.stream().anyMatch(item -> "ERROR".equals(item.severity()));
    }

    private String value(Map<String, String> row, String key) {
        String value = row.get(key);
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String clean(String value) {
        return value == null ? null : value.replace("\uFEFF", "").trim();
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private int integer(Map<String, String> row, String key, int defaultValue) {
        String value = value(row, key);
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    private LocalDate date(Map<String, String> row, String key) {
        String value = value(row, key);
        return value == null ? null : LocalDate.parse(value);
    }

    private boolean same(String a, String b) {
        return Objects.equals(a == null ? null : a.trim(), b == null ? null : b.trim());
    }

    private void setIfPresent(java.util.function.Consumer<String> setter, String value) {
        if (value != null) {
            setter.accept(value);
        }
    }

    private String rawSummary(Map<String, String> row) {
        return truncate(row.toString(), 2000);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception ex) {
            return "unknown";
        }
    }

    private record ParsedSheet(List<String> headers, List<RowData> rows) {
    }

    private record RowData(int rowNo, Map<String, String> values) {
    }

    private record Validation(List<Map<String, String>> validRows, int skippedRows) {
    }

    private record ImportErrorItem(int rowNo, String columnName, String errorCode,
                                   String message, String severity, String rawData) {
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
