package com.hnucm.allergy.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.admin.dto.AdminAllergenView;
import com.hnucm.allergy.admin.dto.AdminDrugView;
import com.hnucm.allergy.admin.dto.AdminIngredientView;
import com.hnucm.allergy.admin.dto.AdminRuleView;
import com.hnucm.allergy.admin.dto.AllergenUpsertRequest;
import com.hnucm.allergy.admin.dto.DrugIngredientAddRequest;
import com.hnucm.allergy.admin.dto.DrugIngredientLinkView;
import com.hnucm.allergy.admin.dto.DrugUpsertRequest;
import com.hnucm.allergy.admin.dto.IngredientUpsertRequest;
import com.hnucm.allergy.admin.dto.RuleCreateRequest;
import com.hnucm.allergy.admin.dto.RuleReviewRequest;
import com.hnucm.allergy.allergen.Allergen;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.common.PageView;
import com.hnucm.allergy.knowledge.Drug;
import com.hnucm.allergy.knowledge.DrugIngredient;
import com.hnucm.allergy.knowledge.Ingredient;
import com.hnucm.allergy.knowledge.IngredientAllergen;
import com.hnucm.allergy.knowledge.KnowledgeSource;
import com.hnucm.allergy.mapper.AllergenMapper;
import com.hnucm.allergy.mapper.DrugIngredientMapper;
import com.hnucm.allergy.mapper.DrugMapper;
import com.hnucm.allergy.mapper.IngredientAllergenMapper;
import com.hnucm.allergy.mapper.IngredientMapper;
import com.hnucm.allergy.mapper.KnowledgeAuditLogMapper;
import com.hnucm.allergy.mapper.KnowledgeSourceMapper;
import com.hnucm.allergy.mapper.SysUserMapper;
import com.hnucm.allergy.user.SysUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 管理端知识库维护：药品、成分、过敏原、药品-成分关联与成分-过敏原规则审核。
 * 所有写操作都会写入 knowledge_audit_log 审计日志。
 */
