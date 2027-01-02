package com.allergyllm.platform.screening;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.knowledge.Drug;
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
import com.allergyllm.platform.profile.ProfileAllergy;
import com.allergyllm.platform.profile.ProfileService;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.dto.ScreeningRequest;
import com.allergyllm.platform.screening.dto.ScreeningView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ScreeningServiceTest {

    private static final Long USER_ID = 2L;
    private static final Long PROFILE_ID = 1L;

    @Mock
    private ProfileService profileService;
    @Mock
    private DrugMapper drugMapper;
    @Mock
    private DrugAliasMapper drugAliasMapper;
    @Mock
    private DrugIngredientMapper drugIngredientMapper;
    @Mock
    private IngredientMapper ingredientMapper;
    @Mock
    private IngredientAllergenMapper ingredientAllergenMapper;
    @Mock
    private ProfileAllergyMapper profileAllergyMapper;
    @Mock
    private AllergenMapper allergenMapper;
    @Mock
    private KnowledgeSourceMapper knowledgeSourceMapper;
    @Mock
    private ScreeningRecordMapper screeningRecordMapper;
    @Mock
    private ScreeningDetailMapper screeningDetailMapper;
    @Mock(lenient = true)
    private SysUserMapper userMapper;
    @Mock(lenient = true)
    private com.allergyllm.platform.family.FamilyActivityService activityService;

    private ScreeningService screeningService;

    @BeforeEach
    void setUp() {
        screeningService = new ScreeningService(profileService, drugMapper, drugAliasMapper,
                drugIngredientMapper, ingredientMapper, ingredientAllergenMapper, profileAllergyMapper,
                allergenMapper, knowledgeSourceMapper, screeningRecordMapper, screeningDetailMapper,
                userMapper, activityService);
        when(profileService.get(USER_ID, PROFILE_ID))
                .thenReturn(new ProfileView(PROFILE_ID, USER_ID, "Alice 本人", "SELF",
                        null, 1, 1, "OWNER"));
    }

    @Test
    void directHitShouldProduceHighRisk() {
        when(drugMapper.selectById(1L)).thenReturn(drug(1L, "阿莫西林胶囊"));
        when(drugIngredientMapper.selectList(anyWrapper())).thenReturn(List.of(link(1L, 1L, "ACTIVE")));
        when(profileAllergyMapper.selectList(anyWrapper())).thenReturn(List.of(allergy(1L, 1L, "HIGH")));
        when(ingredientAllergenMapper.selectList(anyWrapper()))
                .thenReturn(List.of(rule(1L, 1L, 1L, "HIGH", "APPROVED", 1L)));
        when(ingredientMapper.selectBatchIds(anyCollection()))
                .thenReturn(List.of(ingredient(1L, "阿莫西林")));
        when(allergenMapper.selectBatchIds(anyCollection()))
                .thenReturn(List.of(allergen(1L, "青霉素类")));
        when(knowledgeSourceMapper.selectBatchIds(anyCollection()))
                .thenReturn(List.of(source(1L, "阿莫西林胶囊说明书")));

        ScreeningView view = screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, 1L, null));

        assertThat(view.matchStatus()).isEqualTo("MATCHED");
        assertThat(view.riskLevel()).isEqualTo("HIGH");
        assertThat(view.matchedCount()).isEqualTo(1);
        assertThat(view.details()).hasSize(1);
        assertThat(view.details().get(0).matchStatus()).isEqualTo("HIT");
        assertThat(view.details().get(0).ingredientName()).isEqualTo("阿莫西林");
        assertThat(view.details().get(0).allergenName()).isEqualTo("青霉素类");
        assertThat(view.details().get(0).allergyRecord()).contains("皮疹");
        assertThat(view.details().get(0).sourceTitle()).isEqualTo("阿莫西林胶囊说明书");
    }

    @Test
    void multipleHitsShouldTakeHighestRisk() {
        when(drugMapper.selectById(2L)).thenReturn(drug(2L, "复方示例药"));
        when(drugIngredientMapper.selectList(anyWrapper()))
                .thenReturn(List.of(link(2L, 1L, "ACTIVE"), link(2L, 2L, "EXCIPIENT")));
        when(profileAllergyMapper.selectList(anyWrapper()))
                .thenReturn(List.of(allergy(1L, 1L, "MEDIUM"), allergy(2L, 2L, "LOW")));
        when(ingredientAllergenMapper.selectList(anyWrapper())).thenReturn(List.of(
                rule(1L, 1L, 1L, "MEDIUM", "APPROVED", null),
                rule(2L, 2L, 2L, "HIGH", "APPROVED", null)));
        when(ingredientMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ingredient(1L, "成分甲"), ingredient(2L, "成分乙")));
        when(allergenMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                allergen(1L, "过敏原甲"), allergen(2L, "过敏原乙")));

        ScreeningView view = screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, 2L, null));

        assertThat(view.riskLevel()).isEqualTo("HIGH");
        assertThat(view.matchedCount()).isEqualTo(2);
        assertThat(view.details()).hasSize(2);
    }

    @Test
    void noRuleShouldBeUnknownAndNotClaimSafe() {
        when(drugMapper.selectById(3L)).thenReturn(drug(3L, "布洛芬缓释胶囊"));
        when(drugIngredientMapper.selectList(anyWrapper())).thenReturn(List.of(link(1L, 3L, "ACTIVE")));
        when(profileAllergyMapper.selectList(anyWrapper())).thenReturn(List.of(allergy(1L, 1L, "HIGH")));
        when(ingredientAllergenMapper.selectList(anyWrapper())).thenReturn(List.of());

        ScreeningView view = screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, 3L, null));

        assertThat(view.matchStatus()).isEqualTo("NO_KNOWN_MATCH");
        assertThat(view.riskLevel()).isEqualTo("UNKNOWN");
        assertThat(view.matchedCount()).isZero();
        assertThat(view.details()).hasSize(1);
        assertThat(view.details().get(0).matchStatus()).isEqualTo("NO_HIT");
        assertThat(view.resultSummary()).contains("不代表确认安全");
    }

    @Test
    void missingIngredientDataShouldBeIncomplete() {
        when(drugMapper.selectById(4L)).thenReturn(drug(4L, "成分缺失示例药"));
        when(drugIngredientMapper.selectList(anyWrapper())).thenReturn(List.of());

        ScreeningView view = screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, 4L, null));

        assertThat(view.matchStatus()).isEqualTo("INCOMPLETE");
        assertThat(view.riskLevel()).isEqualTo("UNKNOWN");
        assertThat(view.details()).hasSize(1);
        assertThat(view.details().get(0).matchStatus()).isEqualTo("DATA_MISSING");
    }

    @Test
    void unknownDrugNameShouldBeNotFound() {
        when(drugMapper.selectList(anyWrapper())).thenReturn(List.of());
        when(drugAliasMapper.selectList(anyWrapper())).thenReturn(List.of());

        ScreeningView view = screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, null, "不存在药"));

        assertThat(view.matchStatus()).isEqualTo("NOT_FOUND");
        assertThat(view.riskLevel()).isEqualTo("UNKNOWN");
        assertThat(view.drugId()).isNull();
        assertThat(view.candidates()).isEmpty();
    }

    @Test
    void duplicatedDrugNamesShouldBeAmbiguous() {
        when(drugMapper.selectList(anyWrapper())).thenReturn(List.of(
                drug(10L, "同名药"), drug(11L, "同名药")));
        when(drugAliasMapper.selectList(anyWrapper())).thenReturn(List.of());

        ScreeningView view = screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, null, "同名药"));

        assertThat(view.matchStatus()).isEqualTo("AMBIGUOUS");
        assertThat(view.riskLevel()).isEqualTo("UNKNOWN");
        assertThat(view.candidates()).hasSize(2);
        assertThat(view.resultSummary()).contains("多个可能");
    }

    @Test
    void fuzzyNameShouldResolveSingleDrug() {
        when(drugMapper.selectList(anyWrapper())).thenReturn(List.of())
                .thenReturn(List.of(drug(1L, "阿莫西林胶囊")));
        when(drugAliasMapper.selectList(anyWrapper())).thenReturn(List.of());
        when(drugIngredientMapper.selectList(anyWrapper())).thenReturn(List.of(link(1L, 1L, "ACTIVE")));
        when(profileAllergyMapper.selectList(anyWrapper())).thenReturn(List.of());
        when(ingredientAllergenMapper.selectList(anyWrapper())).thenReturn(List.of());

        ScreeningView view = screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, null, "阿莫西林"));

        assertThat(view.matchStatus()).isEqualTo("NO_KNOWN_MATCH");
        assertThat(view.drugId()).isEqualTo(1L);
    }

    @Test
    void unknownDrugIdShouldBeRejectedInsteadOfPlaceholder() {
        when(drugMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, 99L, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void inactiveDrugIdShouldBeRejected() {
        Drug inactive = drug(98L, "已停用示例药");
        inactive.setDrugStatus(0);
        when(drugMapper.selectById(98L)).thenReturn(inactive);

        assertThatThrownBy(() -> screeningService.create(USER_ID, new ScreeningRequest(PROFILE_ID, 98L, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    private <T> Wrapper<T> anyWrapper() {
        return any();
    }

    private <T> Collection<T> anyCollection() {
        return any();
    }

    private Drug drug(Long id, String genericName) {
        Drug drug = new Drug();
        drug.setDrugId(id);
        drug.setGenericName(genericName);
        drug.setManufacturer("示例制药");
        drug.setStrength("0.25g");
        drug.setLabelVersion("2023-06");
        drug.setDrugStatus(1);
        return drug;
    }

    private Ingredient ingredient(Long id, String name) {
        Ingredient ingredient = new Ingredient();
        ingredient.setIngredientId(id);
        ingredient.setStandardName(name);
        ingredient.setIngredientType("ACTIVE");
        ingredient.setRecordStatus(1);
        return ingredient;
    }

    private com.allergyllm.platform.knowledge.DrugIngredient link(Long drugId, Long ingredientId, String role) {
        com.allergyllm.platform.knowledge.DrugIngredient link = new com.allergyllm.platform.knowledge.DrugIngredient();
        link.setDrugIngredientId(drugId * 100 + ingredientId);
        link.setDrugId(drugId);
        link.setIngredientId(ingredientId);
        link.setIngredientRole(role);
        link.setSortNo(1);
        return link;
    }

    private ProfileAllergy allergy(Long id, Long allergenId, String severity) {
        ProfileAllergy allergy = new ProfileAllergy();
        allergy.setProfileAllergyId(id);
        allergy.setProfileId(PROFILE_ID);
        allergy.setAllergenId(allergenId);
        allergy.setReactionDesc("皮疹、瘙痒");
        allergy.setSeverityCode(severity);
        allergy.setRecordStatus("CONFIRMED");
        return allergy;
    }

    private IngredientAllergen rule(Long relationId, Long ingredientId, Long allergenId,
                                    String riskLevel, String reviewStatus, Long sourceId) {
        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(relationId);
        rule.setIngredientId(ingredientId);
        rule.setAllergenId(allergenId);
        rule.setRiskLevel(riskLevel);
        rule.setReviewStatus(reviewStatus);
        rule.setMatchType("DIRECT");
        rule.setMatchBasis("示例匹配依据");
        rule.setSourceId(sourceId);
        return rule;
    }

    private Allergen allergen(Long id, String name) {
        Allergen allergen = new Allergen();
        allergen.setAllergenId(id);
        allergen.setStandardName(name);
        allergen.setRecordStatus(1);
        return allergen;
    }

    private KnowledgeSource source(Long id, String title) {
        KnowledgeSource source = new KnowledgeSource();
        source.setSourceId(id);
        source.setSourceName("国家药品监督管理局药品说明书");
        source.setDocumentTitle(title);
        source.setSourceStatus(1);
        return source;
    }
}
