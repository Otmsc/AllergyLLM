package com.allergyllm.platform.screening;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.DrugAlias;
import com.allergyllm.platform.knowledge.DrugIngredient;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.DrugAliasMapper;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.ProfileAllergyMapper;
import com.allergyllm.platform.mapper.ScreeningDetailMapper;
import com.allergyllm.platform.mapper.ScreeningRecordMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import com.allergyllm.platform.profile.ProfileAllergy;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.dto.ScreeningCandidateView;
import com.allergyllm.platform.screening.dto.ScreeningDetailView;
import com.allergyllm.platform.screening.dto.ScreeningRequest;
import com.allergyllm.platform.screening.dto.ScreeningView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.stream.Collectors;

@Service
public class ScreeningService {

    private static final String STATUS_MATCHED = "MATCHED";
    /** 筛查已完成但未命中任何已审核规则：独立状态，绝不与 MATCHED 混淆（DEC-076 F-03 口径统一）。 */
    private static final String STATUS_NO_KNOWN_MATCH = "NO_KNOWN_MATCH";
    private static final String STATUS_AMBIGUOUS = "AMBIGUOUS";
    private static final String STATUS_NOT_FOUND = "NOT_FOUND";
    private static final String STATUS_INCOMPLETE = "INCOMPLETE";
    private static final String REVIEW_APPROVED = "APPROVED";
    private static final int MAX_PAGE_SIZE = 50;
    private static final Map<String, Integer> RISK_RANK =
            Map.of("LOW", 1, "MEDIUM", 2, "HIGH", 3, "UNKNOWN", 0);

    private final ProfileService profileService;
    private final DrugMapper drugMapper;
    private final DrugAliasMapper drugAliasMapper;
    private final DrugIngredientMapper drugIngredientMapper;
    private final IngredientMapper ingredientMapper;
    private final IngredientAllergenMapper ingredientAllergenMapper;
    private final ProfileAllergyMapper profileAllergyMapper;
    private final AllergenMapper allergenMapper;
    private final KnowledgeSourceMapper knowledgeSourceMapper;
    private final ScreeningRecordMapper screeningRecordMapper;
    private final ScreeningDetailMapper screeningDetailMapper;
    private final SysUserMapper userMapper;
    private final com.allergyllm.platform.family.FamilyActivityService activityService;

    public ScreeningService(ProfileService profileService, DrugMapper drugMapper,
                            DrugAliasMapper drugAliasMapper, DrugIngredientMapper drugIngredientMapper,
                            IngredientMapper ingredientMapper, IngredientAllergenMapper ingredientAllergenMapper,
                            ProfileAllergyMapper profileAllergyMapper, AllergenMapper allergenMapper,
                            KnowledgeSourceMapper knowledgeSourceMapper,
                            ScreeningRecordMapper screeningRecordMapper,
                            ScreeningDetailMapper screeningDetailMapper,
                            SysUserMapper userMapper,
                            com.allergyllm.platform.family.FamilyActivityService activityService) {
        this.profileService = profileService;
        this.drugMapper = drugMapper;
        this.drugAliasMapper = drugAliasMapper;
        this.drugIngredientMapper = drugIngredientMapper;
        this.ingredientMapper = ingredientMapper;
        this.ingredientAllergenMapper = ingredientAllergenMapper;
        this.profileAllergyMapper = profileAllergyMapper;
        this.allergenMapper = allergenMapper;
        this.knowledgeSourceMapper = knowledgeSourceMapper;
        this.screeningRecordMapper = screeningRecordMapper;
        this.screeningDetailMapper = screeningDetailMapper;
        this.userMapper = userMapper;
        this.activityService = activityService;
    }

    @Transactional
    public ScreeningView create(Long userId, ScreeningRequest request) {
        // DEC-076：发起筛查会写入筛查记录，属写操作，要求 EDIT（VIEW 仅可读，SRS 权限矩阵同步）
        String role = profileService.requireAccess(userId, request.profileId(), true);
        ProfileView profile = profileService.get(userId, request.profileId());
        ScreeningRecord record = newRecord(profile.profileId(), userId);
        List<ScreeningDetail> details = new ArrayList<>();
        List<ScreeningCandidateView> candidates =
                resolveAndScreen(profile, request.drugId(), request.drugName(), record, details);

        screeningRecordMapper.insert(record);
        for (ScreeningDetail detail : details) {
            detail.setScreeningId(record.getScreeningId());
            detail.setCreatedAt(LocalDateTime.now());
            screeningDetailMapper.insert(detail);
        }
        ScreenResultLabel label = labelOf(record);
        activityService.record(request.profileId(), userId, role, "SCREENING_CREATE", "SCREENING",
                record.getScreeningId(), "发起用药筛查：" + label.drugName() + "（" + label.result() + "）");
        return toView(record, profile, details, candidates, operatorName(userId));
    }