@Service
public class AdminKnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(AdminKnowledgeService.class);
    private static final int MAX_PAGE_SIZE = 50;

    private static final Set<String> MATCH_TYPES = Set.of("DIRECT", "CROSS_REACTIVITY", "RELATED", "UNCERTAIN");
    private static final Set<String> RISK_LEVELS = Set.of("HIGH", "MEDIUM", "LOW", "UNKNOWN");
    private static final Set<String> REVIEW_STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");
    private static final Set<String> INGREDIENT_ROLES = Set.of("ACTIVE", "EXCIPIENT");
    private static final Set<String> INGREDIENT_TYPES = Set.of("ACTIVE", "EXCIPIENT");
    private static final Set<String> ALLERGEN_CATEGORIES = Set.of("DRUG", "FOOD", "OTHER");

    private final DrugMapper drugMapper;
    private final IngredientMapper ingredientMapper;
    private final AllergenMapper allergenMapper;
    private final DrugIngredientMapper drugIngredientMapper;
    private final IngredientAllergenMapper ingredientAllergenMapper;
    private final KnowledgeSourceMapper knowledgeSourceMapper;
    private final SysUserMapper userMapper;
    private final KnowledgeAuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;

    public AdminKnowledgeService(DrugMapper drugMapper, IngredientMapper ingredientMapper,
                                 AllergenMapper allergenMapper, DrugIngredientMapper drugIngredientMapper,
                                 IngredientAllergenMapper ingredientAllergenMapper,
                                 KnowledgeSourceMapper knowledgeSourceMapper, SysUserMapper userMapper,
                                 KnowledgeAuditLogMapper auditLogMapper, ObjectMapper objectMapper) {
        this.drugMapper = drugMapper;
        this.ingredientMapper = ingredientMapper;
        this.allergenMapper = allergenMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.ingredientAllergenMapper = ingredientAllergenMapper;
        this.knowledgeSourceMapper = knowledgeSourceMapper;
        this.userMapper = userMapper;
        this.auditLogMapper = auditLogMapper;
        this.objectMapper = objectMapper;
    }

    // ------------------------------ 药品 --------------------------------------

    public PageView<AdminDrugView> listDrugs(String keyword, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();

        IPage<Drug> result = drugMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Drug>lambdaQuery()
                        .and(!kw.isEmpty(), w -> w.like(Drug::getGenericName, kw)
                                .or().like(Drug::getBrandName, kw)
                                .or().like(Drug::getApprovalNo, kw)
                                .or().like(Drug::getManufacturer, kw))
                        .orderByDesc(Drug::getDrugId));

        Map<Long, Long> counts = countDrugIngredients(result.getRecords().stream()
                .map(Drug::getDrugId).toList());
        List<AdminDrugView> items = result.getRecords().stream()
                .map(drug -> AdminDrugView.of(drug, counts.getOrDefault(drug.getDrugId(), 0L)))
                .toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    @Transactional
    public AdminDrugView createDrug(Long operatorUserId, DrugUpsertRequest request) {
        String approvalNo = trimToNull(request.approvalNo());
        if (approvalNo != null && drugMapper.selectCount(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getApprovalNo, approvalNo)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "批准文号已存在");
        }
        Drug drug = new Drug();
        applyFields(drug, request);
        drug.setRegionCode(trimToNull(request.regionCode()) == null ? "CN" : request.regionCode().trim());
        drug.setDrugStatus(request.drugStatus() == null ? 1 : request.drugStatus());
        drugMapper.insert(drug);
        audit(operatorUserId, "DRUG", drug.getDrugId(), "INSERT", null, drug, "新建药品");
        Drug saved = drugMapper.selectById(drug.getDrugId());
        return AdminDrugView.of(saved == null ? drug : saved, 0);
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
        String beforeJson = toJson(drug);
        applyFields(drug, request);
        if (trimToNull(request.regionCode()) != null) {
            drug.setRegionCode(request.regionCode().trim());
        }
        if (request.drugStatus() != null) {
            drug.setDrugStatus(request.drugStatus());
        }
        drugMapper.updateById(drug);
        auditJson(operatorUserId, "DRUG", drugId, "UPDATE", beforeJson, drug, "编辑药品");
        Drug saved = drugMapper.selectById(drugId);
        long count = countDrugIngredients(List.of(drugId)).getOrDefault(drugId, 0L);
        return AdminDrugView.of(saved == null ? drug : saved, count);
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
        List<AdminIngredientView> items = result.getRecords().stream()
                .map(ingredient -> AdminIngredientView.of(ingredient,
                        counts.getOrDefault(ingredient.getIngredientId(), 0L)))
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
        List<AdminAllergenView> items = result.getRecords().stream()
                .map(AdminAllergenView::from)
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
        Ingredient ingredient = new Ingredient();
        ingredient.setStandardName(standardName);
        ingredient.setEnglishName(trimToNull(request.englishName()));
        ingredient.setIngredientType(normalizeIngredientType(request.ingredientType()));
        ingredient.setDescription(trimToNull(request.description()));
        ingredient.setRecordStatus(request.recordStatus() == null ? 1 : request.recordStatus());
        ingredientMapper.insert(ingredient);

        audit(operatorUserId, "INGREDIENT", ingredient.getIngredientId(), "INSERT", null, ingredient,
                "新增成分");
        Ingredient saved = ingredientMapper.selectById(ingredient.getIngredientId());
        return AdminIngredientView.of(saved == null ? ingredient : saved, 0);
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
        String beforeJson = toJson(ingredient);
        ingredient.setStandardName(standardName);
        ingredient.setEnglishName(trimToNull(request.englishName()));
        ingredient.setIngredientType(normalizeIngredientType(request.ingredientType()));
        ingredient.setDescription(trimToNull(request.description()));
        if (request.recordStatus() != null) {
            ingredient.setRecordStatus(request.recordStatus());
        }
        ingredientMapper.updateById(ingredient);

        auditJson(operatorUserId, "INGREDIENT", ingredientId, "UPDATE", beforeJson, ingredient, "编辑成分");
        Ingredient saved = ingredientMapper.selectById(ingredientId);
        long ruleCount = countIngredientRules(List.of(ingredientId))
                .getOrDefault(ingredientId, 0L);
        return AdminIngredientView.of(saved == null ? ingredient : saved, ruleCount);
    }

    @Transactional
    public AdminAllergenView createAllergen(Long operatorUserId, AllergenUpsertRequest request) {
        String standardName = request.standardName().trim();
        if (allergenMapper.selectCount(Wrappers.<Allergen>lambdaQuery()
                .eq(Allergen::getStandardName, standardName)) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "过敏原标准名称已存在");
        }
        Allergen allergen = new Allergen();
        allergen.setStandardName(standardName);
        allergen.setCategoryCode(normalizeCategory(request.categoryCode()));
        allergen.setDescription(trimToNull(request.description()));
        allergen.setRiskNote(trimToNull(request.riskNote()));
        allergen.setRecordStatus(request.recordStatus() == null ? 1 : request.recordStatus());
        allergenMapper.insert(allergen);

        audit(operatorUserId, "ALLERGEN", allergen.getAllergenId(), "INSERT", null, allergen, "新增过敏原");
        Allergen saved = allergenMapper.selectById(allergen.getAllergenId());
        return AdminAllergenView.from(saved == null ? allergen : saved);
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
        String beforeJson = toJson(allergen);
        allergen.setStandardName(standardName);
        allergen.setCategoryCode(normalizeCategory(request.categoryCode()));
        allergen.setDescription(trimToNull(request.description()));
        allergen.setRiskNote(trimToNull(request.riskNote()));
        if (request.recordStatus() != null) {
            allergen.setRecordStatus(request.recordStatus());
        }
        allergenMapper.updateById(allergen);

        auditJson(operatorUserId, "ALLERGEN", allergenId, "UPDATE", beforeJson, allergen, "编辑过敏原");
        Allergen saved = allergenMapper.selectById(allergenId);
        return AdminAllergenView.from(saved == null ? allergen : saved);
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

        LambdaQueryWrapper<IngredientAllergen> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(status != null, IngredientAllergen::getReviewStatus, status);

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
        if (request.sourceId() != null && knowledgeSourceMapper.selectById(request.sourceId()) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "知识来源不存在");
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
        rule.setReviewStatus("PENDING");
        ingredientAllergenMapper.insert(rule);

        audit(operatorUserId, "RULE", rule.getRelationId(), "INSERT", null, rule, "新建待审核规则");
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

        List<AdminRuleView> views = new ArrayList<>();
        for (IngredientAllergen rule : rules) {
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
                    rule.getReviewedAt(), rule.getCreatedAt()));
        }
        return views;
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
