package com.hnucm.allergy.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hnucm.allergy.admin.dto.AdminRuleView;
import com.hnucm.allergy.admin.dto.DrugIngredientAddRequest;
import com.hnucm.allergy.admin.dto.DrugUpsertRequest;
import com.hnucm.allergy.admin.dto.RuleCreateRequest;
import com.hnucm.allergy.admin.dto.RuleReviewRequest;
import com.hnucm.allergy.allergen.Allergen;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import com.hnucm.allergy.knowledge.Drug;
import com.hnucm.allergy.knowledge.Ingredient;
import com.hnucm.allergy.knowledge.IngredientAllergen;
import com.hnucm.allergy.mapper.AllergenMapper;
import com.hnucm.allergy.mapper.DrugIngredientMapper;
import com.hnucm.allergy.mapper.DrugMapper;
import com.hnucm.allergy.mapper.IngredientAllergenMapper;
import com.hnucm.allergy.mapper.IngredientMapper;
import com.hnucm.allergy.mapper.KnowledgeAuditLogMapper;
import com.hnucm.allergy.mapper.KnowledgeSourceMapper;
import com.hnucm.allergy.mapper.SysUserMapper;
import com.hnucm.allergy.user.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminKnowledgeServiceTest {

    @Mock(lenient = true) private DrugMapper drugMapper;
    @Mock(lenient = true) private IngredientMapper ingredientMapper;
    @Mock(lenient = true) private AllergenMapper allergenMapper;
    @Mock(lenient = true) private DrugIngredientMapper drugIngredientMapper;
    @Mock(lenient = true) private IngredientAllergenMapper ingredientAllergenMapper;
    @Mock(lenient = true) private KnowledgeSourceMapper knowledgeSourceMapper;
    @Mock(lenient = true) private SysUserMapper userMapper;
    @Mock(lenient = true) private KnowledgeAuditLogMapper auditLogMapper;

    private AdminKnowledgeService service;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        service = new AdminKnowledgeService(drugMapper, ingredientMapper, allergenMapper,
                drugIngredientMapper, ingredientAllergenMapper, knowledgeSourceMapper,
                userMapper, auditLogMapper, objectMapper);
    }

    private Ingredient ingredient(Long id, String name) {
        Ingredient ingredient = new Ingredient();
        ingredient.setIngredientId(id);
        ingredient.setStandardName(name);
        ingredient.setIngredientType("ACTIVE");
        ingredient.setRecordStatus(1);
        return ingredient;
    }

    private Allergen allergen(Long id, String name) {
        Allergen allergen = new Allergen();
        allergen.setAllergenId(id);
        allergen.setStandardName(name);
        allergen.setRecordStatus(1);
        return allergen;
    }

    private SysUser user(Long id, String name) {
        SysUser user = new SysUser();
        user.setUserId(id);
        user.setUsername(name);
        return user;
    }

    @Test
    void createDrugShouldRejectDuplicateApprovalNo() {
        when(drugMapper.selectCount(any())).thenReturn(1L);
        DrugUpsertRequest request = new DrugUpsertRequest("阿莫西林胶囊", null, null, null,
                null, "国药准字H12345", null, null, null, null, null, null, null, null,
                null, null, 1);

        assertThatThrownBy(() -> service.createDrug(1L, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verify(drugMapper, never()).insert(any(Drug.class));
    }

    @Test
    void addDrugIngredientShouldRejectDuplicateLink() {
        Drug drug = new Drug();
        drug.setDrugId(1L);
        drug.setGenericName("阿莫西林胶囊");
        drug.setDrugStatus(1);
        when(drugMapper.selectById(1L)).thenReturn(drug);
        when(ingredientMapper.selectById(3L)).thenReturn(ingredient(3L, "青霉素"));
        when(drugIngredientMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.addDrugIngredient(9L, 1L,
                new DrugIngredientAddRequest(3L, "ACTIVE", "0.25g", 1)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verify(drugIngredientMapper, never()).insert(any(com.hnucm.allergy.knowledge.DrugIngredient.class));
    }

    @Test
    void addDrugIngredientShouldRejectUnknownIngredient() {
        Drug drug = new Drug();
        drug.setDrugId(1L);
        when(drugMapper.selectById(1L)).thenReturn(drug);
        when(ingredientMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.addDrugIngredient(9L, 1L,
                new DrugIngredientAddRequest(99L, null, null, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void createRuleShouldRejectInvalidMatchType() {
        when(ingredientMapper.selectById(1L)).thenReturn(ingredient(1L, "青霉素"));
        when(allergenMapper.selectById(2L)).thenReturn(allergen(2L, "青霉素类"));

        assertThatThrownBy(() -> service.createRule(9L,
                new RuleCreateRequest(1L, 2L, "WRONG", "HIGH", "说明书交叉过敏", null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(ingredientAllergenMapper, never()).insert(any(IngredientAllergen.class));
    }

    @Test
    void reviewPendingRuleShouldApproveAndWriteAudit() {
        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(5L);
        rule.setIngredientId(1L);
        rule.setAllergenId(2L);
        rule.setMatchType("DIRECT");
        rule.setRiskLevel("HIGH");
        rule.setMatchBasis("说明书载明交叉过敏");
        rule.setReviewStatus("PENDING");
        when(ingredientAllergenMapper.selectById(5L)).thenReturn(rule);
        when(ingredientMapper.selectBatchIds(any())).thenReturn(List.of(ingredient(1L, "青霉素")));
        when(allergenMapper.selectBatchIds(any())).thenReturn(List.of(allergen(2L, "青霉素类")));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(9L, "admin")));

        AdminRuleView view = service.reviewRule(9L, 5L,
                new RuleReviewRequest("APPROVED", "依据充分，予以通过"));

        assertThat(rule.getReviewStatus()).isEqualTo("APPROVED");
        assertThat(rule.getReviewedBy()).isEqualTo(9L);
        assertThat(rule.getReviewedAt()).isNotNull();
        assertThat(view.ingredientName()).isEqualTo("青霉素");
        assertThat(view.allergenName()).isEqualTo("青霉素类");
        assertThat(view.reviewedByName()).isEqualTo("admin");
        verify(ingredientAllergenMapper).updateById(rule);
        verify(auditLogMapper).insert(any(KnowledgeAuditLog.class));
    }

    @Test
    void reviewShouldRejectAlreadyReviewedRule() {
        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(5L);
        rule.setReviewStatus("APPROVED");
        when(ingredientAllergenMapper.selectById(5L)).thenReturn(rule);

        assertThatThrownBy(() -> service.reviewRule(9L, 5L,
                new RuleReviewRequest("REJECTED", null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(ingredientAllergenMapper, never()).updateById(any(IngredientAllergen.class));
    }

    @Test
    void reviewShouldRejectInvalidTargetStatus() {
        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(5L);
        rule.setReviewStatus("PENDING");
        when(ingredientAllergenMapper.selectById(5L)).thenReturn(rule);

        assertThatThrownBy(() -> service.reviewRule(9L, 5L,
                new RuleReviewRequest("PENDING", null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void listRulesShouldRejectUnknownStatusFilter() {
        assertThatThrownBy(() -> service.listRules("DONE", null, 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void createIngredientShouldRejectDuplicateName() {
        when(ingredientMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.createIngredient(9L,
                new com.hnucm.allergy.admin.dto.IngredientUpsertRequest("青霉素", "Penicillin", "ACTIVE", null, 1)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verify(ingredientMapper, never()).insert(any(com.hnucm.allergy.knowledge.Ingredient.class));
    }

    @Test
    void createAllergenShouldRejectInvalidCategory() {
        when(allergenMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.createAllergen(9L,
                new com.hnucm.allergy.admin.dto.AllergenUpsertRequest("花粉", "PLANT", null, null, 1)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void updateAllergenShouldRejectUnknownId() {
        when(allergenMapper.selectById(77L)).thenReturn(null);

        assertThatThrownBy(() -> service.updateAllergen(9L, 77L,
                new com.hnucm.allergy.admin.dto.AllergenUpsertRequest("花粉", "DRUG", null, null, 1)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void removeDrugIngredientShouldRejectMismatchedDrug() {
        com.hnucm.allergy.knowledge.DrugIngredient link = new com.hnucm.allergy.knowledge.DrugIngredient();
        link.setDrugIngredientId(7L);
        link.setDrugId(2L);
        when(drugIngredientMapper.selectById(7L)).thenReturn(link);

        assertThatThrownBy(() -> service.removeDrugIngredient(9L, 1L, 7L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
        verify(drugIngredientMapper, never()).deleteById(any(Long.class));
    }
}
