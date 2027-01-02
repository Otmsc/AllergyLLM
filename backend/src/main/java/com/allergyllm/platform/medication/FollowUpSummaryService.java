package com.allergyllm.platform.medication;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.mapper.AdverseReactionMapper;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.MedicationPlanMapper;
import com.allergyllm.platform.mapper.MedicationRecordMapper;
import com.allergyllm.platform.mapper.ProfileAllergyMapper;
import com.allergyllm.platform.mapper.ScreeningRecordMapper;
import com.allergyllm.platform.medication.dto.AdherenceView;
import com.allergyllm.platform.medication.dto.FollowUpSummaryView;
import com.allergyllm.platform.medication.dto.MedicationPlanView;
import com.allergyllm.platform.profile.ProfileAllergy;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.ScreeningRecord;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 复诊摘要（DEC-082 方案 1）：只汇总用户已录入/已产生的信息，供就诊沟通与打印，
 * 不新增诊断、不调整用药，所有结论仍以医生/药师意见为准。
 */
@Service
public class FollowUpSummaryService {

    private static final String DISCLAIMER =
            "本摘要由用户录入的信息与历史规则筛查结果自动汇总，仅供参考";

    private final ProfileService profileService;
    private final MedicationPlanService planService;
    private final ProfileAllergyMapper allergyMapper;
    private final AllergenMapper allergenMapper;
    private final MedicationRecordMapper medicationMapper;
    private final AdverseReactionMapper reactionMapper;
    private final ScreeningRecordMapper screeningRecordMapper;
    private final MedicationPlanMapper planMapper;

    public FollowUpSummaryService(ProfileService profileService, MedicationPlanService planService,
                                  ProfileAllergyMapper allergyMapper, AllergenMapper allergenMapper,
                                  MedicationRecordMapper medicationMapper, AdverseReactionMapper reactionMapper,
                                  ScreeningRecordMapper screeningRecordMapper,
                                  MedicationPlanMapper planMapper) {
        this.profileService = profileService;
        this.planService = planService;
        this.allergyMapper = allergyMapper;
        this.allergenMapper = allergenMapper;
        this.medicationMapper = medicationMapper;
        this.reactionMapper = reactionMapper;
        this.screeningRecordMapper = screeningRecordMapper;
        this.planMapper = planMapper;
    }

    public FollowUpSummaryView summary(Long userId, Long profileId) {
        String permission = profileService.requireAccess(userId, profileId, false);
        ProfileView profile = profileService.get(userId, profileId);

        List<ProfileAllergy> allergies = allergyMapper.selectList(Wrappers.<ProfileAllergy>lambdaQuery()
                .eq(ProfileAllergy::getProfileId, profileId)
                .orderByDesc(ProfileAllergy::getProfileAllergyId));
        Map<Long, Allergen> allergenMap = allergies.isEmpty() ? Map.of()
                : allergenMapper.selectBatchIds(allergies.stream()
                        .map(ProfileAllergy::getAllergenId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Allergen::getAllergenId, Function.identity(), (a, b) -> a));

        List<MedicationRecord> medications = medicationMapper.selectList(
                Wrappers.<MedicationRecord>lambdaQuery()
                        .eq(MedicationRecord::getProfileId, profileId)
                        .eq(MedicationRecord::getMedicationStatus, "CURRENT")
                        .orderByDesc(MedicationRecord::getMedicationId));

        List<MedicationPlan> plans = planMapper.selectList(Wrappers.<MedicationPlan>lambdaQuery()
                .eq(MedicationPlan::getProfileId, profileId)
                .orderByAsc(MedicationPlan::getPlanStatus)
                .orderByDesc(MedicationPlan::getCreatedAt));

        List<ScreeningRecord> screenings = screeningRecordMapper.selectPage(new Page<>(1, 5),
                Wrappers.<ScreeningRecord>lambdaQuery()
                        .eq(ScreeningRecord::getProfileId, profileId)
                        .orderByDesc(ScreeningRecord::getCreatedAt)
                        .orderByDesc(ScreeningRecord::getScreeningId)).getRecords();

        List<AdverseReaction> reactions = reactionMapper.selectPage(new Page<>(1, 8),
                Wrappers.<AdverseReaction>lambdaQuery()
                        .eq(AdverseReaction::getProfileId, profileId)
                        .orderByDesc(AdverseReaction::getOccurredAt)
                        .orderByDesc(AdverseReaction::getReactionId)).getRecords();

        AdherenceView adherence = planService.adherence(userId, profileId, 7);

        List<FollowUpSummaryView.AllergyItem> allergyItems = allergies.stream()
                .map(a -> {
                    Allergen allergen = allergenMap.get(a.getAllergenId());
                    return new FollowUpSummaryView.AllergyItem(a.getProfileAllergyId(),
                            allergen == null ? null : allergen.getStandardName(), a.getReactionDesc(),
                            a.getSeverityCode(), a.getRecordStatus(), a.getSourceType(), a.getConfirmedDate());
                }).toList();
        List<FollowUpSummaryView.MedicationItem> medicationItems = medications.stream()
                .map(m -> new FollowUpSummaryView.MedicationItem(m.getMedicationId(),
                        m.getDrugNameSnapshot(), m.getDoseDesc(), m.getFrequencyDesc(),
                        m.getStartDate(), m.getEndDate(), m.getMedicationStatus()))
                .toList();
        List<FollowUpSummaryView.PlanItem> planItems = plans.stream()
                .map(p -> new FollowUpSummaryView.PlanItem(p.getPlanId(), p.getDrugNameSnapshot(),
                        p.getDoseDesc(), p.getFrequencyDesc(),
                        MedicationPlanView.splitTimes(p.getScheduleTimes()),
                        p.getStartDate(), p.getEndDate(), p.getPlanStatus()))
                .toList();
        List<FollowUpSummaryView.ScreeningItem> screeningItems = screenings.stream()
                .map(s -> new FollowUpSummaryView.ScreeningItem(s.getScreeningId(),
                        s.getDrugNameSnapshot() != null ? s.getDrugNameSnapshot() : s.getInputDrugName(),
                        s.getMatchStatus(), s.getRiskLevel(), s.getMatchedCount(),
                        s.getResultSummary(), s.getCreatedAt()))
                .toList();
        List<FollowUpSummaryView.ReactionItem> reactionItems = reactions.stream()
                .map(r -> new FollowUpSummaryView.ReactionItem(r.getReactionId(),
                        r.getDrugNameSnapshot(), r.getOccurredAt(), r.getSymptomDesc(),
                        r.getSeverityCode(), r.getOutcomeDesc()))
                .toList();

        int confirmed = (int) allergies.stream()
                .filter(a -> "CONFIRMED".equals(a.getRecordStatus())).count();
        int activePlans = (int) plans.stream()
                .filter(p -> "ACTIVE".equals(p.getPlanStatus())).count();

        return new FollowUpSummaryView(profileId, profile.profileName(), profile.relationToOwner(),
                permission, LocalDateTime.now(), allergies.size(), confirmed, medications.size(),
                activePlans, allergyItems, medicationItems, planItems, screeningItems, reactionItems,
                adherence, DISCLAIMER);
    }
}
