package com.allergyllm.platform.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.allergyllm.platform.admin.dto.GovernanceViews;
import com.allergyllm.platform.kg.IngredientSource;
import com.allergyllm.platform.kg.KnowledgeImportBatch;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.DrugIngredient;
import com.allergyllm.platform.knowledge.DrugSource;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.knowledge.IngredientAllergen;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.DrugIngredientMapper;
import com.allergyllm.platform.mapper.DrugMapper;
import com.allergyllm.platform.mapper.DrugSourceMapper;
import com.allergyllm.platform.mapper.IngredientAllergenMapper;
import com.allergyllm.platform.mapper.IngredientMapper;
import com.allergyllm.platform.mapper.IngredientSourceMapper;
import com.allergyllm.platform.mapper.KnowledgeAuditLogMapper;
import com.allergyllm.platform.mapper.KnowledgeImportBatchMapper;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminGovernanceServiceTest {

    @Mock private IngredientMapper ingredientMapper;
    @Mock private IngredientAllergenMapper ingredientAllergenMapper;
    @Mock private DrugIngredientMapper drugIngredientMapper;
    @Mock private KnowledgeSourceMapper sourceMapper;
    @Mock private DrugSourceMapper drugSourceMapper;
    @Mock private IngredientSourceMapper ingredientSourceMapper;
    @Mock private DrugMapper drugMapper;
    @Mock private KnowledgeImportBatchMapper batchMapper;
    @Mock private KnowledgeAuditLogMapper auditLogMapper;
    @Mock private SysUserMapper userMapper;

    private AdminGovernanceService service;

    @BeforeEach
    void setUp() {
        service = new AdminGovernanceService(ingredientMapper, ingredientAllergenMapper,
                drugIngredientMapper, sourceMapper, drugSourceMapper, ingredientSourceMapper,
                drugMapper, batchMapper, auditLogMapper, userMapper);
    }

    private Ingredient ingredient(long id, String name) {
        Ingredient item = new Ingredient();
        item.setIngredientId(id);
        item.setStandardName(name);
        item.setIngredientType("ACTIVE");
        item.setRecordStatus(1);
        return item;
    }

    private Drug drug(long id, String name, String imageUrl) {
        Drug item = new Drug();
        item.setDrugId(id);
        item.setGenericName(name);
        item.setImageUrl(imageUrl);
        item.setDrugStatus(1);
        return item;
    }

    @Test
    void overviewShouldAggregateCoverageSourcesImagesAndImports() {
        when(ingredientMapper.selectList(any())).thenReturn(List.of(
                ingredient(10L, "阿莫西林"), ingredient(11L, "乳糖")));
        IngredientAllergen approved = new IngredientAllergen();
        approved.setRelationId(5L);
        approved.setIngredientId(10L);
        approved.setReviewStatus("APPROVED");
        when(ingredientAllergenMapper.selectList(any())).thenReturn(List.of(approved));
        when(ingredientAllergenMapper.selectCount(any())).thenReturn(3L);
        when(ingredientAllergenMapper.selectCount(null)).thenReturn(3L);

        DrugIngredient link = new DrugIngredient();
        link.setDrugId(1L);
        link.setIngredientId(11L);
        when(drugIngredientMapper.selectList(any())).thenReturn(List.of(link));

        when(sourceMapper.selectCount(null)).thenReturn(4L);
        when(sourceMapper.selectCount(any())).thenReturn(3L);
        DrugSource ds = new DrugSource();
        ds.setDrugSourceId(1L);
        ds.setDrugId(1L);
        ds.setSourceId(9L);
        ds.setVerifiedStatus("PENDING");
        when(drugSourceMapper.selectList(any())).thenReturn(List.of(ds));
        when(ingredientSourceMapper.selectList(any())).thenReturn(List.of());

        Drug sampleDrug = drug(1L, "有图药", "/img/a.jpg");
        when(drugMapper.selectList(any())).thenReturn(List.of(
                sampleDrug,
                drug(2L, "缺图药", null),
                drug(3L, "占位图药", "/img/drug-placeholder.svg")));
        when(drugMapper.selectBatchIds(any())).thenReturn(List.of(sampleDrug));
        KnowledgeSource sampleSource = new KnowledgeSource();
        sampleSource.setSourceId(9L);
        sampleSource.setSourceName("药典");
        sampleSource.setSourceType("REGULATORY_LABEL");
        when(sourceMapper.selectBatchIds(any())).thenReturn(List.of(sampleSource));

        when(batchMapper.selectCount(any())).thenReturn(2L);
        when(batchMapper.selectCount(null)).thenReturn(2L);
        Page<KnowledgeImportBatch> emptyBatch = new Page<>(1, 1);
        emptyBatch.setRecords(List.of());
        when(batchMapper.selectPage(any(), any())).thenReturn(emptyBatch);

        Page<KnowledgeAuditLog> emptyAudit = new Page<>(1, 8);
        emptyAudit.setRecords(List.of());
        when(auditLogMapper.selectPage(any(), any())).thenReturn(emptyAudit);

        GovernanceViews.OverviewView overview = service.overview();

        assertThat(overview.rules().ingredientTotal()).isEqualTo(2);
        assertThat(overview.rules().ingredientCovered()).isEqualTo(1);
        assertThat(overview.rules().ingredientUncovered()).isEqualTo(1);
        assertThat(overview.rules().coverageRate()).isEqualTo(50);
        assertThat(overview.uncoveredIngredients()).hasSize(1);
        assertThat(overview.uncoveredIngredients().get(0).standardName()).isEqualTo("乳糖");
        assertThat(overview.uncoveredIngredients().get(0).drugCount()).isEqualTo(1);
        assertThat(overview.images().drugTotal()).isEqualTo(3);
        assertThat(overview.images().withImage()).isEqualTo(1);
        assertThat(overview.images().missingImage()).isEqualTo(1);
        assertThat(overview.images().placeholderImage()).isEqualTo(1);
        assertThat(overview.pendingSourceLinks()).hasSize(1);
        assertThat(overview.pendingSourceLinks().get(0).entityName()).isEqualTo("有图药");
        assertThat(overview.imageIssues()).hasSize(2);
    }

    @Test
    void auditLogsShouldMapOperatorAndSupportCsvExport() {
        KnowledgeAuditLog log = new KnowledgeAuditLog();
        log.setAuditId(1L);
        log.setOperatorUserId(9L);
        log.setEntityType("RULE");
        log.setEntityId(5L);
        log.setOperationType("REVIEW");
        log.setBeforeData("{\"reviewStatus\":\"PENDING\"}");
        log.setAfterData("{\"reviewStatus\":\"APPROVED\"}");
        log.setChangeReason("依据充分, 通过");
        log.setCreatedAt(LocalDateTime.now());
        Page<KnowledgeAuditLog> page = new Page<>(1, 20);
        page.setRecords(List.of(log));
        page.setTotal(1);
        when(auditLogMapper.selectPage(any(), any())).thenReturn(page);
        when(auditLogMapper.selectList(any())).thenReturn(List.of(log));
        SysUser admin = new SysUser();
        admin.setUserId(9L);
        admin.setUsername("admin");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(admin));

        GovernanceViews.AuditLogView view = service.listAuditLogs("RULE", 5L, 9L, "REVIEW",
                "通过", null, null, 1, 20).items().get(0);

        assertThat(view.operatorName()).isEqualTo("admin");
        assertThat(view.afterData()).contains("APPROVED");
        String csv = service.auditLogsCsv("RULE", 5L, null, null, null, null, null);
        assertThat(csv).contains("audit_id,created_at");
        assertThat(csv).contains("\"依据充分, 通过\"");
        assertThat(csv).contains("admin");
    }

    @Test
    void listSourceLinksShouldFilterByTypeAndStatus() {
        DrugSource ds = new DrugSource();
        ds.setDrugSourceId(10L);
        ds.setDrugId(1L);
        ds.setSourceId(9L);
        ds.setVerifiedStatus("VERIFIED");
        when(drugSourceMapper.selectList(any())).thenReturn(List.of(ds));
        IngredientSource is = new IngredientSource();
        is.setIngredientSourceId(20L);
        is.setIngredientId(2L);
        is.setSourceId(9L);
        is.setVerifiedStatus("PENDING");
        when(ingredientSourceMapper.selectList(any())).thenReturn(List.of(is));
        when(drugMapper.selectBatchIds(any())).thenReturn(List.of(drug(1L, "阿莫西林", null)));
        when(ingredientMapper.selectBatchIds(any())).thenReturn(List.of(ingredient(2L, "乳糖")));
        KnowledgeSource source = new KnowledgeSource();
        source.setSourceId(9L);
        source.setSourceName("药典");
        source.setSourceType("REGULATORY_LABEL");
        when(sourceMapper.selectBatchIds(any())).thenReturn(List.of(source));

        var pending = service.listSourceLinks("INGREDIENT", "PENDING", 1, 20);

        assertThat(pending.total()).isEqualTo(1);
        assertThat(pending.items().get(0).linkType()).isEqualTo("INGREDIENT");
        assertThat(pending.items().get(0).entityName()).isEqualTo("乳糖");
        assertThat(pending.items().get(0).sourceName()).isEqualTo("药典");
    }

    @Test
    void imageIssuesShouldFilterByType() {
        when(drugMapper.selectList(any())).thenReturn(List.of(
                drug(1L, "有图药", "/img/a.jpg"),
                drug(2L, "缺图药", "  "),
                drug(3L, "占位图药", "/img/placeholder.png")));

        var missing = service.listImageIssues("MISSING", 1, 20);
        var all = service.listImageIssues("ALL", 1, 20);

        assertThat(missing.total()).isEqualTo(1);
        assertThat(missing.items().get(0).drugId()).isEqualTo(2L);
        assertThat(all.total()).isEqualTo(2);
    }
}
