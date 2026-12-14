package com.hnucm.allergy.kg;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hnucm.allergy.allergen.Allergen;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.common.PageView;
import com.hnucm.allergy.knowledge.Drug;
import com.hnucm.allergy.knowledge.DrugAlias;
import com.hnucm.allergy.knowledge.DrugIngredient;
import com.hnucm.allergy.knowledge.DrugSource;
import com.hnucm.allergy.knowledge.Ingredient;
import com.hnucm.allergy.knowledge.IngredientAllergen;
import com.hnucm.allergy.knowledge.KnowledgeSource;
import com.hnucm.allergy.kg.dto.KnowledgeViews;
import com.hnucm.allergy.mapper.AllergenMapper;
import com.hnucm.allergy.mapper.AllergenReactionMapper;
import com.hnucm.allergy.mapper.DrugAliasMapper;
import com.hnucm.allergy.mapper.DrugCategoryMapper;
import com.hnucm.allergy.mapper.DrugIngredientMapper;
import com.hnucm.allergy.mapper.DrugInstructionMapper;
import com.hnucm.allergy.mapper.DrugMapper;
import com.hnucm.allergy.mapper.DrugSourceMapper;
import com.hnucm.allergy.mapper.IngredientAllergenMapper;
import com.hnucm.allergy.mapper.IngredientCategoryMapper;
import com.hnucm.allergy.mapper.IngredientMapper;
import com.hnucm.allergy.mapper.IngredientSourceMapper;
import com.hnucm.allergy.mapper.KnowledgeReactionMapper;
import com.hnucm.allergy.mapper.KnowledgeSourceMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 知识图谱只读查询：药品 → 成分 → 类别/过敏原 → 规则/反应 → 证据。
 * 所有正式结论只使用 APPROVED 规则；其他状态如实返回 reviewStatus 与 formal=false。
 */
