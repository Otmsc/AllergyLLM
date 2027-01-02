package com.allergyllm.platform.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.admin.dto.AdminAllergenView;
import com.allergyllm.platform.admin.dto.AdminDrugView;
import com.allergyllm.platform.admin.dto.AdminIngredientView;
import com.allergyllm.platform.admin.dto.AdminRuleView;
import com.allergyllm.platform.admin.dto.AllergenUpsertRequest;
import com.allergyllm.platform.admin.dto.DrugIngredientAddRequest;
import com.allergyllm.platform.admin.dto.DrugIngredientLinkView;
import com.allergyllm.platform.admin.dto.DrugUpsertRequest;
import com.allergyllm.platform.admin.dto.ExternalDrugView;
import com.allergyllm.platform.admin.dto.ExternalImportRequest;
import com.allergyllm.platform.admin.dto.ExternalImportResult;
import com.allergyllm.platform.admin.dto.ExternalPreviewView;
import com.allergyllm.platform.admin.dto.IngredientUpsertRequest;
import com.allergyllm.platform.admin.dto.RuleCreateRequest;
import com.allergyllm.platform.admin.dto.RuleReviewRequest;
import com.allergyllm.platform.admin.dto.RuleRevertRequest;
import com.allergyllm.platform.admin.dto.RuleEvidenceRequest;
import com.allergyllm.platform.admin.dto.RuleAiPreReviewView;
import com.allergyllm.platform.admin.dto.SourceLinkRequest;
import com.allergyllm.platform.admin.dto.SourceLinkView;
import com.allergyllm.platform.admin.dto.SourceUpsertRequest;
import com.allergyllm.platform.admin.dto.SourceView;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.DrugAlias;
import com.allergyllm.platform.knowledge.DrugIngredient;
import com.allergyllm.platform.knowledge.DrugIngestionService;
import com.allergyllm.platform.knowledge.DrugSource;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.knowledge.RuleAiPreReview;
import com.allergyllm.platform.kg.IngredientSource;
import com.allergyllm.platform.knowledge.external.ExternalDrugFetcher;
import com.allergyllm.platform.knowledge.external.FetchedDrug;
import com.allergyllm.platform.mapper.AllergenAliasMapper;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.DrugAliasMapper;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.DrugSourceMapper;
import com.allergyllm.platform.mapper.IngredientAliasMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.RuleAiPreReviewMapper;
import com.allergyllm.platform.mapper.KnowledgeAuditLogMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.rag.AllergenAlias;
import com.allergyllm.platform.rag.IngredientAlias;
import com.allergyllm.platform.user.SysUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 管理端知识库维护：药品、成分、过敏原（含别名）、知识来源、药品/成分来源关联、
 * 药品-成分关联、成分-过敏原规则审核，以及外部候选药品的预览与显式导入。
 * 所有写操作都会写入 knowledge_audit_log 审计日志。
 */
