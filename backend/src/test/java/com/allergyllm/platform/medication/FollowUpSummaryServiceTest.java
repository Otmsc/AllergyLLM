package com.allergyllm.platform.medication;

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
import com.allergyllm.platform.profile.ProfileAllergy;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.ScreeningRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FollowUpSummaryServiceTest {

    @Mock private ProfileService profileService;
    @Mock private MedicationPlanService planService;
    @Mock private ProfileAllergyMapper allergyMapper;
    @Mock private AllergenMapper allergenMapper;
    @Mock private MedicationRecordMapper medicationMapper;
    @Mock private AdverseReactionMapper reactionMapper;
    @Mock private ScreeningRecordMapper screeningRecordMapper;
    @Mock private MedicationPlanMapper planMapper;

    private FollowUpSummaryService service;

    @BeforeEach
    void setUp() {
        service = new FollowUpSummaryService(profileService, planService, allergyMapper,
                allergenMapper, medicationMapper, reactionMapper, screeningRecordMapper, planMapper);
        when(profileService.requireAccess(2L, 7L, false)).thenReturn("OWNER");
        when(profileService.get(2L, 7L)).thenReturn(
                new ProfileView(7L, 2L, "我的档案", "SELF", null, 1, 1, "OWNER"));
    }

    @Test
    void summaryShouldAggregateAllergiesMedsPlansAndRecentRecords() {
        ProfileAllergy allergy = new ProfileAllergy();
        allergy.setProfileAllergyId(1L);
        allergy.setAllergenId(3L);
        allergy.setReactionDesc("皮疹");
        allergy.setSeverityCode("HIGH");
        allergy.setRecordStatus("CONFIRMED");
        allergy.setSourceType("CLINICAL_RECORD");
        allergy.setConfirmedDate(LocalDate.of(2026, 1, 1));
        when(allergyMapper.selectList(any())).thenReturn(List.of(allergy));
        Allergen allergen = new Allergen();
        allergen.setAllergenId(3L);
        allergen.setStandardName("青霉素类");
        when(allergenMapper.selectBatchIds(any())).thenReturn(List.of(allergen));

        MedicationRecord med = new MedicationRecord();
        med.setMedicationId(2L);
        med.setDrugNameSnapshot("阿莫西林胶囊");
        med.setMedicationStatus("CURRENT");
        when(medicationMapper.selectList(any())).thenReturn(List.of(med));

        MedicationPlan plan = new MedicationPlan();
        plan.setPlanId(5L);
        plan.setProfileId(7L);
        plan.setDrugNameSnapshot("阿莫西林胶囊");
        plan.setScheduleTimes("08:00,20:00");
        plan.setStartDate(LocalDate.now());
        plan.setPlanStatus("ACTIVE");
        when(planMapper.selectList(any())).thenReturn(List.of(plan));

        ScreeningRecord screening = new ScreeningRecord();
        screening.setScreeningId(9L);
        screening.setDrugNameSnapshot("阿莫西林胶囊");
        screening.setMatchStatus("MATCHED");
        screening.setRiskLevel("HIGH");
        screening.setMatchedCount(1);
        screening.setResultSummary("检测到高风险关联");
        screening.setCreatedAt(LocalDateTime.now());
        Page<ScreeningRecord> screeningPage = new Page<>(1, 5);
        screeningPage.setRecords(List.of(screening));
        when(screeningRecordMapper.selectPage(any(), any())).thenReturn(screeningPage);

        Page<AdverseReaction> reactionPage = new Page<>(1, 8);
        reactionPage.setRecords(List.of());
        when(reactionMapper.selectPage(any(), any())).thenReturn(reactionPage);

        when(planService.adherence(eq(2L), eq(7L), eq(7))).thenReturn(
                new AdherenceView(7, 10, 8, 1, 1, 0, 89, List.of()));

        FollowUpSummaryView view = service.summary(2L, 7L);

        assertThat(view.profileName()).isEqualTo("我的档案");
        assertThat(view.allergyTotal()).isEqualTo(1);
        assertThat(view.confirmedAllergyCount()).isEqualTo(1);
        assertThat(view.allergies().get(0).allergenName()).isEqualTo("青霉素类");
        assertThat(view.activeMedicationCount()).isEqualTo(1);
        assertThat(view.activePlanCount()).isEqualTo(1);
        assertThat(view.plans().get(0).scheduleTimes()).containsExactly("08:00", "20:00");
        assertThat(view.recentScreenings()).hasSize(1);
        assertThat(view.recentScreenings().get(0).riskLevel()).isEqualTo("HIGH");
        assertThat(view.adherence().adherenceRate()).isEqualTo(89);
        assertThat(view.disclaimer()).contains("仅供参考");
    }
}