    /**
     * 只读评估：复用同一套规则比对，不写入筛查记录，供 AI 助手等场景使用。
     * 返回的 screeningId 为空，其余状态与风险结论与正式筛查一致。
     */
    public ScreeningView evaluate(Long userId, Long profileId, Long drugId, String drugName) {
        ProfileView profile = profileService.get(userId, profileId);
        ScreeningRecord record = newRecord(profileId, userId);
        List<ScreeningDetail> details = new ArrayList<>();
        List<ScreeningCandidateView> candidates =
                resolveAndScreen(profile, drugId, drugName, record, details);
        return toView(record, profile, details, candidates, operatorName(userId));
    }

    private ScreeningRecord newRecord(Long profileId, Long userId) {
        ScreeningRecord record = new ScreeningRecord();
        record.setProfileId(profileId);
        record.setOperatorUserId(userId);
        record.setCreatedAt(LocalDateTime.now());
        return record;
    }

    private List<ScreeningCandidateView> resolveAndScreen(ProfileView profile, Long drugId, String rawName,
                                                          ScreeningRecord record, List<ScreeningDetail> details) {
        String inputName = rawName == null ? null : rawName.trim();
        if (drugId == null && (inputName == null || inputName.isEmpty())) {
            throw new BizException(ErrorCode.VALIDATION, "请提供 drugId 或 drugName");
        }

        Drug drug;
        List<ScreeningCandidateView> candidates = List.of();
        if (drugId != null) {
            Drug found = drugMapper.selectById(drugId);
            if (!isActive(found)) {
                // 无效或已停用的药品直接拒绝，避免生成「药品#ID」占位名误导用户（BUG-011）
                throw new BizException(ErrorCode.NOT_FOUND, "药品不存在或已停用，请重新选择");
            }
            drug = found;
            if (inputName == null || inputName.isEmpty()) {
                inputName = found.getGenericName();
            }
        } else {
            MatchResult match = matchByName(inputName);
            drug = match.drug();
            candidates = match.candidates().stream().map(ScreeningCandidateView::from).toList();
        }
        record.setInputDrugName(inputName);

        if (drug == null) {
            boolean ambiguous = !candidates.isEmpty();
            record.setMatchStatus(ambiguous ? STATUS_AMBIGUOUS : STATUS_NOT_FOUND);
            record.setRiskLevel("UNKNOWN");
            record.setMatchedCount(0);
            record.setResultSummary(ambiguous
                    ? "找到多个可能的药品，请确认具体药品后重新筛查。"
                    : "未在知识库中找到该药品，无法完成筛查，请核对药品名称或咨询药师。");
        } else {
            record.setDrugId(drug.getDrugId());
            record.setDrugNameSnapshot(drug.getGenericName());
            record.setManufacturerSnapshot(drug.getManufacturer());
            record.setStrengthSnapshot(drug.getStrength());
            record.setLabelVersionSnapshot(drug.getLabelVersion());
            int hitCount = screenDrug(profile.profileId(), drug, record, details);
            record.setMatchedCount(hitCount);
        }
        return candidates;
    }