@Service
public class KnowledgeQueryService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final String APPROVED = "APPROVED";

    private final DrugMapper drugMapper;
    private final DrugAliasMapper drugAliasMapper;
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

    public KnowledgeQueryService(DrugMapper drugMapper, DrugAliasMapper drugAliasMapper,
                                 IngredientMapper ingredientMapper, AllergenMapper allergenMapper,
                                 DrugIngredientMapper drugIngredientMapper,
                                 IngredientAllergenMapper ingredientAllergenMapper,
                                 KnowledgeSourceMapper sourceMapper, DrugSourceMapper drugSourceMapper,
                                 DrugCategoryMapper categoryMapper, IngredientCategoryMapper ingredientCategoryMapper,
                                 KnowledgeReactionMapper reactionMapper, AllergenReactionMapper allergenReactionMapper,
                                 DrugInstructionMapper instructionMapper,
                                 IngredientSourceMapper ingredientSourceMapper) {
        this.drugMapper = drugMapper;
        this.drugAliasMapper = drugAliasMapper;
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
    }

    public PageView<KnowledgeViews.DrugSummary> searchDrugs(String keyword, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String kw = keyword == null ? "" : keyword.trim();
        List<Long> aliasDrugIds = kw.isEmpty() ? List.of()
                : drugAliasMapper.selectList(Wrappers.<DrugAlias>lambdaQuery()
                        .like(DrugAlias::getAliasName, kw)
                        .last("LIMIT 100"))
                .stream().map(DrugAlias::getDrugId).distinct().toList();

        IPage<Drug> result = drugMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<Drug>lambdaQuery()
                        .and(!kw.isEmpty(), w -> {
                            w.like(Drug::getGenericName, kw)
                                    .or().like(Drug::getBrandName, kw)
                                    .or().like(Drug::getApprovalNo, kw)
                                    .or().like(Drug::getManufacturer, kw);
                            if (!aliasDrugIds.isEmpty()) {
                                w.or().in(Drug::getDrugId, aliasDrugIds);
                            }
                        })
                        .orderByDesc(Drug::getDrugId));
        List<KnowledgeViews.DrugSummary> items = buildSummaries(result.getRecords());
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    public KnowledgeViews.DrugDetail getDrug(Long drugId) {
        Drug drug = requireDrug(drugId);
        KnowledgeViews.DrugSummary summary = buildSummaries(List.of(drug)).get(0);
        List<KnowledgeViews.IngredientItem> ingredients = buildIngredients(
                drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                        .eq(DrugIngredient::getDrugId, drugId)
                        .orderByAsc(DrugIngredient::getSortNo)));
        List<KnowledgeViews.InstructionItem> instructions = buildInstructions(drugId);
        List<KnowledgeViews.EvidenceItem> evidence = collectDrugEvidence(drugId, ingredients);
        return new KnowledgeViews.DrugDetail(summary, ingredients, instructions, evidence);
    }

    public List<KnowledgeViews.IngredientItem> listDrugIngredients(Long drugId) {
        requireDrug(drugId);
        return buildIngredients(drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drugId)
                .orderByAsc(DrugIngredient::getSortNo)));
    }

    public KnowledgeViews.IngredientDetail getIngredient(Long ingredientId) {
        Ingredient ingredient = ingredientMapper.selectById(ingredientId);
        if (ingredient == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分不存在");
        }
        List<DrugIngredient> links = drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getIngredientId, ingredientId));
        List<KnowledgeViews.CategoryItem> categories = buildCategories(List.of(ingredientId))
                .getOrDefault(ingredientId, List.of());
        KnowledgeViews.IngredientItem item = new KnowledgeViews.IngredientItem(ingredient.getIngredientId(),
                ingredient.getStandardName(), ingredient.getEnglishName(), ingredient.getIngredientType(),
                ingredient.getDescription(), ingredient.getRecordStatus(), categories, links.size());
        List<Drug> drugs = links.isEmpty() ? List.of()
                : drugMapper.selectBatchIds(links.stream().map(DrugIngredient::getDrugId).collect(Collectors.toSet()));
        List<KnowledgeViews.RelationItem> allergens = buildRelations(ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getIngredientId, ingredientId)
                        .orderByAsc(IngredientAllergen::getRelationId)));
        return new KnowledgeViews.IngredientDetail(item, buildSummaries(drugs), allergens);
    }

    public PageView<KnowledgeViews.RelationItem> listIngredientAllergens(Long ingredientId, int page, int size) {
        getIngredient(ingredientId);
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        IPage<IngredientAllergen> result = ingredientAllergenMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getIngredientId, ingredientId)
                        .orderByAsc(IngredientAllergen::getRelationId));
        return new PageView<>(result.getTotal(), pageNo, pageSize,
                buildRelations(result.getRecords()));
    }

    public KnowledgeViews.AllergenDetail getAllergen(Long allergenId) {
        Allergen allergen = requireAllergen(allergenId);
        List<AllergenReaction> links = allergenReactionMapper.selectList(
                Wrappers.<AllergenReaction>lambdaQuery()
                        .eq(AllergenReaction::getAllergenId, allergenId)
                        .orderByAsc(AllergenReaction::getAllergenReactionId));
        List<KnowledgeViews.ReactionItem> reactions = buildReactions(links);
        List<KnowledgeViews.EvidenceItem> evidence = collectAllergenEvidence(allergenId, links);
        long approved = ingredientAllergenMapper.selectCount(Wrappers.<IngredientAllergen>lambdaQuery()
                .eq(IngredientAllergen::getAllergenId, allergenId)
                .eq(IngredientAllergen::getReviewStatus, APPROVED));
        return new KnowledgeViews.AllergenDetail(allergen.getAllergenId(), allergen.getStandardName(),
                allergen.getCategoryCode(), allergen.getDescription(), allergen.getRiskNote(),
                allergen.getRecordStatus(), reactions, evidence, approved);
    }

    public PageView<KnowledgeViews.EvidenceItem> listAllergenEvidence(Long allergenId, int page, int size) {
        requireAllergen(allergenId);
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        List<KnowledgeViews.EvidenceItem> all = collectAllergenEvidence(allergenId, allergenReactionMapper.selectList(
                Wrappers.<AllergenReaction>lambdaQuery()
                        .eq(AllergenReaction::getAllergenId, allergenId)));
        int from = Math.min((pageNo - 1) * pageSize, all.size());
        int to = Math.min(from + pageSize, all.size());
        return new PageView<>(all.size(), pageNo, pageSize, all.subList(from, to));
    }

    public KnowledgeViews.PathResult getDrugAllergenPath(Long drugId, Long allergenId, boolean includeUnreviewed) {
        Drug drug = requireDrug(drugId);
        Allergen allergen = requireAllergen(allergenId);
        List<DrugIngredient> links = drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drugId)
                .orderByAsc(DrugIngredient::getSortNo));
        KnowledgeViews.DrugSummary summary = buildSummaries(List.of(drug)).get(0);
        if (links.isEmpty()) {
            return new KnowledgeViews.PathResult(false, "INGREDIENT_MISSING", summary,
                    allergenId, allergen.getStandardName(), List.of());
        }
        Set<Long> ingredientIds = links.stream().map(DrugIngredient::getIngredientId).collect(Collectors.toSet());
        List<IngredientAllergen> rules = ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .in(IngredientAllergen::getIngredientId, ingredientIds)
                        .eq(IngredientAllergen::getAllergenId, allergenId)
                        .orderByAsc(IngredientAllergen::getRelationId));
        List<IngredientAllergen> visible = rules.stream()
                .filter(rule -> includeUnreviewed || APPROVED.equals(rule.getReviewStatus()))
                .toList();
        List<KnowledgeViews.PathItem> paths = visible.stream()
                .map(rule -> toPath(rule, buildRelations(List.of(rule)).get(0)))
                .toList();
        if (!paths.isEmpty()) {
            return new KnowledgeViews.PathResult(true, "FOUND", summary, allergenId,
                    allergen.getStandardName(), paths);
        }
        String status = rules.isEmpty() ? "NOT_FOUND" : "NOT_APPROVED";
        return new KnowledgeViews.PathResult(false, status, summary, allergenId,
                allergen.getStandardName(), List.of());
    }

    public KnowledgeViews.RelationItem getRelation(Long relationId) {
        IngredientAllergen relation = ingredientAllergenMapper.selectById(relationId);
        if (relation == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "知识关系不存在");
        }
        return buildRelations(List.of(relation)).get(0);
    }

    /**
     * RAG 知识图谱增强：返回药品所有成分关联的过敏原关系。
     * 默认仅 APPROVED；includeUnreviewed 仅供管理员查看，并保留 formal=false。
     */
    public List<KnowledgeViews.RelationItem> listDrugRelations(Long drugId, boolean includeUnreviewed) {
        requireDrug(drugId);
        List<DrugIngredient> links = drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drugId)
                .orderByAsc(DrugIngredient::getSortNo));
        if (links.isEmpty()) {
            return List.of();
        }
        Set<Long> ingredientIds = links.stream().map(DrugIngredient::getIngredientId)
                .collect(Collectors.toSet());
        return visibleRelations(ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .in(IngredientAllergen::getIngredientId, ingredientIds)
                        .orderByAsc(IngredientAllergen::getRelationId)), includeUnreviewed);
    }

    public List<KnowledgeViews.RelationItem> listIngredientRelations(Long ingredientId,
                                                                     boolean includeUnreviewed) {
        Ingredient ingredient = ingredientId == null ? null : ingredientMapper.selectById(ingredientId);
        if (ingredient == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成分不存在");
        }
        return visibleRelations(ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getIngredientId, ingredientId)
                        .orderByAsc(IngredientAllergen::getRelationId)), includeUnreviewed);
    }

    public List<KnowledgeViews.RelationItem> listAllergenRelations(Long allergenId,
                                                                   boolean includeUnreviewed) {
        requireAllergen(allergenId);
        return visibleRelations(ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery()
                        .eq(IngredientAllergen::getAllergenId, allergenId)
                        .orderByAsc(IngredientAllergen::getRelationId)), includeUnreviewed);
    }

    private List<KnowledgeViews.RelationItem> visibleRelations(List<IngredientAllergen> rules,
                                                               boolean includeUnreviewed) {
        List<IngredientAllergen> visible = rules.stream()
                .filter(rule -> includeUnreviewed || APPROVED.equals(rule.getReviewStatus()))
                .toList();
        return buildRelations(visible);
    }

    public List<KnowledgeViews.CategoryItem> listCategories() {
        return categoryMapper.selectList(Wrappers.<DrugCategory>lambdaQuery()
                        .eq(DrugCategory::getRecordStatus, 1)
                        .orderByAsc(DrugCategory::getCategoryCode))
                .stream().map(category -> new KnowledgeViews.CategoryItem(category.getCategoryId(),
                        category.getCategoryCode(), category.getCategoryName(), category.getCategoryType(),
                        APPROVED, true)).toList();
    }

    // ------------------------------------------------------------------ 组装

    private List<KnowledgeViews.DrugSummary> buildSummaries(List<Drug> drugs) {
        if (drugs.isEmpty()) {
            return List.of();
        }
        Set<Long> drugIds = drugs.stream().map(Drug::getDrugId).collect(Collectors.toSet());
        List<DrugIngredient> links = drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .in(DrugIngredient::getDrugId, drugIds));
        Set<Long> ingredientIds = links.stream().map(DrugIngredient::getIngredientId).collect(Collectors.toSet());
        List<IngredientAllergen> approvedRules = ingredientIds.isEmpty() ? List.of()
                : ingredientAllergenMapper.selectList(Wrappers.<IngredientAllergen>lambdaQuery()
                        .in(IngredientAllergen::getIngredientId, ingredientIds)
                        .eq(IngredientAllergen::getReviewStatus, APPROVED));
        Map<Long, Set<Long>> ingredientIdsByDrug = new HashMap<>();
        Map<Long, Long> ingredientsCount = new HashMap<>();
        for (DrugIngredient link : links) {
            ingredientIdsByDrug.computeIfAbsent(link.getDrugId(), k -> new LinkedHashSet<>())
                    .add(link.getIngredientId());
            ingredientsCount.merge(link.getDrugId(), 1L, Long::sum);
        }
        return drugs.stream().map(drug -> {
            Set<Long> ids = ingredientIdsByDrug.getOrDefault(drug.getDrugId(), Set.of());
            long approved = approvedRules.stream().filter(rule -> ids.contains(rule.getIngredientId())).count();
            return new KnowledgeViews.DrugSummary(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                    drug.getDosageForm(), drug.getStrength(), drug.getManufacturer(), drug.getApprovalNo(),
                    drug.getDrugStatus(), drug.getLabelVersion(), ingredientsCount.getOrDefault(drug.getDrugId(), 0L),
                    approved);
        }).toList();
    }

    private List<KnowledgeViews.IngredientItem> buildIngredients(List<DrugIngredient> links) {
        if (links.isEmpty()) {
            return List.of();
        }
        Set<Long> ingredientIds = links.stream().map(DrugIngredient::getIngredientId).collect(Collectors.toSet());
        Map<Long, Ingredient> ingredients = ingredientMapper.selectBatchIds(ingredientIds).stream()
                .collect(Collectors.toMap(Ingredient::getIngredientId, Function.identity(), (a, b) -> a));
        Map<Long, List<KnowledgeViews.CategoryItem>> categories = buildCategories(ingredientIds);
        Map<Long, Long> drugCounts = new HashMap<>();
        for (DrugIngredient link : links) {
            drugCounts.merge(link.getIngredientId(), 1L, Long::sum);
        }
        return links.stream().map(link -> {
            Ingredient ingredient = ingredients.get(link.getIngredientId());
            if (ingredient == null) {
                return new KnowledgeViews.IngredientItem(link.getIngredientId(), "未记录成分", null,
                        link.getIngredientRole(), null, 0, List.of(), 0);
            }
            return new KnowledgeViews.IngredientItem(ingredient.getIngredientId(), ingredient.getStandardName(),
                    ingredient.getEnglishName(), ingredient.getIngredientType(), ingredient.getDescription(),
                    ingredient.getRecordStatus(), categories.getOrDefault(ingredient.getIngredientId(), List.of()),
                    drugCounts.getOrDefault(ingredient.getIngredientId(), 0L));
        }).toList();
    }

    private Map<Long, List<KnowledgeViews.CategoryItem>> buildCategories(Collection<Long> ingredientIds) {
        if (ingredientIds.isEmpty()) {
            return Map.of();
        }
        List<IngredientCategory> links = ingredientCategoryMapper.selectList(
                Wrappers.<IngredientCategory>lambdaQuery().in(IngredientCategory::getIngredientId, ingredientIds));
        if (links.isEmpty()) {
            return Map.of();
        }
        Map<Long, DrugCategory> categories = categoryMapper.selectBatchIds(
                        links.stream().map(IngredientCategory::getCategoryId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(DrugCategory::getCategoryId, Function.identity(), (a, b) -> a));
        Map<Long, List<KnowledgeViews.CategoryItem>> result = new HashMap<>();
        for (IngredientCategory link : links) {
            DrugCategory category = categories.get(link.getCategoryId());
            if (category == null) {
                continue;
            }
            result.computeIfAbsent(link.getIngredientId(), k -> new ArrayList<>())
                    .add(new KnowledgeViews.CategoryItem(category.getCategoryId(), category.getCategoryCode(),
                            category.getCategoryName(), category.getCategoryType(), link.getReviewStatus(),
                            APPROVED.equals(link.getReviewStatus())));
        }
        return result;
    }

    private List<KnowledgeViews.RelationItem> buildRelations(List<IngredientAllergen> rules) {
        if (rules.isEmpty()) {
            return List.of();
        }
        Map<Long, Ingredient> ingredients = ingredientMapper.selectBatchIds(
                        rules.stream().map(IngredientAllergen::getIngredientId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Ingredient::getIngredientId, Function.identity(), (a, b) -> a));
        Map<Long, Allergen> allergens = allergenMapper.selectBatchIds(
                        rules.stream().map(IngredientAllergen::getAllergenId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Allergen::getAllergenId, Function.identity(), (a, b) -> a));
        Map<Long, KnowledgeSource> sources = loadSources(rules.stream().map(IngredientAllergen::getSourceId).toList());
        return rules.stream().map(rule -> {
            Ingredient ingredient = ingredients.get(rule.getIngredientId());
            Allergen allergen = allergens.get(rule.getAllergenId());
            boolean formal = APPROVED.equals(rule.getReviewStatus());
            KnowledgeSource source = sources.get(rule.getSourceId());
            return new KnowledgeViews.RelationItem(rule.getRelationId(), rule.getIngredientId(),
                    ingredient == null ? "未记录成分" : ingredient.getStandardName(), rule.getAllergenId(),
                    allergen == null ? "未记录过敏原" : allergen.getStandardName(), rule.getMatchType(),
                    rule.getRiskLevel(), rule.getMatchBasis(), rule.getReviewStatus(), formal,
                    source == null ? null : evidence(source, "RULE", rule.getRelationId(),
                            formal ? "VERIFIED" : "PENDING", formal));
        }).toList();
    }

    private List<KnowledgeViews.InstructionItem> buildInstructions(Long drugId) {
        List<DrugInstruction> instructions = instructionMapper.selectList(
                Wrappers.<DrugInstruction>lambdaQuery()
                        .eq(DrugInstruction::getDrugId, drugId)
                        .eq(DrugInstruction::getRecordStatus, 1)
                        .orderByAsc(DrugInstruction::getSectionCode)
                        .orderByDesc(DrugInstruction::getInstructionId));
        Map<Long, KnowledgeSource> sources = loadSources(
                instructions.stream().map(DrugInstruction::getSourceId).toList());
        return instructions.stream().map(item -> {
            boolean formal = APPROVED.equals(item.getReviewStatus());
            KnowledgeSource source = sources.get(item.getSourceId());
            return new KnowledgeViews.InstructionItem(item.getInstructionId(), item.getSectionCode(),
                    item.getSectionTitle(), item.getContent(), item.getLabelVersion(), item.getReviewStatus(),
                    formal, source == null ? null : evidence(source, "INSTRUCTION", item.getInstructionId(),
                    formal ? "VERIFIED" : "PENDING", formal));
        }).toList();
    }

    private List<KnowledgeViews.EvidenceItem> collectDrugEvidence(Long drugId,
                                                                  List<KnowledgeViews.IngredientItem> ingredients) {
        List<KnowledgeViews.EvidenceItem> evidence = new ArrayList<>();
        List<DrugSource> drugSources = drugSourceMapper.selectList(Wrappers.<DrugSource>lambdaQuery()
                .eq(DrugSource::getDrugId, drugId).orderByDesc(DrugSource::getIsPrimary));
        Map<Long, KnowledgeSource> sources = loadSources(
                drugSources.stream().map(DrugSource::getSourceId).toList());
        for (DrugSource link : drugSources) {
            KnowledgeSource source = sources.get(link.getSourceId());
            if (source != null) {
                boolean formal = "VERIFIED".equals(link.getVerifiedStatus());
                evidence.add(evidence(source, "DRUG", drugId, link.getVerifiedStatus(), formal));
            }
        }
        for (KnowledgeViews.InstructionItem instruction : buildInstructions(drugId)) {
            if (instruction.source() != null) {
                evidence.add(instruction.source());
            }
        }
        List<Long> ingredientIds = ingredients.stream().map(KnowledgeViews.IngredientItem::ingredientId).toList();
        if (!ingredientIds.isEmpty()) {
            List<IngredientSource> links = ingredientSourceMapper.selectList(
                    Wrappers.<IngredientSource>lambdaQuery().in(IngredientSource::getIngredientId, ingredientIds));
            Map<Long, KnowledgeSource> ingSources = loadSources(
                    links.stream().map(IngredientSource::getSourceId).toList());
            for (IngredientSource link : links) {
                KnowledgeSource source = ingSources.get(link.getSourceId());
                if (source != null) {
                    boolean formal = "VERIFIED".equals(link.getVerifiedStatus());
                    evidence.add(evidence(source, "INGREDIENT", link.getIngredientId(),
                            link.getVerifiedStatus(), formal));
                }
            }
            List<IngredientAllergen> rules = ingredientAllergenMapper.selectList(
                    Wrappers.<IngredientAllergen>lambdaQuery()
                            .in(IngredientAllergen::getIngredientId, ingredientIds)
                            .eq(IngredientAllergen::getReviewStatus, APPROVED));
            for (KnowledgeViews.RelationItem relation : buildRelations(rules)) {
                if (relation.source() != null) {
                    evidence.add(relation.source());
                }
            }
        }
        return dedupeEvidence(evidence);
    }

    private List<KnowledgeViews.EvidenceItem> collectAllergenEvidence(Long allergenId,
                                                                      List<AllergenReaction> reactions) {
        List<KnowledgeViews.EvidenceItem> evidence = new ArrayList<>();
        if (!reactions.isEmpty()) {
            Map<Long, KnowledgeSource> sources = loadSources(
                    reactions.stream().map(AllergenReaction::getSourceId).toList());
            for (AllergenReaction link : reactions) {
                KnowledgeSource source = sources.get(link.getSourceId());
                if (source != null) {
                    boolean formal = APPROVED.equals(link.getReviewStatus());
                    evidence.add(evidence(source, "REACTION", link.getAllergenReactionId(),
                            formal ? "VERIFIED" : "PENDING", formal));
                }
            }
        }
        List<IngredientAllergen> rules = ingredientAllergenMapper.selectList(
                Wrappers.<IngredientAllergen>lambdaQuery().eq(IngredientAllergen::getAllergenId, allergenId));
        for (KnowledgeViews.RelationItem relation : buildRelations(rules)) {
            if (relation.source() != null) {
                evidence.add(relation.source());
            }
        }
        return dedupeEvidence(evidence);
    }

    private List<KnowledgeViews.ReactionItem> buildReactions(List<AllergenReaction> links) {
        if (links.isEmpty()) {
            return List.of();
        }
        Map<Long, KnowledgeReaction> reactions = reactionMapper.selectBatchIds(
                        links.stream().map(AllergenReaction::getReactionId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(KnowledgeReaction::getReactionId, Function.identity(), (a, b) -> a));
        Map<Long, KnowledgeSource> sources = loadSources(
                links.stream().map(AllergenReaction::getSourceId).toList());
        return links.stream().map(link -> {
            KnowledgeReaction reaction = reactions.get(link.getReactionId());
            if (reaction == null) {
                return null;
            }
            boolean formal = APPROVED.equals(link.getReviewStatus());
            KnowledgeSource source = sources.get(link.getSourceId());
            return new KnowledgeViews.ReactionItem(reaction.getReactionId(), reaction.getReactionCode(),
                    reaction.getReactionName(), reaction.getReactionType(), reaction.getSeverityCode(),
                    reaction.getDescription(), link.getRelationType(), link.getReviewStatus(), formal,
                    source == null ? null : evidence(source, "REACTION", link.getAllergenReactionId(),
                            formal ? "VERIFIED" : "PENDING", formal));
        }).filter(item -> item != null).toList();
    }

    private KnowledgeViews.PathItem toPath(IngredientAllergen rule, KnowledgeViews.RelationItem relation) {
        return new KnowledgeViews.PathItem(relation, relation.source(), relation.formal());
    }

    private Map<Long, KnowledgeSource> loadSources(List<Long> ids) {
        Set<Long> sourceIds = ids.stream().filter(id -> id != null).collect(Collectors.toSet());
        if (sourceIds.isEmpty()) {
            return new LinkedHashMap<>();
        }
        return sourceMapper.selectBatchIds(sourceIds).stream()
                .collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity(), (a, b) -> a));
    }

    private KnowledgeViews.EvidenceItem evidence(KnowledgeSource source, String linkedType, Long linkedId,
                                                 String verifiedStatus, boolean formal) {
        return new KnowledgeViews.EvidenceItem(source.getSourceId(), source.getSourceName(),
                source.getSourceType(), source.getPublisher(), source.getDocumentTitle(), source.getDocumentNo(),
                source.getSourceUrl(), source.getRevisionDate(), source.getLicenseNote(), linkedType,
                linkedId, verifiedStatus, formal);
    }

    private List<KnowledgeViews.EvidenceItem> dedupeEvidence(List<KnowledgeViews.EvidenceItem> evidence) {
        Map<String, KnowledgeViews.EvidenceItem> unique = new LinkedHashMap<>();
        for (KnowledgeViews.EvidenceItem item : evidence) {
            unique.putIfAbsent(item.sourceId() + ":" + item.linkedEntityType() + ":" + item.linkedEntityId(), item);
        }
        return unique.values().stream()
                .sorted(Comparator.comparing((KnowledgeViews.EvidenceItem item) -> !item.formal()))
                .toList();
    }

    private Drug requireDrug(Long drugId) {
        Drug drug = drugId == null ? null : drugMapper.selectById(drugId);
        if (drug == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "药品不存在");
        }
        return drug;
    }

    private Allergen requireAllergen(Long allergenId) {
        Allergen allergen = allergenId == null ? null : allergenMapper.selectById(allergenId);
        if (allergen == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "过敏原不存在");
        }
        return allergen;
    }
}
