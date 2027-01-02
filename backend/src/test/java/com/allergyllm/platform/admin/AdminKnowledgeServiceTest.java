package com.allergyllm.platform.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.admin.dto.AdminDrugView;
import com.allergyllm.platform.admin.dto.AdminRuleView;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.admin.dto.DrugIngredientAddRequest;
import com.allergyllm.platform.admin.dto.DrugUpsertRequest;
import com.allergyllm.platform.admin.dto.RuleCreateRequest;
import com.allergyllm.platform.admin.dto.RuleReviewRequest;
import com.allergyllm.platform.admin.dto.RuleRevertRequest;
import com.allergyllm.platform.admin.dto.SourceLinkRequest;
import com.allergyllm.platform.admin.dto.ExternalImportRequest;
import com.allergyllm.platform.admin.dto.ExternalPreviewView;
import com.allergyllm.platform.admin.dto.SourceUpsertRequest;
import com.allergyllm.platform.admin.dto.SourceView;
import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.knowledge.DrugAlias;
import com.allergyllm.platform.rag.IngredientAlias;
import com.allergyllm.platform.rag.AllergenAlias;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.kg.IngredientSource;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.knowledge.DrugIngestionService;
import com.allergyllm.platform.knowledge.external.ExternalDrugFetcher;
import com.allergyllm.platform.knowledge.external.FetchedDrug;
import com.allergyllm.platform.mapper.AllergenAliasMapper;
import com.allergyllm.platform.mapper.AllergenMapper;
import com.allergyllm.platform.mapper.RuleAiPreReviewMapper;
import com.allergyllm.platform.mapper.DrugAliasMapper;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.DrugSourceMapper;
import com.allergyllm.platform.mapper.IngredientAliasMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.KnowledgeAuditLogMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
    @Mock(lenient = true) private DrugAliasMapper drugAliasMapper;
    @Mock(lenient = true) private IngredientAliasMapper ingredientAliasMapper;
    @Mock(lenient = true) private AllergenAliasMapper allergenAliasMapper;
    @Mock(lenient = true) private DrugSourceMapper drugSourceMapper;
    @Mock(lenient = true) private IngredientSourceMapper ingredientSourceMapper;
    @Mock(lenient = true) private DrugIngestionService drugIngestionService;
    @Mock(lenient = true) private ExternalDrugFetcher externalDrugFetcher;
    @Mock(lenient = true) private SysUserMapper userMapper;
    @Mock(lenient = true) private KnowledgeAuditLogMapper auditLogMapper;
    @Mock(lenient = true) private RuleAiPreReviewMapper preReviewMapper;
    @Mock(lenient = true) private RuleAiPreReviewService preReviewService;

    private AdminKnowledgeService service;

    @BeforeEach
    void setUp() {
        service = buildService(false);
    }

    private AdminKnowledgeService buildService(boolean externalEnabled) {
        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return new AdminKnowledgeService(drugMapper, ingredientMapper, allergenMapper,
                drugIngredientMapper, ingredientAllergenMapper, knowledgeSourceMapper,
                drugAliasMapper, ingredientAliasMapper, allergenAliasMapper,
                drugSourceMapper, ingredientSourceMapper, drugIngestionService,
                externalDrugFetcher, externalEnabled, userMapper, auditLogMapper, objectMapper,
                preReviewMapper, preReviewService);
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
                null, null, 1, null);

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
        verify(drugIngredientMapper, never()).insert(any(com.allergyllm.platform.knowledge.DrugIngredient.class));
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
                new com.allergyllm.platform.admin.dto.IngredientUpsertRequest("青霉素", "Penicillin", "ACTIVE", null, 1, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verify(ingredientMapper, never()).insert(any(com.allergyllm.platform.knowledge.Ingredient.class));
    }

    @Test
    void createAllergenShouldRejectInvalidCategory() {
        when(allergenMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.createAllergen(9L,
                new com.allergyllm.platform.admin.dto.AllergenUpsertRequest("花粉", "PLANT", null, null, 1, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void updateAllergenShouldRejectUnknownId() {
        when(allergenMapper.selectById(77L)).thenReturn(null);

        assertThatThrownBy(() -> service.updateAllergen(9L, 77L,
                new com.allergyllm.platform.admin.dto.AllergenUpsertRequest("花粉", "DRUG", null, null, 1, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void removeDrugIngredientShouldRejectMismatchedDrug() {
        com.allergyllm.platform.knowledge.DrugIngredient link = new com.allergyllm.platform.knowledge.DrugIngredient();
        link.setDrugIngredientId(7L);
        link.setDrugId(2L);
        when(drugIngredientMapper.selectById(7L)).thenReturn(link);

        assertThatThrownBy(() -> service.removeDrugIngredient(9L, 1L, 7L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
        verify(drugIngredientMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void createDrugShouldPersistDedupedAliasesAndAudit() {
        DrugUpsertRequest request = new DrugUpsertRequest("阿莫西林胶囊", null, null, null,
                null, null, "国药准字H00001", null, null, null, null, null, null, null,
                null, null, 1, List.of("阿莫西林", "Amoxicillin", "amoxicillin", "阿莫西林胶囊"));

        service.createDrug(9L, request);

        verify(drugMapper).insert(any(Drug.class));
        verify(drugAliasMapper, times(2)).insert(any(DrugAlias.class));
        verify(auditLogMapper, times(2)).insert(any(KnowledgeAuditLog.class));
    }

    @Test
    void createIngredientShouldRejectTooManyAliases() {
        List<String> aliases = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            aliases.add("alias-" + i);
        }
        when(ingredientMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.createIngredient(9L,
                new com.allergyllm.platform.admin.dto.IngredientUpsertRequest("青霉素V", null, "ACTIVE", null, 1, aliases)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(ingredientMapper, never()).insert(any(Ingredient.class));
        verify(ingredientAliasMapper, never()).insert(any(com.allergyllm.platform.rag.IngredientAlias.class));
    }

    @Test
    void createSourceShouldPersistAndWriteAudit() {
        when(knowledgeSourceMapper.selectCount(any())).thenReturn(0L);
        SourceUpsertRequest request = new SourceUpsertRequest("中国药典 2025 版", "REGULATORY_LABEL",
                "国家药典委员会", null, "药典正文", null, null, null, null, 1);

        SourceView view = service.createSource(9L, request);

        assertThat(view.sourceName()).isEqualTo("中国药典 2025 版");
        assertThat(view.sourceType()).isEqualTo("REGULATORY_LABEL");
        verify(knowledgeSourceMapper).insert(any(KnowledgeSource.class));
        verify(auditLogMapper).insert(any(KnowledgeAuditLog.class));
    }

    @Test
    void disableSourceShouldRejectWhenReferencedByRule() {
        KnowledgeSource source = new KnowledgeSource();
        source.setSourceId(6L);
        source.setSourceStatus(1);
        when(knowledgeSourceMapper.selectById(6L)).thenReturn(source);
        when(ingredientAllergenMapper.selectCount(any())).thenReturn(2L);

        assertThatThrownBy(() -> service.disableSource(9L, 6L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verify(knowledgeSourceMapper, never()).updateById(any(KnowledgeSource.class));
    }

    @Test
    void addIngredientSourceShouldPersistVerifiedFlag() {
        when(ingredientMapper.selectById(1L)).thenReturn(ingredient(1L, "青霉素"));
        KnowledgeSource source = new KnowledgeSource();
        source.setSourceId(6L);
        source.setSourceName("药典");
        source.setSourceType("REGULATORY_LABEL");
        source.setSourceStatus(1);
        when(knowledgeSourceMapper.selectById(6L)).thenReturn(source);
        when(ingredientSourceMapper.selectCount(any())).thenReturn(0L);

        service.addIngredientSource(9L, 1L, new SourceLinkRequest(6L, "P25", 1, "VERIFIED"));

        verify(ingredientSourceMapper).insert(any(IngredientSource.class));
        verify(auditLogMapper).insert(any(KnowledgeAuditLog.class));
    }

    @Test
    void createRuleShouldRejectSourceNotVerifiedForIngredient() {
        when(ingredientMapper.selectById(1L)).thenReturn(ingredient(1L, "青霉素"));
        when(allergenMapper.selectById(2L)).thenReturn(allergen(2L, "青霉素类"));
        KnowledgeSource source = new KnowledgeSource();
        source.setSourceId(6L);
        source.setSourceStatus(1);
        when(knowledgeSourceMapper.selectById(6L)).thenReturn(source);
        when(ingredientSourceMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.createRule(9L,
                new RuleCreateRequest(1L, 2L, "DIRECT", "HIGH", "说明书交叉过敏", 6L)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(ingredientAllergenMapper, never()).insert(any(IngredientAllergen.class));
    }

    @Test
    void externalPreviewShouldBeDisabledByDefault() {
        when(externalDrugFetcher.sourceName()).thenReturn("openFDA");

        ExternalPreviewView preview = service.previewExternalDrugs("amoxicillin");

        assertThat(preview.enabled()).isFalse();
        assertThat(preview.candidates()).isEmpty();
        verify(externalDrugFetcher, never()).search(any(String.class));
    }

    @Test
    void externalImportShouldRejectWhenDisabled() {
        assertThatThrownBy(() -> service.importExternalDrug(9L,
                new ExternalImportRequest("amoxicillin", "ext-1")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        verify(drugIngestionService, never()).importCandidate(any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void enabledExternalImportShouldWriteWithPendingStatusAndAudit() {
        AdminKnowledgeService enabled = buildService(true);
        FetchedDrug candidate = new FetchedDrug("ext-1", "openFDA", "AMOXICILLIN", "Amoxil", null,
                "CAPSULE", "ORAL", null, List.of());
        when(externalDrugFetcher.search("amoxicillin")).thenReturn(List.of(candidate));
        when(drugIngestionService.importCandidate(candidate, 0))
                .thenReturn(new DrugIngestionService.ImportedDrug(88L, true, 1));
        when(knowledgeSourceMapper.selectList(any())).thenReturn(List.of());
        when(drugSourceMapper.selectCount(any())).thenReturn(0L);

        var result = enabled.importExternalDrug(9L, new ExternalImportRequest("amoxicillin", "ext-1"));

        assertThat(result.drugId()).isEqualTo(88L);
        assertThat(result.drugStatus()).isZero();
        assertThat(result.sourceLinkCreated()).isTrue();
        verify(drugIngestionService).importCandidate(candidate, 0);
        verify(knowledgeSourceMapper).insert(any(KnowledgeSource.class));
        verify(drugSourceMapper).insert(any(com.allergyllm.platform.knowledge.DrugSource.class));
        verify(auditLogMapper, times(3)).insert(any(KnowledgeAuditLog.class));
    }

    @Test
    void listRulesShouldRejectUnknownSourceStatusFilter() {
        assertThatThrownBy(() -> service.listRules(null, null, "DONE", 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void revertRuleShouldRestoreSnapshotAndResetToPending() {
        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(5L);
        rule.setIngredientId(10L);
        rule.setAllergenId(3L);
        rule.setMatchType("DIRECT");
        rule.setRiskLevel("HIGH");
        rule.setMatchBasis("当前依据");
        rule.setReviewStatus("APPROVED");
        when(ingredientAllergenMapper.selectById(5L)).thenReturn(rule);
        when(ingredientAllergenMapper.selectCount(any())).thenReturn(0L);
        KnowledgeAuditLog audit = new KnowledgeAuditLog();
        audit.setAuditId(1L);
        audit.setEntityType("RULE");
        audit.setEntityId(5L);
        audit.setBeforeData("{\"matchType\":\"CROSS_REACTIVITY\",\"riskLevel\":\"MEDIUM\",\"matchBasis\":\"历史依据\",\"sourceId\":null}");
        when(auditLogMapper.selectById(1L)).thenReturn(audit);
        when(ingredientMapper.selectBatchIds(any())).thenReturn(List.of(ingredient(10L, "阿莫西林")));
        when(allergenMapper.selectBatchIds(any())).thenReturn(List.of(allergen(3L, "青霉素类")));
        when(ingredientSourceMapper.selectList(any())).thenReturn(List.of());

        AdminRuleView view = service.revertRule(9L, 5L, new RuleRevertRequest(1L, true, "恢复旧版"));

        assertThat(view.matchType()).isEqualTo("CROSS_REACTIVITY");
        assertThat(view.riskLevel()).isEqualTo("MEDIUM");
        assertThat(view.matchBasis()).isEqualTo("历史依据");
        assertThat(view.reviewStatus()).isEqualTo("PENDING");
        verify(ingredientAllergenMapper).update(any(), any());
        verify(auditLogMapper).insert(any(KnowledgeAuditLog.class));
    }

    @Test
    void listDrugsLocalScopeShouldMatchUserRegistryAndSupportAliasKeyword() {
        Page<Drug> page = new Page<>(1, 20);
        page.setRecords(List.of());
        page.setTotal(0);
        when(drugMapper.selectPage(any(), any())).thenReturn(page);
        DrugAlias alias = new DrugAlias();
        alias.setDrugId(9L);
        alias.setAliasName("阿莫仙");
        when(drugAliasMapper.selectList(any())).thenReturn(List.of(alias));

        PageView<AdminDrugView> result = service.listDrugs("阿莫仙", "LOCAL", 1, 20);

        assertThat(result.total()).isZero();
        assertThat(result.items()).isEmpty();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<Drug>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(drugMapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).contains("drug_status").contains("image_url")
                .contains("generic_name").contains("drug_id");
    }

    @Test
    void listDrugsAllScopeShouldNotApplyLocalLibraryFilter() {
        Page<Drug> page = new Page<>(1, 20);
        page.setRecords(List.of());
        page.setTotal(0);
        when(drugMapper.selectPage(any(), any())).thenReturn(page);

        service.listDrugs(null, "ALL", 1, 20);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<Drug>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(drugMapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).doesNotContain("image_url").doesNotContain("drug_status");
    }

    @Test
    void listDrugsInvalidScopeShouldBeRejected() {
        assertThatThrownBy(() -> service.listDrugs(null, "BAD", 1, 20))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(drugMapper, never()).selectPage(any(), any());
    }

    @Test
    void revertRuleWithoutSnapshotShouldBeRejected() {
        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(5L);
        rule.setIngredientId(10L);
        rule.setAllergenId(3L);
        when(ingredientAllergenMapper.selectById(5L)).thenReturn(rule);
        KnowledgeAuditLog audit = new KnowledgeAuditLog();
        audit.setAuditId(2L);
        audit.setEntityType("RULE");
        audit.setEntityId(5L);
        when(auditLogMapper.selectById(2L)).thenReturn(audit);

        assertThatThrownBy(() -> service.revertRule(9L, 5L, new RuleRevertRequest(2L, true, null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }
}