    public ScreeningView get(Long userId, Long screeningId) {
        ScreeningRecord record = screeningRecordMapper.selectById(screeningId);
        if (record == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "筛查记录不存在");
        }
        ProfileView profile = profileService.get(userId, record.getProfileId());
        List<ScreeningDetail> details = screeningDetailMapper.selectList(
                Wrappers.<ScreeningDetail>lambdaQuery()
                        .eq(ScreeningDetail::getScreeningId, screeningId)
                        .orderByAsc(ScreeningDetail::getDetailId));
        return toView(record, profile, details, List.of(),
                operatorName(record.getOperatorUserId()));
    }

    public PageView<ScreeningView> list(Long userId, Long profileId, int page, int size) {
        ProfileView profile = profileService.get(userId, profileId);
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        IPage<ScreeningRecord> result = screeningRecordMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<ScreeningRecord>lambdaQuery()
                        .eq(ScreeningRecord::getProfileId, profileId)
                        .orderByDesc(ScreeningRecord::getCreatedAt)
                        .orderByDesc(ScreeningRecord::getScreeningId));
        java.util.Map<Long, String> operatorNames = loadOperatorNames(result.getRecords());
        return new PageView<>(result.getTotal(), pageNo, pageSize, result.getRecords().stream()
                .map(r -> toView(r, profile, List.of(), List.of(),
                        operatorNames.get(r.getOperatorUserId())))
                .toList());
    }

    /**
     * 执行成分比对并填充明细，返回命中条数。
     */
    private int screenDrug(Long profileId, Drug drug, ScreeningRecord record, List<ScreeningDetail> details) {
        List<DrugIngredient> links = drugIngredientMapper.selectList(Wrappers.<DrugIngredient>lambdaQuery()
                .eq(DrugIngredient::getDrugId, drug.getDrugId())
                .orderByAsc(DrugIngredient::getSortNo));
        if (links.isEmpty()) {
            record.setMatchStatus(STATUS_INCOMPLETE);
            record.setRiskLevel("UNKNOWN");
            record.setResultSummary("该药品缺少成分数据，无法完成筛查，请咨询药师。");
            details.add(missingDetail("缺少该药品的成分数据，无法完成比对"));
            return 0;
        }

        List<ProfileAllergy> allergies = profileAllergyMapper.selectList(Wrappers.<ProfileAllergy>lambdaQuery()
                .eq(ProfileAllergy::getProfileId, profileId)
                .ne(ProfileAllergy::getRecordStatus, "RULED_OUT"));
        Set<Long> allergyIds = allergies.stream().map(ProfileAllergy::getAllergenId)
                .collect(Collectors.toSet());
        Map<Long, ProfileAllergy> allergyByAllergen = new LinkedHashMap<>();
        allergies.forEach(a -> allergyByAllergen.putIfAbsent(a.getAllergenId(), a));

        Set<Long> ingredientIds = links.stream().map(DrugIngredient::getIngredientId)
                .collect(Collectors.toSet());
        List<IngredientAllergen> rules = allergyIds.isEmpty() ? List.of()
                : ingredientAllergenMapper.selectList(Wrappers.<IngredientAllergen>lambdaQuery()
                        .in(IngredientAllergen::getIngredientId, ingredientIds)
                        .in(IngredientAllergen::getAllergenId, allergyIds)
                        .eq(IngredientAllergen::getReviewStatus, REVIEW_APPROVED));

        if (rules.isEmpty()) {
            record.setMatchStatus(STATUS_NO_KNOWN_MATCH);
            record.setRiskLevel("UNKNOWN");
            record.setResultSummary("未命中已知规则，不代表确认安全，请咨询医生或药师。");
            details.add(noHitDetail());
            return 0;
        }

        Map<Long, Ingredient> ingredientById = loadMap(ingredientIds, ingredientMapper.selectBatchIds(ingredientIds),
                Ingredient::getIngredientId);
        Map<Long, DrugIngredient> linkByIngredient = links.stream()
                .collect(Collectors.toMap(DrugIngredient::getIngredientId, Function.identity(), (a, b) -> a));
        Map<Long, Allergen> allergenById = loadMap(
                rules.stream().map(IngredientAllergen::getAllergenId).collect(Collectors.toSet()),
                loadAllergens(rules), Allergen::getAllergenId);
        Map<Long, KnowledgeSource> sourceById = loadSources(rules);

        String risk = "UNKNOWN";
        for (IngredientAllergen rule : rules) {
            Ingredient ingredient = ingredientById.get(rule.getIngredientId());
            DrugIngredient link = linkByIngredient.get(rule.getIngredientId());
            Allergen allergen = allergenById.get(rule.getAllergenId());
            ProfileAllergy allergy = allergyByAllergen.get(rule.getAllergenId());
            KnowledgeSource source = rule.getSourceId() == null ? null : sourceById.get(rule.getSourceId());

            ScreeningDetail detail = new ScreeningDetail();
            detail.setIngredientId(rule.getIngredientId());
            detail.setDrugIngredientId(link == null ? null : link.getDrugIngredientId());
            detail.setProfileAllergyId(allergy == null ? null : allergy.getProfileAllergyId());
            detail.setAllergenId(rule.getAllergenId());
            detail.setRelationId(rule.getRelationId());
            detail.setIngredientNameSnapshot(ingredient == null ? null : ingredient.getStandardName());
            detail.setIngredientRoleSnapshot(link == null ? null : link.getIngredientRole());
            detail.setAllergenNameSnapshot(allergen == null ? null : allergen.getStandardName());
            detail.setAllergyRecordSnapshot(allergySnapshot(allergy));
            detail.setSeverityCode(allergy == null ? null : allergy.getSeverityCode());
            detail.setRecordStatus(allergy == null ? null : allergy.getRecordStatus());
            detail.setMatchBasisSnapshot(rule.getMatchBasis());
            detail.setSourceTitleSnapshot(sourceTitle(source));
            detail.setEvidenceLevelSnapshot(rule.getEvidenceLevel());
            detail.setEvidenceQuoteSnapshot(rule.getEvidenceQuote());
            detail.setEvidenceLocatorSnapshot(rule.getEvidenceLocator());
            detail.setMatchStatus("HIT");
            detail.setMatchType(rule.getMatchType());
            detail.setReason("成分与过敏原在已审核规则中匹配");
            detail.setSourceId(rule.getSourceId());
            details.add(detail);

            if (rank(rule.getRiskLevel()) > rank(risk)) {
                risk = rule.getRiskLevel();
            }
        }

        record.setMatchStatus(STATUS_MATCHED);
        record.setRiskLevel(risk);
        record.setResultSummary(summaryOf(risk, rules.size()));
        return rules.size();
    }

    private MatchResult matchByName(String name) {
        List<Drug> exact = findByName(name, false);
        if (exact.size() == 1) {
            return new MatchResult(exact.get(0), List.of());
        }
        if (exact.size() > 1) {
            return new MatchResult(null, exact);
        }
        List<Drug> fuzzy = findByName(name, true);
        if (fuzzy.size() == 1) {
            return new MatchResult(fuzzy.get(0), List.of());
        }
        return new MatchResult(null, fuzzy);
    }

    private List<Drug> findByName(String name, boolean fuzzy) {
        Map<Long, Drug> found = new LinkedHashMap<>();
        List<Drug> direct = drugMapper.selectList(Wrappers.<Drug>lambdaQuery()
                .eq(Drug::getDrugStatus, 1)
                .and(w -> {
                    if (fuzzy) {
                        w.like(Drug::getGenericName, name).or().like(Drug::getBrandName, name);
                    } else {
                        w.eq(Drug::getGenericName, name).or().eq(Drug::getBrandName, name);
                    }
                }));
        direct.forEach(d -> found.put(d.getDrugId(), d));

        List<DrugAlias> aliases = drugAliasMapper.selectList(Wrappers.<DrugAlias>lambdaQuery()
                .and(w -> {
                    if (fuzzy) {
                        w.like(DrugAlias::getAliasName, name);
                    } else {
                        w.eq(DrugAlias::getAliasName, name);
                    }
                }));
        Set<Long> extraIds = aliases.stream().map(DrugAlias::getDrugId)
                .filter(id -> !found.containsKey(id)).collect(Collectors.toSet());
        if (!extraIds.isEmpty()) {
            drugMapper.selectBatchIds(extraIds).stream()
                    .filter(this::isActive)
                    .forEach(d -> found.put(d.getDrugId(), d));
        }
        return found.values().stream()
                .sorted(Comparator.comparing(Drug::getDrugId))
                .toList();
    }

    private boolean isActive(Drug drug) {
        return drug != null && drug.getDrugStatus() != null && drug.getDrugStatus() == 1;
    }

    private int rank(String risk) {
        return RISK_RANK.getOrDefault(risk, 0);
    }

    private String summaryOf(String risk, int hitCount) {
        return switch (risk) {
            case "HIGH" -> "检测到高风险关联，命中 " + hitCount + " 条已审核规则，请避免自行用药并及时咨询医生或药师。";
            case "MEDIUM" -> "检测到中风险关联，命中 " + hitCount + " 条已审核规则，建议咨询医生或药师后再用药。";
            case "LOW" -> "检测到低风险关联，命中 " + hitCount + " 条已审核规则；低风险不代表确认安全。";
            default -> "未命中已知规则，不代表确认安全，请咨询医生或药师。";
        };
    }

    private String allergySnapshot(ProfileAllergy allergy) {
        if (allergy == null) {
            return null;
        }
        String reaction = allergy.getReactionDesc() == null ? "未记录具体反应" : allergy.getReactionDesc();
        String snapshot = reaction + "（" + allergy.getSeverityCode() + "，" + allergy.getRecordStatus() + "）";
        return snapshot.length() > 500 ? snapshot.substring(0, 500) : snapshot;
    }

    private String sourceTitle(KnowledgeSource source) {
        if (source == null) {
            return null;
        }
        if (source.getDocumentTitle() != null && !source.getDocumentTitle().isBlank()) {
            return source.getDocumentTitle();
        }
        return source.getSourceName();
    }

    private ScreeningDetail missingDetail(String reason) {
        ScreeningDetail detail = new ScreeningDetail();
        detail.setMatchStatus("DATA_MISSING");
        detail.setReason(reason);
        return detail;
    }

    private ScreeningDetail noHitDetail() {
        ScreeningDetail detail = new ScreeningDetail();
        detail.setMatchStatus("NO_HIT");
        detail.setReason("未命中任何已审核（APPROVED）规则；未命中不代表确认安全");
        return detail;
    }

    private List<Allergen> loadAllergens(List<IngredientAllergen> rules) {
        Set<Long> ids = rules.stream().map(IngredientAllergen::getAllergenId).collect(Collectors.toSet());
        return ids.isEmpty() ? List.of() : allergenMapper.selectBatchIds(ids);
    }

    private Map<Long, KnowledgeSource> loadSources(List<IngredientAllergen> rules) {
        Set<Long> ids = rules.stream().map(IngredientAllergen::getSourceId)
                .filter(id -> id != null).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return knowledgeSourceMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(KnowledgeSource::getSourceId, Function.identity(), (a, b) -> a));
    }

    private <T> Map<Long, T> loadMap(Set<Long> ids, List<T> loaded, Function<T, Long> idGetter) {
        Map<Long, T> map = new HashMap<>();
        loaded.forEach(item -> map.put(idGetter.apply(item), item));
        return map;
    }

    private ScreeningView toView(ScreeningRecord record, ProfileView profile,
                                 List<ScreeningDetail> details, List<ScreeningCandidateView> candidates,
                                 String operatorName) {
        String operatorRole = record.getOperatorUserId() != null
                && record.getOperatorUserId().equals(profile.ownerUserId()) ? "OWNER" : "FAMILY";
        return new ScreeningView(record.getScreeningId(), record.getProfileId(), profile.profileName(),
                record.getOperatorUserId(), record.getDrugId(), record.getInputDrugName(),
                record.getDrugNameSnapshot(), record.getManufacturerSnapshot(), record.getStrengthSnapshot(),
                record.getLabelVersionSnapshot(), record.getMatchStatus(), record.getRiskLevel(),
                record.getMatchedCount(), record.getResultSummary(), record.getCreatedAt(),
                details.stream().map(ScreeningDetailView::from).toList(), candidates,
                operatorName, operatorRole);
    }

    private String operatorName(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getUsername();
    }

    private java.util.Map<Long, String> loadOperatorNames(List<ScreeningRecord> records) {
        Set<Long> ids = records.stream().map(ScreeningRecord::getOperatorUserId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        for (SysUser user : userMapper.selectBatchIds(ids)) {
            names.put(user.getUserId(), user.getUsername());
        }
        return names;
    }

    private ScreenResultLabel labelOf(ScreeningRecord record) {
        String drugName = record.getDrugNameSnapshot() != null
                ? record.getDrugNameSnapshot() : record.getInputDrugName();
        String result;
        if ("MATCHED".equals(record.getMatchStatus())) {
            result = "风险 " + record.getRiskLevel();
        } else if ("NO_KNOWN_MATCH".equals(record.getMatchStatus())) {
            result = "未命中已知规则";
        } else if ("AMBIGUOUS".equals(record.getMatchStatus())) {
            result = "药品存在歧义";
        } else if ("NOT_FOUND".equals(record.getMatchStatus())) {
            result = "未找到药品";
        } else {
            result = "数据不足未完成";
        }
        return new ScreenResultLabel(drugName == null ? "未知药品" : drugName, result);
    }

    private record ScreenResultLabel(String drugName, String result) {
    }

    private record MatchResult(Drug drug, List<Drug> candidates) {
    }
}