@Service
public class AdminKnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(AdminKnowledgeService.class);
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_ALIASES = 20;
    private static final int ALIAS_MAX_LEN = 100;

    private static final Set<String> MATCH_TYPES = Set.of("DIRECT", "CROSS_REACTIVITY", "RELATED", "UNCERTAIN");
    private static final Set<String> RISK_LEVELS = Set.of("HIGH", "MEDIUM", "LOW", "UNKNOWN");
    private static final Set<String> REVIEW_STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");
    private static final Set<String> RULE_SOURCE_STATUSES = Set.of("VERIFIED", "PENDING", "REJECTED", "UNVERIFIED");
    private static final Set<String> INGREDIENT_ROLES = Set.of("ACTIVE", "EXCIPIENT");
    private static final Set<String> INGREDIENT_TYPES = Set.of("ACTIVE", "EXCIPIENT");
    private static final Set<String> ALLERGEN_CATEGORIES = Set.of("DRUG", "FOOD", "OTHER");
    private static final Set<String> SOURCE_TYPES = Set.of("REGULATORY_LABEL", "OFFICIAL_DATABASE",
            "PUBLIC_DATABASE", "MANUAL_REVIEW", "OTHER");
    private static final Set<String> SOURCE_VERIFIED = Set.of("PENDING", "VERIFIED", "REJECTED");
    private static final String EXTERNAL_SOURCE_NAME = "openFDA Drug Label API";
    private static final String EXTERNAL_SOURCE_URL = "https://api.fda.gov/drug/label.json";
    private static final String EXTERNAL_SOURCE_PUBLISHER = "U.S. Food and Drug Administration (openFDA)";

    private final DrugMapper drugMapper;
    private final IngredientMapper ingredientMapper;
    private final AllergenMapper allergenMapper;
    private final DrugIngredientMapper drugIngredientMapper;
    private final IngredientAllergenMapper ingredientAllergenMapper;
    private final KnowledgeSourceMapper knowledgeSourceMapper;
    private final DrugAliasMapper drugAliasMapper;
    private final IngredientAliasMapper ingredientAliasMapper;
    private final AllergenAliasMapper allergenAliasMapper;
    private final DrugSourceMapper drugSourceMapper;
    private final IngredientSourceMapper ingredientSourceMapper;
    private final DrugIngestionService drugIngestionService;
    private final ExternalDrugFetcher externalDrugFetcher;
    private final boolean externalDrugImportEnabled;
    private final SysUserMapper userMapper;
    private final KnowledgeAuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;
    private final RuleAiPreReviewMapper preReviewMapper;
    private final RuleAiPreReviewService preReviewService;

    public AdminKnowledgeService(DrugMapper drugMapper, IngredientMapper ingredientMapper,
                                 AllergenMapper allergenMapper, DrugIngredientMapper drugIngredientMapper,
                                 IngredientAllergenMapper ingredientAllergenMapper,
                                 KnowledgeSourceMapper knowledgeSourceMapper,
                                 DrugAliasMapper drugAliasMapper,
                                 IngredientAliasMapper ingredientAliasMapper,
                                 AllergenAliasMapper allergenAliasMapper,
                                 DrugSourceMapper drugSourceMapper,
                                 IngredientSourceMapper ingredientSourceMapper,
                                 DrugIngestionService drugIngestionService,
                                 ExternalDrugFetcher externalDrugFetcher,
                                 @Value("${app.knowledge.external-drug.enabled:false}")
                                 boolean externalDrugImportEnabled,
                                 SysUserMapper userMapper,
                                 KnowledgeAuditLogMapper auditLogMapper, ObjectMapper objectMapper,
                                 RuleAiPreReviewMapper preReviewMapper,
                                 RuleAiPreReviewService preReviewService) {
        this.drugMapper = drugMapper;
        this.ingredientMapper = ingredientMapper;
        this.allergenMapper = allergenMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.ingredientAllergenMapper = ingredientAllergenMapper;
        this.knowledgeSourceMapper = knowledgeSourceMapper;
        this.drugAliasMapper = drugAliasMapper;
        this.ingredientAliasMapper = ingredientAliasMapper;
        this.allergenAliasMapper = allergenAliasMapper;
        this.drugSourceMapper = drugSourceMapper;
        this.ingredientSourceMapper = ingredientSourceMapper;
        this.drugIngestionService = drugIngestionService;
        this.externalDrugFetcher = externalDrugFetcher;
        this.externalDrugImportEnabled = externalDrugImportEnabled;
        this.userMapper = userMapper;
        this.auditLogMapper = auditLogMapper;
        this.objectMapper = objectMapper;
        this.preReviewMapper = preReviewMapper;
        this.preReviewService = preReviewService;
    }

    // ------------------------------ 药品 --------------------------------------

    public PageView<AdminDrugView> listDrugs(String keyword, int page, int size) {
        return listDrugs(keyword, "ALL", page, size);
    }

    /**
     * 管理端药品分页。scope=LOCAL 时与用户端常见药品（本地药品库）完全同口径：
     * 有效（drug_status=1）且图片非空、非占位图；中文/本地药品优先，其后按录入时间倒序。
     * scope=ALL 时查看全部入库药品（含停用、缺图/占位图药品）。
     */
    public PageView<AdminDrugView> listDrugs(String keyword, String scope, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();
        String normalizedScope = normalizeDrugScope(scope);
        boolean local = "LOCAL".equals(normalizedScope);

        List<Long> aliasDrugIds = kw.isEmpty() ? List.of() : drugAliasMapper.selectList(
                        Wrappers.<DrugAlias>lambdaQuery().like(DrugAlias::getAliasName, kw))
                .stream().map(DrugAlias::getDrugId).distinct().toList();

        QueryWrapper<Drug> wrapper = new QueryWrapper<>();
        wrapper.eq(local, "drug_status", 1)
                .isNotNull(local, "image_url")
                .apply(local, "TRIM(image_url) <> ''")
                .apply(local, "image_url NOT LIKE '%placeholder%'");
        if (!kw.isEmpty()) {
            wrapper.and(w -> {
                w.like("generic_name", kw)
                        .or().like("brand_name", kw)
                        .or().like("approval_no", kw)
                        .or().like("manufacturer", kw);
                if (!aliasDrugIds.isEmpty()) {
                    w.or().in("drug_id", aliasDrugIds);
                }
            });
        }
        if (local) {
            wrapper.orderByAsc("CASE WHEN region_code = 'CN' OR label_version IS NULL "
                            + "OR label_version NOT LIKE 'openFDA%' THEN 0 ELSE 1 END")
                    .orderByDesc("created_at")
                    .orderByAsc("drug_id");
        } else {
            wrapper.orderByDesc("drug_id");
        }

        IPage<Drug> result = drugMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);

        Map<Long, Long> counts = countDrugIngredients(result.getRecords().stream()
                .map(Drug::getDrugId).toList());
        Map<Long, List<String>> aliases = loadDrugAliases(result.getRecords().stream()
                .map(Drug::getDrugId).toList());
        List<AdminDrugView> items = result.getRecords().stream()
                .map(drug -> AdminDrugView.of(drug, counts.getOrDefault(drug.getDrugId(), 0L),
                        aliases.getOrDefault(drug.getDrugId(), List.of())))
                .toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    private String normalizeDrugScope(String scope) {
        if (scope == null || scope.isBlank()) {
            return "ALL";
        }
        String normalized = scope.trim().toUpperCase(Locale.ROOT);
        if (!"LOCAL".equals(normalized) && !"ALL".equals(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, "scope 取值不合法");
        }
        return normalized;
    }

    @Transactional
    public AdminDrugView createDrug(Long operatorUserId, DrugUpsertRequest request) {
        String approvalNo = trimToNull(request.approvalNo());
        if (approvalNo != null && drugMapper.selectCount(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getApprovalNo, approvalNo)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "批准文号已存在");
        }
        List<String> aliases = normalizeAliases(request.aliases(), request.genericName(), 150);
        Drug drug = new Drug();
        applyFields(drug, request);
        drug.setRegionCode(trimToNull(request.regionCode()) == null ? "CN" : request.regionCode().trim());
        drug.setDrugStatus(request.drugStatus() == null ? 1 : request.drugStatus());
        drugMapper.insert(drug);
        applyDrugAliases(operatorUserId, drug.getDrugId(), aliases);
        audit(operatorUserId, "DRUG", drug.getDrugId(), "INSERT", null, drug, "新建药品");
        Drug saved = drugMapper.selectById(drug.getDrugId());
        return AdminDrugView.of(saved == null ? drug : saved, 0,
                aliases == null ? List.of() : aliases);
    }

    @Transactional
    public AdminDrugView updateDrug(Long operatorUserId, Long drugId, DrugUpsertRequest request) {
        Drug drug = requireDrug(drugId);
        String approvalNo = trimToNull(request.approvalNo());
        if (approvalNo != null && drugMapper.selectCount(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getApprovalNo, approvalNo)
                .ne(Drug::getDrugId, drugId)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "批准文号已被其他药品使用");
        }
        List<String> aliases = normalizeAliases(request.aliases(), request.genericName(), 150);
        String beforeJson = toJson(drug);
        applyFields(drug, request);
        if (trimToNull(request.regionCode()) != null) {
            drug.setRegionCode(request.regionCode().trim());
        }
        if (request.drugStatus() != null) {
            drug.setDrugStatus(request.drugStatus());
        }
        drugMapper.updateById(drug);
        List<String> afterAliases = applyDrugAliases(operatorUserId, drugId, aliases);
        auditJson(operatorUserId, "DRUG", drugId, "UPDATE", beforeJson, drug, "编辑药品");
        Drug saved = drugMapper.selectById(drugId);
        long count = countDrugIngredients(List.of(drugId)).getOrDefault(drugId, 0L);
        return AdminDrugView.of(saved == null ? drug : saved, count, afterAliases);
    }

    private void applyFields(Drug drug, DrugUpsertRequest request) {
        drug.setGenericName(trimToNull(request.genericName()));
        drug.setBrandName(trimToNull(request.brandName()));
        drug.setFullName(trimToNull(request.fullName()));
        drug.setEnglishName(trimToNull(request.englishName()));
        drug.setManufacturer(trimToNull(request.manufacturer()));
        drug.setApprovalNo(trimToNull(request.approvalNo()));
        drug.setDosageForm(trimToNull(request.dosageForm()));
        drug.setStrength(trimToNull(request.strength()));
        drug.setImageUrl(trimToNull(request.imageUrl()));
        drug.setUsageDosage(trimToNull(request.usageDosage()));
        drug.setIndications(trimToNull(request.indications()));
        drug.setContraindications(trimToNull(request.contraindications()));
        drug.setAdverseReactions(trimToNull(request.adverseReactions()));
        drug.setStorage(trimToNull(request.storage()));
        drug.setLabelVersion(trimToNull(request.labelVersion()));
    }

    private Drug requireDrug(Long drugId) {
        Drug drug = drugMapper.selectById(drugId);
        if (drug == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品不存在");
        }
        return drug;
    }

    private Map<Long, Long> countDrugIngredients(List<Long> drugIds) {
        if (drugIds == null || drugIds.isEmpty()) {
            return Map.of();
        }
        return drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                        .in(DrugIngredient::getDrugId, drugIds))
                .stream()
                .collect(Collectors.groupingBy(DrugIngredient::getDrugId, Collectors.counting()));
    }

    // ------------------------------ 成分 / 过敏原 ------------------------------

    public PageView<AdminIngredientView> listIngredients(String keyword, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();

        IPage<Ingredient> result = ingredientMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Ingredient>lambdaQuery()
                        .and(!kw.isEmpty(), w -> w.like(Ingredient::getStandardName, kw)
                                .or().like(Ingredient::getEnglishName, kw))
                        .orderByAsc(Ingredient::getIngredientId));

        Map<Long, Long> counts = countIngredientRules(result.getRecords().stream()
                .map(Ingredient::getIngredientId).toList());
        Map<Long, List<String>> aliases = loadIngredientAliases(result.getRecords().stream()
                .map(Ingredient::getIngredientId).toList());
        List<AdminIngredientView> items = result.getRecords().stream()
                .map(ingredient -> AdminIngredientView.of(ingredient,
                        counts.getOrDefault(ingredient.getIngredientId(), 0L),
                        aliases.getOrDefault(ingredient.getIngredientId(), List.of())))
                .toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    private Map<Long, Long> countIngredientRules(List<Long> ingredientIds) {
        if (ingredientIds == null || ingredientIds.isEmpty()) {
            return Map.of();
        }
        return ingredientAllergenMapper.selectList(Wrappers.<IngredientAllergen>lambdaQuery()
                        .in(IngredientAllergen::getIngredientId, ingredientIds))
                .stream()
                .collect(Collectors.groupingBy(IngredientAllergen::getIngredientId, Collectors.counting()));
    }

    public PageView<AdminAllergenView> listAllergens(String keyword, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();

        IPage<Allergen> result = allergenMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Allergen>lambdaQuery()
                        .and(!kw.isEmpty(), w -> w.like(Allergen::getStandardName, kw))
                        .orderByAsc(Allergen::getAllergenId));
        Map<Long, List<String>> aliases = loadAllergenAliases(result.getRecords().stream()
                .map(Allergen::getAllergenId).toList());
        List<AdminAllergenView> items = result.getRecords().stream()
                .map(allergen -> AdminAllergenView.from(allergen,
                        aliases.getOrDefault(allergen.getAllergenId(), List.of())))
                .toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    @Transactional
    public AdminIngredientView createIngredient(Long operatorUserId, IngredientUpsertRequest request) {
        String standardName = request.standardName().trim();
        if (ingredientMapper.selectCount(Wrappers.<Ingredient>lambdaQuery()
                .eq(Ingredient::getStandardName, standardName)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "成分标准名称已存在");
        }
        List<String> aliases = normalizeAliases(request.aliases(), standardName, ALIAS_MAX_LEN);
        Ingredient ingredient = new Ingredient();
        ingredient.setStandardName(standardName);
        ingredient.setEnglishName(trimToNull(request.englishName()));
        ingredient.setIngredientType(normalizeIngredientType(request.ingredientType()));
        ingredient.setDescription(trimToNull(request.description()));
        ingredient.setRecordStatus(request.recordStatus() == null ? 1 : request.recordStatus());
        ingredientMapper.insert(ingredient);
        applyIngredientAliases(operatorUserId, ingredient.getIngredientId(), aliases);

        audit(operatorUserId, "INGREDIENT", ingredient.getIngredientId(), "INSERT", null, ingredient,
                "新增成分");
        Ingredient saved = ingredientMapper.selectById(ingredient.getIngredientId());
        return AdminIngredientView.of(saved == null ? ingredient : saved, 0,
                aliases == null ? List.of() : aliases);
    }

    @Transactional
    public AdminIngredientView updateIngredient(Long operatorUserId, Long ingredientId,
                                                IngredientUpsertRequest request) {
        Ingredient ingredient = ingredientMapper.selectById(ingredientId);
        if (ingredient == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分不存在");
        }
        String standardName = request.standardName().trim();
        if (ingredientMapper.selectCount(Wrappers.<Ingredient>lambdaQuery()
                .eq(Ingredient::getStandardName, standardName)
                .ne(Ingredient::getIngredientId, ingredientId)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "成分标准名称已被其他成分使用");
        }
        List<String> aliases = normalizeAliases(request.aliases(), standardName, ALIAS_MAX_LEN);
        String beforeJson = toJson(ingredient);
        ingredient.setStandardName(standardName);
        ingredient.setEnglishName(trimToNull(request.englishName()));
        ingredient.setIngredientType(normalizeIngredientType(request.ingredientType()));
        ingredient.setDescription(trimToNull(request.description()));
        if (request.recordStatus() != null) {
            ingredient.setRecordStatus(request.recordStatus());
        }
        ingredientMapper.updateById(ingredient);
        List<String> afterAliases = applyIngredientAliases(operatorUserId, ingredientId, aliases);

        auditJson(operatorUserId, "INGREDIENT", ingredientId, "UPDATE", beforeJson, ingredient, "编辑成分");
        Ingredient saved = ingredientMapper.selectById(ingredientId);
        long ruleCount = countIngredientRules(List.of(ingredientId))
                .getOrDefault(ingredientId, 0L);
        return AdminIngredientView.of(saved == null ? ingredient : saved, ruleCount, afterAliases);
    }

    @Transactional
    public AdminAllergenView createAllergen(Long operatorUserId, AllergenUpsertRequest request) {
        String standardName = request.standardName().trim();
        if (allergenMapper.selectCount(Wrappers.<Allergen>lambdaQuery()
                .eq(Allergen::getStandardName, standardName)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "过敏原标准名称已存在");
        }
        List<String> aliases = normalizeAliases(request.aliases(), standardName, ALIAS_MAX_LEN);
        Allergen allergen = new Allergen();
        allergen.setStandardName(standardName);
        allergen.setCategoryCode(normalizeCategory(request.categoryCode()));
        allergen.setDescription(trimToNull(request.description()));
        allergen.setRiskNote(trimToNull(request.riskNote()));
        allergen.setRecordStatus(request.recordStatus() == null ? 1 : request.recordStatus());
        allergenMapper.insert(allergen);
        applyAllergenAliases(operatorUserId, allergen.getAllergenId(), aliases);

        audit(operatorUserId, "ALLERGEN", allergen.getAllergenId(), "INSERT", null, allergen, "新增过敏原");
        Allergen saved = allergenMapper.selectById(allergen.getAllergenId());
        return AdminAllergenView.from(saved == null ? allergen : saved,
                aliases == null ? List.of() : aliases);
    }

    @Transactional
    public AdminAllergenView updateAllergen(Long operatorUserId, Long allergenId,
                                            AllergenUpsertRequest request) {
        Allergen allergen = allergenMapper.selectById(allergenId);
        if (allergen == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "过敏原不存在");
        }
        String standardName = request.standardName().trim();
        if (allergenMapper.selectCount(Wrappers.<Allergen>lambdaQuery()
                .eq(Allergen::getStandardName, standardName)
                .ne(Allergen::getAllergenId, allergenId)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "过敏原标准名称已被其他记录使用");
        }
        List<String> aliases = normalizeAliases(request.aliases(), standardName, ALIAS_MAX_LEN);
        String beforeJson = toJson(allergen);
        allergen.setStandardName(standardName);
        allergen.setCategoryCode(normalizeCategory(request.categoryCode()));
        allergen.setDescription(trimToNull(request.description()));
        allergen.setRiskNote(trimToNull(request.riskNote()));
        if (request.recordStatus() != null) {
            allergen.setRecordStatus(request.recordStatus());
        }
        allergenMapper.updateById(allergen);
        List<String> afterAliases = applyAllergenAliases(operatorUserId, allergenId, aliases);

        auditJson(operatorUserId, "ALLERGEN", allergenId, "UPDATE", beforeJson, allergen, "编辑过敏原");
        Allergen saved = allergenMapper.selectById(allergenId);
        return AdminAllergenView.from(saved == null ? allergen : saved, afterAliases);
    }

    // ------------------------------ 药品-成分关联 ------------------------------

    public List<DrugIngredientLinkView> listDrugIngredients(Long drugId) {
        requireDrug(drugId);
        List<DrugIngredient> links = drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drugId)
                .orderByAsc(DrugIngredient::getSortNo)
                .orderByAsc(DrugIngredient::getDrugIngredientId));
        return buildLinkViews(drugId, links);
    }

    @Transactional
    public DrugIngredientLinkView addDrugIngredient(Long operatorUserId, Long drugId,
                                                    DrugIngredientAddRequest request) {
        requireDrug(drugId);
        Ingredient ingredient = ingredientMapper.selectById(request.ingredientId());
        if (ingredient == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分不存在");
        }
        if (ingredient.getRecordStatus() != null && ingredient.getRecordStatus() == 0) {
            throw new BizException(ErrorCode.VALIDATION, "该成分已停用，不能关联");
        }
        if (drugIngredientMapper.selectCount(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drugId)
                .eq(DrugIngredient::getIngredientId, request.ingredientId())) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该药品已关联此成分");
        }

        DrugIngredient link = new DrugIngredient();
        link.setDrugId(drugId);
        link.setIngredientId(request.ingredientId());
        link.setIngredientRole(normalizeRole(request.ingredientRole()));
        link.setContentDesc(trimToNull(request.contentDesc()));
        link.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        drugIngredientMapper.insert(link);

        audit(operatorUserId, "DRUG_INGREDIENT", link.getDrugIngredientId(), "INSERT", null, link,
                "关联药品成分");
        return toLinkView(link, ingredient);
    }

    @Transactional
    public void removeDrugIngredient(Long operatorUserId, Long drugId, Long linkId) {
        DrugIngredient link = drugIngredientMapper.selectById(linkId);
        if (link == null || !Objects.equals(link.getDrugId(), drugId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品成分关联不存在");
        }
        drugIngredientMapper.deleteById(linkId);
        audit(operatorUserId, "DRUG_INGREDIENT", linkId, "DELETE", link, null, "取消药品成分关联");
    }

    private List<DrugIngredientLinkView> buildLinkViews(Long drugId, List<DrugIngredient> links) {
        if (links.isEmpty()) {
            return List.of();
        }
        Map<Long, Ingredient> ingredientById = ingredientMapper
                .selectBatchIds(links.stream().map(DrugIngredient::getIngredientId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Ingredient::getIngredientId, Function.identity()));
        List<DrugIngredientLinkView> views = new ArrayList<>();
        for (DrugIngredient link : links) {
            Ingredient ingredient = ingredientById.get(link.getIngredientId());
            if (ingredient == null) {
                continue;
            }
            views.add(toLinkView(link, ingredient));
        }
        return views;
    }

    private DrugIngredientLinkView toLinkView(DrugIngredient link, Ingredient ingredient) {
        return new DrugIngredientLinkView(link.getDrugIngredientId(), link.getDrugId(),
                link.getIngredientId(), ingredient.getStandardName(), ingredient.getEnglishName(),
                ingredient.getIngredientType(), link.getIngredientRole(), link.getContentDesc(),
                link.getSortNo());
    }

    // ------------------------------ 规则审核 ----------------------------------

    public PageView<AdminRuleView> listRules(String reviewStatus, String keyword, int page, int size) {
        return listRules(reviewStatus, keyword, null, page, size);
    }

    public PageView<AdminRuleView> listRules(String reviewStatus, String keyword, String sourceStatus,
                                             int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();
        String status = trimToNull(reviewStatus);
        if (status != null) {
            status = status.toUpperCase(Locale.ROOT);
            if (!REVIEW_STATUSES.contains(status)) {
                throw new BizException(ErrorCode.VALIDATION, "reviewStatus 只能是 PENDING、APPROVED 或 REJECTED");
            }
        }
        String sourceFilter = trimToNull(sourceStatus);
        if (sourceFilter != null) {
            sourceFilter = sourceFilter.toUpperCase(Locale.ROOT);
            if (!RULE_SOURCE_STATUSES.contains(sourceFilter)) {
                throw new BizException(ErrorCode.VALIDATION,
                        "sourceStatus 只能是 VERIFIED、PENDING、REJECTED 或 UNVERIFIED");
            }
        }

        LambdaQueryWrapper<IngredientAllergen> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(status != null, IngredientAllergen::getReviewStatus, status);
        if ("VERIFIED".equals(sourceFilter)) {
            wrapper.apply("EXISTS (SELECT 1 FROM ingredient_source s WHERE s.ingredient_id = ingredient_allergen.ingredient_id "
                    + "AND s.source_id = ingredient_allergen.source_id AND s.verified_status = 'VERIFIED')");
        } else if ("PENDING".equals(sourceFilter) || "REJECTED".equals(sourceFilter)) {
            wrapper.apply("EXISTS (SELECT 1 FROM ingredient_source s WHERE s.ingredient_id = ingredient_allergen.ingredient_id "
                    + "AND s.source_id = ingredient_allergen.source_id AND s.verified_status = '" + sourceFilter + "')");
        } else if ("UNVERIFIED".equals(sourceFilter)) {
            wrapper.apply("(source_id IS NULL OR NOT EXISTS (SELECT 1 FROM ingredient_source s "
                    + "WHERE s.ingredient_id = ingredient_allergen.ingredient_id "
                    + "AND s.source_id = ingredient_allergen.source_id AND s.verified_status = 'VERIFIED'))");
        }

        if (!kw.isEmpty()) {
            List<Long> ingredientIds = ingredientMapper.selectList(Wrappers.<Ingredient>lambdaQuery()
                            .like(Ingredient::getStandardName, kw)
                            .or().like(Ingredient::getEnglishName, kw))
                    .stream().map(Ingredient::getIngredientId).toList();
            List<Long> allergenIds = allergenMapper.selectList(Wrappers.<Allergen>lambdaQuery()
                            .like(Allergen::getStandardName, kw))
                    .stream().map(Allergen::getAllergenId).toList();
            wrapper.and(w -> {
                boolean first = true;
                if (!ingredientIds.isEmpty()) {
                    w.in(IngredientAllergen::getIngredientId, ingredientIds);
                    first = false;
                }
                if (!allergenIds.isEmpty()) {
                    if (!first) {
                        w.or();
                    }
                    w.in(IngredientAllergen::getAllergenId, allergenIds);
                    first = false;
                }
                if (!first) {
                    w.or();
                }
                w.like(IngredientAllergen::getMatchBasis, kw);
            });
        }
        wrapper.orderByDesc(IngredientAllergen::getCreatedAt);
        IPage<IngredientAllergen> result = ingredientAllergenMapper.selectPage(
                new Page<>(pageNo, pageSize), wrapper);
        return new PageView<>(result.getTotal(), pageNo, pageSize,
                loadRuleViews(result.getRecords()));
    }

    @Transactional
    public AdminRuleView createRule(Long operatorUserId, RuleCreateRequest request) {
        Ingredient ingredient = ingredientMapper.selectById(request.ingredientId());
        if (ingredient == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分不存在");
        }
        Allergen allergen = allergenMapper.selectById(request.allergenId());
        if (allergen == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "过敏原不存在");
        }
        String matchType = normalizeMatchType(request.matchType());
        String riskLevel = normalizeRiskLevel(request.riskLevel());
        if (request.sourceId() != null) {
            KnowledgeSource source = knowledgeSourceMapper.selectById(request.sourceId());
            if (source == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "知识来源不存在");
            }
            if (source.getSourceStatus() != null && source.getSourceStatus() == 0) {
                throw new BizException(ErrorCode.VALIDATION, "知识来源已停用，不能引用");
            }
            boolean verified = ingredientSourceMapper.selectCount(Wrappers.<IngredientSource>lambdaQuery()
                    .eq(IngredientSource::getIngredientId, request.ingredientId())
                    .eq(IngredientSource::getSourceId, request.sourceId())
                    .eq(IngredientSource::getVerifiedStatus, "VERIFIED")) > 0;
            if (!verified) {
                throw new BizException(ErrorCode.VALIDATION,
                        "规则引用的来源需先关联到该成分并核验为 VERIFIED");
            }
        }
        if (ingredientAllergenMapper.selectCount(Wrappers.<IngredientAllergen>lambdaQuery()
                .eq(IngredientAllergen::getIngredientId, request.ingredientId())
                .eq(IngredientAllergen::getAllergenId, request.allergenId())
                .eq(IngredientAllergen::getMatchType, matchType)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "相同成分、过敏原与匹配方式的规则已存在");
        }

        IngredientAllergen rule = new IngredientAllergen();
        rule.setIngredientId(request.ingredientId());
        rule.setAllergenId(request.allergenId());
        rule.setMatchType(matchType);
        rule.setRiskLevel(riskLevel);
        rule.setMatchBasis(request.matchBasis().trim());
        rule.setSourceId(request.sourceId());
        rule.setEvidenceLevel(normalizeEvidenceLevel(request.evidenceLevel()));
        rule.setEvidenceQuote(trimToNull(request.evidenceQuote()));
        rule.setEvidenceLocator(trimToNull(request.evidenceLocator()));
        rule.setReviewStatus("PENDING");
        ingredientAllergenMapper.insert(rule);

        audit(operatorUserId, "RULE", rule.getRelationId(), "INSERT", null, rule, "新建待审核规则");
        preReviewService.enqueue(rule.getRelationId(), operatorUserId);
        IngredientAllergen saved = ingredientAllergenMapper.selectById(rule.getRelationId());
        return loadRuleViews(List.of(saved == null ? rule : saved)).get(0);
    }

    @Transactional
    public AdminRuleView reviewRule(Long operatorUserId, Long relationId, RuleReviewRequest request) {
        IngredientAllergen rule = ingredientAllergenMapper.selectById(relationId);
        if (rule == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "规则不存在");
        }
        String target = trimToNull(request.reviewStatus());
        if (target == null) {
            throw new BizException(ErrorCode.VALIDATION, "reviewStatus 不能为空");
        }
        target = target.toUpperCase(Locale.ROOT);
        if (!"APPROVED".equals(target) && !"REJECTED".equals(target)) {
            throw new BizException(ErrorCode.VALIDATION, "reviewStatus 只能是 APPROVED 或 REJECTED");
        }
        if (!"PENDING".equals(rule.getReviewStatus())) {
            throw new BizException(ErrorCode.VALIDATION, "仅待审核规则可以审核，当前状态为 " + rule.getReviewStatus());
        }
        try {
            preReviewService.assertCanHumanReview(operatorUserId, relationId,
                    Boolean.TRUE.equals(request.forceReview()), request.changeReason());
        } catch (IllegalStateException ex) {
            String code = ex.getMessage();
            String msg;
            if ("AI_PRE_REVIEW_FAILED".equals(code)) {
                msg = "AI 预审失败，如需继续人工审核请勾选「强制人工审核」并填写原因";
            } else if ("AI_PRE_REVIEW_FORCE_REASON_REQUIRED".equals(code)) {
                msg = "AI 预审失败时强制人工审核必须填写原因";
            } else {
                msg = "AI 预审尚未完成，暂不能人工审核，请等待预审报告生成";
            }
            throw new BizException(ErrorCode.VALIDATION, msg);
        }
        String beforeJson = toJson(rule);
        rule.setReviewStatus(target);
        rule.setReviewedBy(operatorUserId);
        rule.setReviewedAt(LocalDateTime.now());
        ingredientAllergenMapper.updateById(rule);
        auditJson(operatorUserId, "RULE", relationId, "REVIEW", beforeJson, rule,
                trimToNull(request.changeReason()));
        IngredientAllergen saved = ingredientAllergenMapper.selectById(relationId);
        return loadRuleViews(List.of(saved == null ? rule : saved)).get(0);
    }

    /**
     * 规则回滚（DEC-083）：按审计快照恢复规则内容，恢复后一律重置为 PENDING 待重新审核，
     * 不直接恢复为 APPROVED；写审计 REVERT 并记录原因。
     */
    @Transactional
    public AdminRuleView revertRule(Long operatorUserId, Long relationId, RuleRevertRequest request) {
        IngredientAllergen rule = ingredientAllergenMapper.selectById(relationId);
        if (rule == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "规则不存在");
        }
        KnowledgeAuditLog audit = request.auditId() == null ? null : auditLogMapper.selectById(request.auditId());
        if (audit == null || !"RULE".equals(audit.getEntityType()) || !relationId.equals(audit.getEntityId())) {
            throw new BizException(ErrorCode.VALIDATION, "审计记录不存在或不属于该规则");
        }
        boolean useBefore = request.useBefore() == null || request.useBefore();
        String snapshot = useBefore ? audit.getBeforeData() : audit.getAfterData();
        if (snapshot == null || snapshot.isBlank()) {
            throw new BizException(ErrorCode.VALIDATION, "该审计记录没有可回滚的版本快照");
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(snapshot);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.VALIDATION, "版本快照解析失败，无法回滚");
        }
        String matchType = normalizeMatchType(jsonText(node, "matchType"));
        String riskLevel = normalizeRiskLevel(jsonText(node, "riskLevel"));
        String matchBasis = jsonText(node, "matchBasis");
        if (matchBasis == null || matchBasis.isBlank()) {
            throw new BizException(ErrorCode.VALIDATION, "历史版本缺少匹配依据，无法回滚");
        }
        Long sourceId = node.hasNonNull("sourceId") ? node.get("sourceId").asLong() : null;
        String evidenceLevel = normalizeEvidenceLevel(jsonText(node, "evidenceLevel"));
        String evidenceQuote = trimToNull(jsonText(node, "evidenceQuote"));
        String evidenceLocator = trimToNull(jsonText(node, "evidenceLocator"));
        if (sourceId != null) {
            KnowledgeSource source = knowledgeSourceMapper.selectById(sourceId);
            if (source == null) {
                throw new BizException(ErrorCode.VALIDATION, "历史版本引用的知识来源已不存在");
            }
            if (source.getSourceStatus() != null && source.getSourceStatus() == 0) {
                throw new BizException(ErrorCode.VALIDATION, "历史版本引用的知识来源已停用");
            }
            boolean verified = ingredientSourceMapper.selectCount(Wrappers.<IngredientSource>lambdaQuery()
                    .eq(IngredientSource::getIngredientId, rule.getIngredientId())
                    .eq(IngredientSource::getSourceId, sourceId)
                    .eq(IngredientSource::getVerifiedStatus, "VERIFIED")) > 0;
            if (!verified) {
                throw new BizException(ErrorCode.VALIDATION, "历史版本引用的来源未在该成分核验为 VERIFIED，无法回滚");
            }
        }
        if (matchType.equals(rule.getMatchType()) && riskLevel.equals(rule.getRiskLevel())
                && matchBasis.trim().equals(rule.getMatchBasis()) && Objects.equals(sourceId, rule.getSourceId())
                && Objects.equals(evidenceLevel, rule.getEvidenceLevel())
                && Objects.equals(evidenceQuote, rule.getEvidenceQuote())
                && Objects.equals(evidenceLocator, rule.getEvidenceLocator())) {
            throw new BizException(ErrorCode.VALIDATION, "目标版本与当前规则内容一致，无需回滚");
        }
        if (ingredientAllergenMapper.selectCount(Wrappers.<IngredientAllergen>lambdaQuery()
                .eq(IngredientAllergen::getIngredientId, rule.getIngredientId())
                .eq(IngredientAllergen::getAllergenId, rule.getAllergenId())
                .eq(IngredientAllergen::getMatchType, matchType)
                .ne(IngredientAllergen::getRelationId, relationId)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "回滚后的匹配方式与现有规则冲突");
        }
        String beforeJson = toJson(rule);
        LocalDateTime now = LocalDateTime.now();
        rule.setMatchType(matchType);
        rule.setRiskLevel(riskLevel);
        rule.setMatchBasis(matchBasis.trim());
        rule.setSourceId(sourceId);
        rule.setEvidenceLevel(evidenceLevel);
        rule.setEvidenceQuote(evidenceQuote);
        rule.setEvidenceLocator(evidenceLocator);
        rule.setReviewStatus("PENDING");
        rule.setReviewedBy(null);
        rule.setReviewedAt(null);
        rule.setUpdatedAt(now);
        ingredientAllergenMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<IngredientAllergen>()
                        .eq("relation_id", relationId)
                        .set("match_type", matchType)
                        .set("risk_level", riskLevel)
                        .set("match_basis", matchBasis.trim())
                        .set("source_id", sourceId)
                        .set("evidence_level", evidenceLevel)
                        .set("evidence_quote", evidenceQuote)
                        .set("evidence_locator", evidenceLocator)
                        .set("review_status", "PENDING")
                        .set("reviewed_by", null)
                        .set("reviewed_at", null)
                        .set("updated_at", now));
        String reason = "回滚至审计记录 #" + audit.getAuditId() + " 的" + (useBefore ? "变更前" : "变更后")
                + "版本，需重新审核";
        if (request.changeReason() != null && !request.changeReason().isBlank()) {
            reason += "：" + request.changeReason().trim();
        }
        if (reason.length() > 500) {
            reason = reason.substring(0, 500);
        }
        auditJson(operatorUserId, "RULE", relationId, "REVERT", beforeJson, rule, reason);
        preReviewService.enqueue(relationId, operatorUserId);
        IngredientAllergen saved = ingredientAllergenMapper.selectById(relationId);
        return loadRuleViews(List.of(saved == null ? rule : saved)).get(0);
    }

    private static String jsonText(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    /** 维护规则证据字段（DEC-103）：写审计并触发 AI 预审重新评估。 */
    @Transactional
    public AdminRuleView updateRuleEvidence(Long operatorUserId, Long relationId, RuleEvidenceRequest request) {
        IngredientAllergen rule = ingredientAllergenMapper.selectById(relationId);
        if (rule == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "规则不存在");
        }
        String beforeJson = toJson(rule);
        LocalDateTime now = LocalDateTime.now();
        String level = normalizeEvidenceLevel(request.evidenceLevel());
        String quote = trimToNull(request.evidenceQuote());
        String locator = trimToNull(request.evidenceLocator());
        if (Objects.equals(level, rule.getEvidenceLevel())
                && Objects.equals(quote, rule.getEvidenceQuote())
                && Objects.equals(locator, rule.getEvidenceLocator())) {
            throw new BizException(ErrorCode.VALIDATION, "证据信息未发生变化");
        }
        ingredientAllergenMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<IngredientAllergen>()
                        .eq("relation_id", relationId)
                        .set("evidence_level", level)
                        .set("evidence_quote", quote)
                        .set("evidence_locator", locator)
                        .set("updated_at", now));
        rule.setEvidenceLevel(level);
        rule.setEvidenceQuote(quote);
        rule.setEvidenceLocator(locator);
        rule.setUpdatedAt(now);
        auditJson(operatorUserId, "RULE", relationId, "EVIDENCE_UPDATE", beforeJson, rule, "补充/更新规则证据");
        preReviewService.enqueue(relationId, operatorUserId);
        IngredientAllergen saved = ingredientAllergenMapper.selectById(relationId);
        return loadRuleViews(List.of(saved == null ? rule : saved)).get(0);
    }

    public RuleAiPreReviewView rulePreReview(Long relationId) {
        IngredientAllergen rule = ingredientAllergenMapper.selectById(relationId);
        if (rule == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "规则不存在");
        }
        return preReviewService.getView(relationId);
    }

    public int enqueueAllRulePreReview(Long operatorUserId) {
        return preReviewService.enqueueAll(operatorUserId);
    }

    public RuleAiPreReviewView retryRulePreReview(Long operatorUserId, Long relationId) {
        IngredientAllergen rule = ingredientAllergenMapper.selectById(relationId);
        if (rule == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "规则不存在");
        }
        preReviewService.retry(relationId, operatorUserId);
        RuleAiPreReview rec = preReviewService.findExisting(relationId);
        return rec == null ? null : preReviewService.toView(rec);
    }

    private String normalizeEvidenceLevel(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        value = value.toUpperCase(Locale.ROOT);
        if (!Set.of("A", "B", "C", "D").contains(value)) {
            throw new BizException(ErrorCode.VALIDATION, "evidenceLevel 只能是 A、B、C、D 或留空");
        }
        return value;
    }

    private List<AdminRuleView> loadRuleViews(List<IngredientAllergen> rules) {
        if (rules.isEmpty()) {
            return List.of();
        }
        Set<Long> ingredientIds = rules.stream().map(IngredientAllergen::getIngredientId)
                .collect(Collectors.toSet());
        Set<Long> allergenIds = rules.stream().map(IngredientAllergen::getAllergenId)
                .collect(Collectors.toSet());
        Set<Long> sourceIds = rules.stream().map(IngredientAllergen::getSourceId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> userIds = new java.util.HashSet<>();
        rules.forEach(rule -> {
            if (rule.getReviewedBy() != null) {
                userIds.add(rule.getReviewedBy());
            }
        });

        Map<Long, Ingredient> ingredientById = ingredientMapper.selectBatchIds(ingredientIds).stream()
                .collect(Collectors.toMap(Ingredient::getIngredientId, Function.identity()));
        Map<Long, Allergen> allergenById = allergenMapper.selectBatchIds(allergenIds).stream()
                .collect(Collectors.toMap(Allergen::getAllergenId, Function.identity()));
        Map<Long, KnowledgeSource> sourceById = sourceIds.isEmpty() ? Map.of()
                : knowledgeSourceMapper.selectBatchIds(sourceIds).stream()
                .collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity()));
        Map<Long, SysUser> userById = userIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getUserId, Function.identity()));
        Map<String, String> sourceVerifiedByPair = new java.util.HashMap<>();
        if (!ingredientIds.isEmpty()) {
            List<IngredientSource> links = ingredientSourceMapper.selectList(
                    Wrappers.<IngredientSource>lambdaQuery().in(IngredientSource::getIngredientId, ingredientIds));
            for (IngredientSource link : links) {
                String key = link.getIngredientId() + "|" + link.getSourceId();
                String current = link.getVerifiedStatus() == null ? "PENDING" : link.getVerifiedStatus();
                String existing = sourceVerifiedByPair.get(key);
                if (existing == null || "VERIFIED".equals(current)) {
                    sourceVerifiedByPair.put(key, current);
                }
            }
        }

        Map<Long, RuleAiPreReview> preReviewByRelation = new java.util.HashMap<>();
        if (preReviewMapper != null) {
            List<RuleAiPreReview> reviews = preReviewMapper.selectList(
                    Wrappers.<RuleAiPreReview>lambdaQuery().in(RuleAiPreReview::getRelationId,
                            rules.stream().map(IngredientAllergen::getRelationId).toList()));
            for (RuleAiPreReview r : reviews) {
                preReviewByRelation.put(r.getRelationId(), r);
            }
        }
        List<AdminRuleView> views = new ArrayList<>();
        for (IngredientAllergen rule : rules) {
            RuleAiPreReview ai = preReviewByRelation.get(rule.getRelationId());
            Ingredient ingredient = ingredientById.get(rule.getIngredientId());
            Allergen allergen = allergenById.get(rule.getAllergenId());
            KnowledgeSource source = rule.getSourceId() == null ? null : sourceById.get(rule.getSourceId());
            SysUser reviewer = rule.getReviewedBy() == null ? null : userById.get(rule.getReviewedBy());
            views.add(new AdminRuleView(rule.getRelationId(), rule.getIngredientId(),
                    ingredient == null ? null : ingredient.getStandardName(),
                    rule.getAllergenId(), allergen == null ? null : allergen.getStandardName(),
                    rule.getMatchType(), rule.getRiskLevel(), rule.getMatchBasis(),
                    rule.getSourceId(), source == null ? null : source.getSourceName(),
                    rule.getReviewStatus(), rule.getReviewedBy(),
                    reviewer == null ? null : reviewer.getUsername(),
                    rule.getReviewedAt(), rule.getCreatedAt(),
                    rule.getSourceId() == null ? "UNVERIFIED"
                            : sourceVerifiedByPair.getOrDefault(rule.getIngredientId() + "|" + rule.getSourceId(),
                            "UNVERIFIED"),
                    rule.getEvidenceLevel(), rule.getEvidenceQuote(), rule.getEvidenceLocator(),
                    ai == null ? null : ai.getAiStatus(),
                    ai == null ? null : ai.getDecision(),
                    ai == null ? null : ai.getConfidence(),
                    ai == null ? null : ai.getSummary(),
                    ai == null ? null : ai.getUpdatedAt()));
        }
        return views;
    }

    // ------------------------------ 别名维护 ----------------------------------

    /**
     * 归一化别名列表：null 表示不改动现有别名；其余情况去除空白与重复（大小写不敏感）、
     * 过滤与标准名相同的项；超过 20 个或单项超长返回 VALIDATION。
     */
    private List<String> normalizeAliases(List<String> raw, String standardName, int maxLen) {
        if (raw == null) {
            return null;
        }
        String stdKey = standardName == null ? "" : standardName.trim().toLowerCase(Locale.ROOT);
        Set<String> seen = new HashSet<>();
        List<String> out = new ArrayList<>();
        for (String item : raw) {
            if (item == null) {
                continue;
            }
            String trimmed = item.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.length() > maxLen) {
                throw new BizException(ErrorCode.VALIDATION, "单个别名不能超过 " + maxLen + " 字");
            }
            String key = trimmed.toLowerCase(Locale.ROOT);
            if (key.equals(stdKey)) {
                continue;
            }
            if (seen.add(key)) {
                out.add(trimmed);
            }
        }
        if (out.size() > MAX_ALIASES) {
            throw new BizException(ErrorCode.VALIDATION, "别名最多 " + MAX_ALIASES + " 个");
        }
        return out;
    }

    private Map<Long, List<String>> loadDrugAliases(List<Long> drugIds) {
        if (drugIds == null || drugIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<String>> grouped = new LinkedHashMap<>();
        drugAliasMapper.selectList(Wrappers.<DrugAlias>lambdaQuery()
                        .in(DrugAlias::getDrugId, drugIds)
                        .orderByAsc(DrugAlias::getDrugAliasId))
                .forEach(alias -> grouped.computeIfAbsent(alias.getDrugId(), k -> new ArrayList<>())
                        .add(alias.getAliasName()));
        return grouped;
    }

    private Map<Long, List<String>> loadIngredientAliases(List<Long> ingredientIds) {
        if (ingredientIds == null || ingredientIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<String>> grouped = new LinkedHashMap<>();
        ingredientAliasMapper.selectList(Wrappers.<IngredientAlias>lambdaQuery()
                        .in(IngredientAlias::getIngredientId, ingredientIds)
                        .orderByAsc(IngredientAlias::getIngredientAliasId))
                .forEach(alias -> grouped.computeIfAbsent(alias.getIngredientId(), k -> new ArrayList<>())
                        .add(alias.getAliasName()));
        return grouped;
    }

    private Map<Long, List<String>> loadAllergenAliases(List<Long> allergenIds) {
        if (allergenIds == null || allergenIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<String>> grouped = new LinkedHashMap<>();
        allergenAliasMapper.selectList(Wrappers.<AllergenAlias>lambdaQuery()
                        .in(AllergenAlias::getAllergenId, allergenIds)
                        .orderByAsc(AllergenAlias::getAliasId))
                .forEach(alias -> grouped.computeIfAbsent(alias.getAllergenId(), k -> new ArrayList<>())
                        .add(alias.getAliasName()));
        return grouped;
    }

    private List<String> applyDrugAliases(Long operatorUserId, Long drugId, List<String> aliases) {
        List<DrugAlias> existing = drugAliasMapper.selectList(Wrappers.<DrugAlias>lambdaQuery()
                .eq(DrugAlias::getDrugId, drugId)
                .orderByAsc(DrugAlias::getDrugAliasId));
        List<String> before = existing.stream().map(DrugAlias::getAliasName).toList();
        if (aliases == null) {
            return before;
        }
        if (before.equals(aliases)) {
            return before;
        }
        drugAliasMapper.delete(Wrappers.<DrugAlias>lambdaQuery().eq(DrugAlias::getDrugId, drugId));
        for (String name : aliases) {
            DrugAlias row = new DrugAlias();
            row.setDrugId(drugId);
            row.setAliasName(name);
            row.setAliasType("OTHER");
            row.setCreatedAt(LocalDateTime.now());
            drugAliasMapper.insert(row);
        }
        auditJson(operatorUserId, "DRUG_ALIAS", drugId, "UPDATE", toJson(before), aliases, "维护药品别名");
        return aliases;
    }

    private List<String> applyIngredientAliases(Long operatorUserId, Long ingredientId, List<String> aliases) {
        List<IngredientAlias> existing = ingredientAliasMapper.selectList(Wrappers.<IngredientAlias>lambdaQuery()
                .eq(IngredientAlias::getIngredientId, ingredientId)
                .orderByAsc(IngredientAlias::getIngredientAliasId));
        List<String> before = existing.stream().map(IngredientAlias::getAliasName).toList();
        if (aliases == null) {
            return before;
        }
        if (before.equals(aliases)) {
            return before;
        }
        ingredientAliasMapper.delete(Wrappers.<IngredientAlias>lambdaQuery()
                .eq(IngredientAlias::getIngredientId, ingredientId));
        for (String name : aliases) {
            IngredientAlias row = new IngredientAlias();
            row.setIngredientId(ingredientId);
            row.setAliasName(name);
            row.setLanguageCode("zh-CN");
            row.setCreatedAt(LocalDateTime.now());
            ingredientAliasMapper.insert(row);
        }
        auditJson(operatorUserId, "INGREDIENT_ALIAS", ingredientId, "UPDATE", toJson(before), aliases, "维护成分别名");
        return aliases;
    }

    private List<String> applyAllergenAliases(Long operatorUserId, Long allergenId, List<String> aliases) {
        List<AllergenAlias> existing = allergenAliasMapper.selectList(Wrappers.<AllergenAlias>lambdaQuery()
                .eq(AllergenAlias::getAllergenId, allergenId)
                .orderByAsc(AllergenAlias::getAliasId));
        List<String> before = existing.stream().map(AllergenAlias::getAliasName).toList();
        if (aliases == null) {
            return before;
        }
        if (before.equals(aliases)) {
            return before;
        }
        allergenAliasMapper.delete(Wrappers.<AllergenAlias>lambdaQuery()
                .eq(AllergenAlias::getAllergenId, allergenId));
        for (String name : aliases) {
            AllergenAlias row = new AllergenAlias();
            row.setAllergenId(allergenId);
            row.setAliasName(name);
            row.setLanguageCode("zh-CN");
            row.setCreatedAt(LocalDateTime.now());
            allergenAliasMapper.insert(row);
        }
        auditJson(operatorUserId, "ALLERGEN_ALIAS", allergenId, "UPDATE", toJson(before), aliases, "维护过敏原别名");
        return aliases;
    }

    // ------------------------------ 知识来源维护 ------------------------------

    public PageView<SourceView> listSources(String keyword, String sourceType, Integer status,
                                            int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();
        String type = trimToNull(sourceType);
        if (type != null) {
            type = type.toUpperCase(Locale.ROOT);
            if (!SOURCE_TYPES.contains(type)) {
                throw new BizException(ErrorCode.VALIDATION,
                        "sourceType 只能是 REGULATORY_LABEL、OFFICIAL_DATABASE、PUBLIC_DATABASE、MANUAL_REVIEW 或 OTHER");
            }
        }
        LambdaQueryWrapper<KnowledgeSource> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(type != null, KnowledgeSource::getSourceType, type);
        wrapper.eq(status != null, KnowledgeSource::getSourceStatus, status);
        if (!kw.isEmpty()) {
            wrapper.and(w -> w.like(KnowledgeSource::getSourceName, kw)
                    .or().like(KnowledgeSource::getPublisher, kw)
                    .or().like(KnowledgeSource::getDocumentTitle, kw));
        }
        wrapper.orderByDesc(KnowledgeSource::getSourceId);
        IPage<KnowledgeSource> result = knowledgeSourceMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        List<SourceView> items = result.getRecords().stream().map(SourceView::from).toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    @Transactional
    public SourceView createSource(Long operatorUserId, SourceUpsertRequest request) {
        String name = request.sourceName().trim();
        if (knowledgeSourceMapper.selectCount(Wrappers.<KnowledgeSource>lambdaQuery()
                .eq(KnowledgeSource::getSourceName, name)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "来源名称已存在");
        }
        KnowledgeSource source = new KnowledgeSource();
        applySourceFields(source, request);
        source.setCreatedBy(operatorUserId);
        source.setRetrievedAt(LocalDateTime.now());
        source.setSourceStatus(request.sourceStatus() == null ? 1 : request.sourceStatus());
        knowledgeSourceMapper.insert(source);
        audit(operatorUserId, "SOURCE", source.getSourceId(), "INSERT", null, source, "新建知识来源");
        KnowledgeSource saved = knowledgeSourceMapper.selectById(source.getSourceId());
        return SourceView.from(saved == null ? source : saved);
    }

    @Transactional
    public SourceView updateSource(Long operatorUserId, Long sourceId, SourceUpsertRequest request) {
        KnowledgeSource source = requireSource(sourceId);
        String name = request.sourceName().trim();
        if (knowledgeSourceMapper.selectCount(Wrappers.<KnowledgeSource>lambdaQuery()
                .eq(KnowledgeSource::getSourceName, name)
                .ne(KnowledgeSource::getSourceId, sourceId)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "来源名称已被其他来源使用");
        }
        String beforeJson = toJson(source);
        applySourceFields(source, request);
        if (request.sourceStatus() != null) {
            source.setSourceStatus(request.sourceStatus());
        }
        knowledgeSourceMapper.updateById(source);
        auditJson(operatorUserId, "SOURCE", sourceId, "UPDATE", beforeJson, source, "编辑知识来源");
        KnowledgeSource saved = knowledgeSourceMapper.selectById(sourceId);
        return SourceView.from(saved == null ? source : saved);
    }

    @Transactional
    public void disableSource(Long operatorUserId, Long sourceId) {
        KnowledgeSource source = requireSource(sourceId);
        if (ingredientAllergenMapper.selectCount(Wrappers.<IngredientAllergen>lambdaQuery()
                .eq(IngredientAllergen::getSourceId, sourceId)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "来源已被成分-过敏原规则引用，不能停用");
        }
        if (source.getSourceStatus() != null && source.getSourceStatus() == 0) {
            return;
        }
        source.setSourceStatus(0);
        knowledgeSourceMapper.updateById(source);
        audit(operatorUserId, "SOURCE", sourceId, "DELETE", source, null, "停用知识来源");
    }

    private void applySourceFields(KnowledgeSource source, SourceUpsertRequest request) {
        source.setSourceName(request.sourceName().trim());
        source.setSourceType(normalizeSourceType(request.sourceType()));
        source.setPublisher(trimToNull(request.publisher()));
        source.setSourceUrl(trimToNull(request.sourceUrl()));
        source.setDocumentTitle(trimToNull(request.documentTitle()));
        source.setDocumentNo(trimToNull(request.documentNo()));
        source.setPublishedDate(request.publishedDate());
        source.setRevisionDate(request.revisionDate());
        source.setLicenseNote(trimToNull(request.licenseNote()));
    }

    private KnowledgeSource requireSource(Long sourceId) {
        KnowledgeSource source = knowledgeSourceMapper.selectById(sourceId);
        if (source == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "知识来源不存在");
        }
        return source;
    }

    private KnowledgeSource requireActiveSource(Long sourceId) {
        KnowledgeSource source = requireSource(sourceId);
        if (source.getSourceStatus() != null && source.getSourceStatus() == 0) {
            throw new BizException(ErrorCode.VALIDATION, "知识来源已停用，不能关联");
        }
        return source;
    }

    // ------------------------------ 药品来源关联 ------------------------------

    public List<SourceLinkView> listDrugSources(Long drugId) {
        requireDrug(drugId);
        List<DrugSource> links = drugSourceMapper.selectList(Wrappers.<DrugSource>lambdaQuery()
                .eq(DrugSource::getDrugId, drugId)
                .orderByDesc(DrugSource::getIsPrimary)
                .orderByAsc(DrugSource::getDrugSourceId));
        if (links.isEmpty()) {
            return List.of();
        }
        Map<Long, KnowledgeSource> sourceById = knowledgeSourceMapper
                .selectBatchIds(links.stream().map(DrugSource::getSourceId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity()));
        List<SourceLinkView> views = new ArrayList<>();
        for (DrugSource link : links) {
            KnowledgeSource source = sourceById.get(link.getSourceId());
            if (source == null) {
                continue;
            }
            views.add(new SourceLinkView(link.getDrugSourceId(), source.getSourceId(), source.getSourceName(),
                    source.getSourceType(), link.getSourceItemRef(), link.getIsPrimary(),
                    link.getVerifiedStatus(), link.getVerifiedBy(), link.getVerifiedAt()));
        }
        return views;
    }

    @Transactional
    public SourceLinkView addDrugSource(Long operatorUserId, Long drugId, SourceLinkRequest request) {
        requireDrug(drugId);
        KnowledgeSource source = requireActiveSource(request.sourceId());
        if (drugSourceMapper.selectCount(Wrappers.<DrugSource>lambdaQuery()
                .eq(DrugSource::getDrugId, drugId)
                .eq(DrugSource::getSourceId, request.sourceId())) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该药品已关联此来源");
        }
        String verifiedStatus = normalizeVerifiedStatus(request.verifiedStatus());
        DrugSource link = new DrugSource();
        link.setDrugId(drugId);
        link.setSourceId(request.sourceId());
        link.setSourceItemRef(trimToNull(request.sourceItemRef()));
        link.setIsPrimary(request.isPrimary() != null && request.isPrimary() == 1 ? 1 : 0);
        link.setVerifiedStatus(verifiedStatus);
        if ("VERIFIED".equals(verifiedStatus)) {
            link.setVerifiedBy(operatorUserId);
            link.setVerifiedAt(LocalDateTime.now());
        }
        drugSourceMapper.insert(link);
        audit(operatorUserId, "DRUG_SOURCE", link.getDrugSourceId(), "INSERT", null, link, "关联药品来源");
        return new SourceLinkView(link.getDrugSourceId(), source.getSourceId(), source.getSourceName(),
                source.getSourceType(), link.getSourceItemRef(), link.getIsPrimary(), link.getVerifiedStatus(),
                link.getVerifiedBy(), link.getVerifiedAt());
    }

    @Transactional
    public SourceLinkView updateDrugSource(Long operatorUserId, Long drugId, Long linkId,
                                           SourceLinkRequest request) {
        DrugSource link = drugSourceMapper.selectById(linkId);
        if (link == null || !Objects.equals(link.getDrugId(), drugId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品来源关联不存在");
        }
        KnowledgeSource source = requireSource(request.sourceId());
        if (!Objects.equals(link.getSourceId(), request.sourceId())) {
            if (source.getSourceStatus() != null && source.getSourceStatus() == 0) {
                throw new BizException(ErrorCode.VALIDATION, "知识来源已停用，不能关联");
            }
            if (drugSourceMapper.selectCount(Wrappers.<DrugSource>lambdaQuery()
                    .eq(DrugSource::getDrugId, drugId)
                    .eq(DrugSource::getSourceId, request.sourceId())
                    .ne(DrugSource::getDrugSourceId, linkId)) > 0) {
                throw new BizException(ErrorCode.CONFLICT, "该药品已关联此来源");
            }
        }
        String beforeJson = toJson(link);
        String verifiedStatus = normalizeVerifiedStatus(request.verifiedStatus());
        link.setSourceId(request.sourceId());
        link.setSourceItemRef(trimToNull(request.sourceItemRef()));
        link.setIsPrimary(request.isPrimary() != null && request.isPrimary() == 1 ? 1 : 0);
        link.setVerifiedStatus(verifiedStatus);
        if ("VERIFIED".equals(verifiedStatus)) {
            link.setVerifiedBy(operatorUserId);
            link.setVerifiedAt(LocalDateTime.now());
        } else {
            link.setVerifiedBy(null);
            link.setVerifiedAt(null);
        }
        drugSourceMapper.updateById(link);
        auditJson(operatorUserId, "DRUG_SOURCE", linkId, "UPDATE", beforeJson, link, "更新药品来源核验状态");
        return new SourceLinkView(link.getDrugSourceId(), source.getSourceId(), source.getSourceName(),
                source.getSourceType(), link.getSourceItemRef(), link.getIsPrimary(), link.getVerifiedStatus(),
                link.getVerifiedBy(), link.getVerifiedAt());
    }

    @Transactional
    public void removeDrugSource(Long operatorUserId, Long drugId, Long linkId) {
        DrugSource link = drugSourceMapper.selectById(linkId);
        if (link == null || !Objects.equals(link.getDrugId(), drugId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品来源关联不存在");
        }
        drugSourceMapper.deleteById(linkId);
        audit(operatorUserId, "DRUG_SOURCE", linkId, "DELETE", link, null, "取消药品来源关联");
    }

    // ------------------------------ 成分来源关联 ------------------------------

    public List<SourceLinkView> listIngredientSources(Long ingredientId) {
        Ingredient ingredient = ingredientMapper.selectById(ingredientId);
        if (ingredient == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分不存在");
        }
        List<IngredientSource> links = ingredientSourceMapper.selectList(Wrappers.<IngredientSource>lambdaQuery()
                .eq(IngredientSource::getIngredientId, ingredientId)
                .orderByDesc(IngredientSource::getIsPrimary)
                .orderByAsc(IngredientSource::getIngredientSourceId));
        if (links.isEmpty()) {
            return List.of();
        }
        Map<Long, KnowledgeSource> sourceById = knowledgeSourceMapper
                .selectBatchIds(links.stream().map(IngredientSource::getSourceId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity()));
        List<SourceLinkView> views = new ArrayList<>();
        for (IngredientSource link : links) {
            KnowledgeSource source = sourceById.get(link.getSourceId());
            if (source == null) {
                continue;
            }
            views.add(new SourceLinkView(link.getIngredientSourceId(), source.getSourceId(),
                    source.getSourceName(), source.getSourceType(), link.getSourceItemRef(),
                    link.getIsPrimary(), link.getVerifiedStatus(), link.getVerifiedBy(), link.getVerifiedAt()));
        }
        return views;
    }

    @Transactional
    public SourceLinkView addIngredientSource(Long operatorUserId, Long ingredientId, SourceLinkRequest request) {
        Ingredient ingredient = ingredientMapper.selectById(ingredientId);
        if (ingredient == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分不存在");
        }
        KnowledgeSource source = requireActiveSource(request.sourceId());
        if (ingredientSourceMapper.selectCount(Wrappers.<IngredientSource>lambdaQuery()
                .eq(IngredientSource::getIngredientId, ingredientId)
                .eq(IngredientSource::getSourceId, request.sourceId())) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该成分已关联此来源");
        }
        String verifiedStatus = normalizeVerifiedStatus(request.verifiedStatus());
        IngredientSource link = new IngredientSource();
        link.setIngredientId(ingredientId);
        link.setSourceId(request.sourceId());
        link.setSourceItemRef(trimToNull(request.sourceItemRef()));
        link.setIsPrimary(request.isPrimary() != null && request.isPrimary() == 1 ? 1 : 0);
        link.setVerifiedStatus(verifiedStatus);
        if ("VERIFIED".equals(verifiedStatus)) {
            link.setVerifiedBy(operatorUserId);
            link.setVerifiedAt(LocalDateTime.now());
        }
        ingredientSourceMapper.insert(link);
        audit(operatorUserId, "INGREDIENT_SOURCE", link.getIngredientSourceId(), "INSERT", null, link,
                "关联成分来源");
        return new SourceLinkView(link.getIngredientSourceId(), source.getSourceId(), source.getSourceName(),
                source.getSourceType(), link.getSourceItemRef(), link.getIsPrimary(), link.getVerifiedStatus(),
                link.getVerifiedBy(), link.getVerifiedAt());
    }

    @Transactional
    public SourceLinkView updateIngredientSource(Long operatorUserId, Long ingredientId, Long linkId,
                                                 SourceLinkRequest request) {
        IngredientSource link = ingredientSourceMapper.selectById(linkId);
        if (link == null || !Objects.equals(link.getIngredientId(), ingredientId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分来源关联不存在");
        }
        KnowledgeSource source = requireSource(request.sourceId());
        if (!Objects.equals(link.getSourceId(), request.sourceId())) {
            if (source.getSourceStatus() != null && source.getSourceStatus() == 0) {
                throw new BizException(ErrorCode.VALIDATION, "知识来源已停用，不能关联");
            }
            if (ingredientSourceMapper.selectCount(Wrappers.<IngredientSource>lambdaQuery()
                    .eq(IngredientSource::getIngredientId, ingredientId)
                    .eq(IngredientSource::getSourceId, request.sourceId())
                    .ne(IngredientSource::getIngredientSourceId, linkId)) > 0) {
                throw new BizException(ErrorCode.CONFLICT, "该成分已关联此来源");
            }
        }
        String beforeJson = toJson(link);
        String verifiedStatus = normalizeVerifiedStatus(request.verifiedStatus());
        link.setSourceId(request.sourceId());
        link.setSourceItemRef(trimToNull(request.sourceItemRef()));
        link.setIsPrimary(request.isPrimary() != null && request.isPrimary() == 1 ? 1 : 0);
        link.setVerifiedStatus(verifiedStatus);
        if ("VERIFIED".equals(verifiedStatus)) {
            link.setVerifiedBy(operatorUserId);
            link.setVerifiedAt(LocalDateTime.now());
        } else {
            link.setVerifiedBy(null);
            link.setVerifiedAt(null);
        }
        ingredientSourceMapper.updateById(link);
        auditJson(operatorUserId, "INGREDIENT_SOURCE", linkId, "UPDATE", beforeJson, link, "更新成分来源核验状态");
        return new SourceLinkView(link.getIngredientSourceId(), source.getSourceId(), source.getSourceName(),
                source.getSourceType(), link.getSourceItemRef(), link.getIsPrimary(), link.getVerifiedStatus(),
                link.getVerifiedBy(), link.getVerifiedAt());
    }

    @Transactional
    public void removeIngredientSource(Long operatorUserId, Long ingredientId, Long linkId) {
        IngredientSource link = ingredientSourceMapper.selectById(linkId);
        if (link == null || !Objects.equals(link.getIngredientId(), ingredientId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分来源关联不存在");
        }
        ingredientSourceMapper.deleteById(linkId);
        audit(operatorUserId, "INGREDIENT_SOURCE", linkId, "DELETE", link, null, "取消成分来源关联");
    }

    private String normalizeSourceType(String type) {
        String normalized = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (!SOURCE_TYPES.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION,
                    "sourceType 只能是 REGULATORY_LABEL、OFFICIAL_DATABASE、PUBLIC_DATABASE、MANUAL_REVIEW 或 OTHER");
        }
        return normalized;
    }

    private String normalizeVerifiedStatus(String status) {
        String normalized = status == null || status.isBlank()
                ? "PENDING" : status.trim().toUpperCase(Locale.ROOT);
        if (!SOURCE_VERIFIED.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, "verifiedStatus 只能是 PENDING、VERIFIED 或 REJECTED");
        }
        return normalized;
    }

    // ------------------------------ 外部候选药品（仅管理端显式导入） ------------------------------

    /**
     * 只读预览外部数据源候选药品，不写库。外部抓取默认关闭（app.knowledge.external-drug.enabled=false）。
     */
    public ExternalPreviewView previewExternalDrugs(String keyword) {
        String provider = externalDrugFetcher.sourceName();
        if (!externalDrugImportEnabled) {
            return new ExternalPreviewView(false, provider,
                    "外部药品导入未启用（app.knowledge.external-drug.enabled=false）", List.of());
        }
        String kw = trimToNull(keyword);
        if (kw == null) {
            throw new BizException(ErrorCode.VALIDATION, "keyword 不能为空");
        }
        List<FetchedDrug> fetched;
        try {
            fetched = externalDrugFetcher.search(kw);
        } catch (Exception ex) {
            log.warn("外部候选预览失败 keyword={}: {}", kw, ex.getMessage());
            fetched = List.of();
        }
        List<ExternalDrugView> candidates = fetched == null ? List.of()
                : fetched.stream().filter(Objects::nonNull).map(ExternalDrugView::from).toList();
        String message = candidates.isEmpty()
                ? "未找到外部候选药品（外部服务不可用或未收录）"
                : "仅预览，未写入本地库；导入后药品为待审（停用）状态，需在药品管理中复核后启用";
        return new ExternalPreviewView(true, provider, message, candidates);
    }

    /**
     * 管理员显式导入一条外部候选药品：以 drug_status=0（待审）落库，登记/复用外部知识来源，
     * 建立 PENDING 来源关联，并写 knowledge_audit_log。
     */
    @Transactional
    public ExternalImportResult importExternalDrug(Long operatorUserId, ExternalImportRequest request) {
        if (!externalDrugImportEnabled) {
            throw new BizException(ErrorCode.FORBIDDEN,
                    "外部药品导入未启用（app.knowledge.external-drug.enabled=false）");
        }
        List<FetchedDrug> fetched;
        try {
            fetched = externalDrugFetcher.search(request.keyword().trim());
        } catch (Exception ex) {
            log.warn("外部候选导入查询失败 keyword={}: {}", request.keyword(), ex.getMessage());
            throw new BizException(ErrorCode.INTERNAL, "外部数据源不可用，请稍后重试");
        }
        FetchedDrug candidate = fetched == null ? null : fetched.stream()
                .filter(item -> item != null && Objects.equals(item.externalId(), request.externalId()))
                .findFirst().orElse(null);
        if (candidate == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "未找到对应的外部候选药品，请重新预览");
        }
        DrugIngestionService.ImportedDrug imported = drugIngestionService.importCandidate(candidate, 0);
        KnowledgeSource source = findOrCreateExternalSource(operatorUserId, candidate);
        boolean linkCreated = ensureExternalDrugSource(operatorUserId, imported.drugId(), source, candidate);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("drugId", imported.drugId());
        summary.put("externalId", candidate.externalId());
        summary.put("externalSource", candidate.sourceName());
        summary.put("drugStatus", 0);
        summary.put("created", imported.created());
        summary.put("sourceId", source.getSourceId());
        summary.put("ingredientCount", imported.ingredientCount());
        auditJson(operatorUserId, "DRUG", imported.drugId(), "EXTERNAL_IMPORT", null, summary,
                "管理端显式导入外部候选药品（待审核 drugStatus=0）");
        return new ExternalImportResult(imported.drugId(), imported.created(), 0,
                imported.ingredientCount(), source.getSourceId(), linkCreated);
    }

    private KnowledgeSource findOrCreateExternalSource(Long operatorUserId, FetchedDrug candidate) {
        List<KnowledgeSource> existing = knowledgeSourceMapper.selectList(Wrappers.<KnowledgeSource>lambdaQuery()
                .eq(KnowledgeSource::getSourceName, EXTERNAL_SOURCE_NAME)
                .orderByAsc(KnowledgeSource::getSourceId));
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        KnowledgeSource source = new KnowledgeSource();
        source.setSourceName(EXTERNAL_SOURCE_NAME);
        source.setSourceType("OFFICIAL_DATABASE");
        source.setPublisher(EXTERNAL_SOURCE_PUBLISHER);
        source.setSourceUrl(EXTERNAL_SOURCE_URL);
        source.setDocumentTitle("openFDA Drug Label API（" + candidate.sourceName() + "）");
        source.setRetrievedAt(LocalDateTime.now());
        source.setCreatedBy(operatorUserId);
        source.setSourceStatus(1);
        knowledgeSourceMapper.insert(source);
        audit(operatorUserId, "SOURCE", source.getSourceId(), "INSERT", null, source, "登记外部数据源");
        return source;
    }

    private boolean ensureExternalDrugSource(Long operatorUserId, Long drugId, KnowledgeSource source,
                                             FetchedDrug candidate) {
        if (drugSourceMapper.selectCount(Wrappers.<DrugSource>lambdaQuery()
                .eq(DrugSource::getDrugId, drugId)
                .eq(DrugSource::getSourceId, source.getSourceId())) > 0) {
            return false;
        }
        DrugSource link = new DrugSource();
        link.setDrugId(drugId);
        link.setSourceId(source.getSourceId());
        String ref = candidate.externalId();
        link.setSourceItemRef(ref != null && ref.length() > 200 ? ref.substring(0, 200) : ref);
        link.setIsPrimary(1);
        link.setVerifiedStatus("PENDING");
        drugSourceMapper.insert(link);
        audit(operatorUserId, "DRUG_SOURCE", link.getDrugSourceId(), "INSERT", null, link,
                "外部导入登记药品来源（待核验）");
        return true;
    }

    // ------------------------------ 审计与工具 --------------------------------

    private void audit(Long operatorUserId, String entityType, Long entityId, String operationType,
                       Object before, Object after, String reason) {
        auditJson(operatorUserId, entityType, entityId, operationType,
                toJson(before), after, reason);
    }

    private void auditJson(Long operatorUserId, String entityType, Long entityId, String operationType,
                           String beforeJson, Object after, String reason) {
        try {
            KnowledgeAuditLog log = new KnowledgeAuditLog();
            log.setOperatorUserId(operatorUserId);
            log.setEntityType(entityType);
            log.setEntityId(entityId);
            log.setOperationType(operationType);
            log.setBeforeData(beforeJson);
            log.setAfterData(after == null ? null : toJson(after));
            log.setChangeReason(reason);
            auditLogMapper.insert(log);
        } catch (Exception ex) {
            // 审计失败不阻断主流程，但必须留痕便于排查
            log.warn("知识库审计日志写入失败 entity={}#{}: {}", entityType, entityId, ex.getMessage());
        }
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            log.warn("审计快照序列化失败: {}", ex.getMessage());
            return null;
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeRole(String role) {
        String normalized = role == null || role.isBlank()
                ? "ACTIVE" : role.trim().toUpperCase(Locale.ROOT);
        if (!INGREDIENT_ROLES.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, "ingredientRole 只能是 ACTIVE 或 EXCIPIENT");
        }
        return normalized;
    }

    private String normalizeMatchType(String matchType) {
        String normalized = matchType == null || matchType.isBlank()
                ? "DIRECT" : matchType.trim().toUpperCase(Locale.ROOT);
        if (!MATCH_TYPES.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION,
                    "matchType 只能是 DIRECT、CROSS_REACTIVITY、RELATED 或 UNCERTAIN");
        }
        return normalized;
    }

    private String normalizeRiskLevel(String riskLevel) {
        String normalized = riskLevel == null || riskLevel.isBlank()
                ? "UNKNOWN" : riskLevel.trim().toUpperCase(Locale.ROOT);
        if (!RISK_LEVELS.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, "riskLevel 只能是 HIGH、MEDIUM、LOW 或 UNKNOWN");
        }
        return normalized;
    }

    private String normalizeIngredientType(String type) {
        String normalized = type == null || type.isBlank()
                ? "ACTIVE" : type.trim().toUpperCase(Locale.ROOT);
        if (!INGREDIENT_TYPES.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, "ingredientType 只能是 ACTIVE 或 EXCIPIENT");
        }
        return normalized;
    }

    private String normalizeCategory(String category) {
        String normalized = category == null || category.isBlank()
                ? "DRUG" : category.trim().toUpperCase(Locale.ROOT);
        if (!ALLERGEN_CATEGORIES.contains(normalized)) {
            throw new BizException(ErrorCode.VALIDATION, "categoryCode 只能是 DRUG、FOOD 或 OTHER");
        }
        return normalized;
    }
}
