package com.hnucm.allergy.kg.importer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.kg.KnowledgeImportBatch;
import com.hnucm.allergy.kg.KnowledgeImportError;
import com.hnucm.allergy.kg.dto.KnowledgeViews;
import com.hnucm.allergy.mapper.AllergenMapper;
import com.hnucm.allergy.mapper.AllergenReactionMapper;
import com.hnucm.allergy.mapper.DrugCategoryMapper;
import com.hnucm.allergy.mapper.DrugIngredientMapper;
import com.hnucm.allergy.mapper.DrugInstructionMapper;
import com.hnucm.allergy.mapper.DrugMapper;
import com.hnucm.allergy.mapper.DrugSourceMapper;
import com.hnucm.allergy.mapper.IngredientAllergenMapper;
import com.hnucm.allergy.mapper.IngredientCategoryMapper;
import com.hnucm.allergy.mapper.IngredientMapper;
import com.hnucm.allergy.mapper.IngredientSourceMapper;
import com.hnucm.allergy.mapper.KnowledgeAuditLogMapper;
import com.hnucm.allergy.mapper.KnowledgeImportBatchMapper;
import com.hnucm.allergy.mapper.KnowledgeImportErrorMapper;
import com.hnucm.allergy.mapper.KnowledgeReactionMapper;
import com.hnucm.allergy.mapper.KnowledgeSourceMapper;
import com.hnucm.allergy.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class KnowledgeImportServiceTest {

    @Mock private DrugMapper drugMapper;
    @Mock private IngredientMapper ingredientMapper;
    @Mock private AllergenMapper allergenMapper;
    @Mock private DrugIngredientMapper drugIngredientMapper;
    @Mock private IngredientAllergenMapper ingredientAllergenMapper;
    @Mock private KnowledgeSourceMapper sourceMapper;
    @Mock private DrugSourceMapper drugSourceMapper;
    @Mock private DrugCategoryMapper categoryMapper;
    @Mock private IngredientCategoryMapper ingredientCategoryMapper;
    @Mock private KnowledgeReactionMapper reactionMapper;
    @Mock private AllergenReactionMapper allergenReactionMapper;
    @Mock private DrugInstructionMapper instructionMapper;
    @Mock private IngredientSourceMapper ingredientSourceMapper;
    @Mock private KnowledgeImportBatchMapper batchMapper;
    @Mock private KnowledgeImportErrorMapper errorMapper;
    @Mock private KnowledgeAuditLogMapper auditMapper;
    @Mock(lenient = true) private SysUserMapper userMapper;

    private KnowledgeImportService service;
    private final AtomicReference<KnowledgeImportBatch> storedBatch = new AtomicReference<>();
    private final List<KnowledgeImportError> storedErrors = new ArrayList<>();

    @BeforeEach
    void setUp() {
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        service = new KnowledgeImportService(drugMapper, ingredientMapper, allergenMapper, drugIngredientMapper,
                ingredientAllergenMapper, sourceMapper, drugSourceMapper, categoryMapper,
                ingredientCategoryMapper, reactionMapper, allergenReactionMapper, instructionMapper,
                ingredientSourceMapper, batchMapper, errorMapper, auditMapper, new ObjectMapper(), transactionManager,
                userMapper);
        doAnswer(invocation -> {
            KnowledgeImportBatch batch = invocation.getArgument(0);
            batch.setBatchId(1L);
            storedBatch.set(batch);
            return 1;
        }).when(batchMapper).insert(any(KnowledgeImportBatch.class));
        when(batchMapper.selectById(any())).thenAnswer(invocation -> storedBatch.get());
        doAnswer(invocation -> {
            KnowledgeImportError error = invocation.getArgument(0);
            storedErrors.add(error);
            return 1;
        }).when(errorMapper).insert(any(KnowledgeImportError.class));
        when(errorMapper.selectList(any())).thenAnswer(invocation -> storedErrors);
    }

    @Test
    void missingRequiredFieldShouldFailWholeBatch() {
        String csv = "drug_generic_name,ingredient_name\n测试药品,\n";

        KnowledgeViews.ImportBatchView result = importCsv(csv);

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.errors()).anyMatch(error -> "MISSING_FIELD".equals(error.errorCode())
                && "ingredient_name".equals(error.columnName()));
        verify(drugMapper, never()).insert(any(com.hnucm.allergy.knowledge.Drug.class));
    }

    @Test
    void approvedRelationWithoutSourceShouldBeRejected() {
        String csv = "drug_generic_name,ingredient_name,allergen_name,match_basis,review_status\n"
                + "测试药品,测试成分,测试过敏原,测试依据,APPROVED\n";

        KnowledgeViews.ImportBatchView result = importCsv(csv);

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.errors()).anyMatch(error -> "SOURCE_REQUIRED".equals(error.errorCode()));
        verify(ingredientAllergenMapper, never()).insert(any(com.hnucm.allergy.knowledge.IngredientAllergen.class));
    }

    @Test
    void duplicateRowInFileShouldBeSkippedAndReported() {
        String csv = "drug_generic_name,ingredient_name\n测试药品,测试成分\n测试药品,测试成分\n";
        when(drugMapper.selectList(any())).thenReturn(List.of());
        when(ingredientMapper.selectOne(any())).thenReturn(null);
        when(drugIngredientMapper.selectOne(any())).thenReturn(null);
        doAnswer(invocation -> {
            com.hnucm.allergy.knowledge.Drug drug = invocation.getArgument(0);
            drug.setDrugId(100L);
            return 1;
        }).when(drugMapper).insert(any(com.hnucm.allergy.knowledge.Drug.class));
        doAnswer(invocation -> {
            com.hnucm.allergy.knowledge.Ingredient ingredient = invocation.getArgument(0);
            ingredient.setIngredientId(200L);
            return 1;
        }).when(ingredientMapper).insert(any(com.hnucm.allergy.knowledge.Ingredient.class));

        KnowledgeViews.ImportBatchView result = importCsv(csv);

        assertThat(result.status()).isEqualTo("PARTIAL");
        assertThat(result.totalRows()).isEqualTo(2);
        assertThat(result.successRows()).isEqualTo(1);
        assertThat(result.skippedRows()).isEqualTo(1);
        assertThat(result.errors()).anyMatch(error -> "DUPLICATE_IN_FILE".equals(error.errorCode()));
        assertThat(result.failedRows()).isZero();
    }

    @Test
    void errorsCsvShouldContainRowAndMessage() {
        String csv = "drug_generic_name,ingredient_name\n测试药品,\n";
        KnowledgeViews.ImportBatchView failed = importCsv(csv);

        String exported = service.errorsCsv(failed.batchId());

        assertThat(exported).contains("row_no").contains("MISSING_FIELD");
    }

    private KnowledgeViews.ImportBatchView importCsv(String csv) {
        return service.importBytes(csv.getBytes(StandardCharsets.UTF_8), "test.csv",
                ImportType.GRAPH, null);
    }

    @Test
    void retryWithoutStoredFileShouldBeRejected() {
        KnowledgeImportBatch batch = new KnowledgeImportBatch();
        batch.setBatchId(9L);
        batch.setImportType("GRAPH");
        batch.setStatus("FAILED");
        storedBatch.set(batch);
        when(batchMapper.selectById(9L)).thenReturn(batch);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.retryBatch(2L, 9L))
                .isInstanceOf(com.hnucm.allergy.common.BizException.class)
                .extracting(ex -> ((com.hnucm.allergy.common.BizException) ex).getErrorCode())
                .isEqualTo(com.hnucm.allergy.common.ErrorCode.VALIDATION);
    }

    @Test
    void retryShouldReuseStoredFileAndRecordRetryChain() {
        KnowledgeImportBatch source = new KnowledgeImportBatch();
        source.setBatchId(1L);
        source.setImportType("GRAPH");
        source.setFileName("bad.csv");
        source.setStatus("FAILED");
        source.setRetryCount(0);
        source.setFileContent("drug_generic_name,ingredient_name\n测试药品,\n".getBytes(StandardCharsets.UTF_8));
        storedBatch.set(source);
        storedErrors.clear();

        KnowledgeViews.ImportBatchView result = service.retryBatch(9L, 1L);

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.retryOfBatchId()).isEqualTo(1L);
        assertThat(result.retryCount()).isEqualTo(1);
        assertThat(result.canRetry()).isTrue();
        assertThat(storedBatch.get().getRetryOfBatchId()).isEqualTo(1L);
        assertThat(storedBatch.get().getFileContent()).isNotEmpty();
    }

    @Test
    void listBatchesShouldReturnSummaryWithRetryFlag() {
        KnowledgeImportBatch batch = new KnowledgeImportBatch();
        batch.setBatchId(3L);
        batch.setImportType("GRAPH");
        batch.setFileName("a.csv");
        batch.setStatus("FAILED");
        batch.setOperatorUserId(9L);
        batch.setRetryCount(0);
        batch.setFileContent(new byte[]{1});
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<KnowledgeImportBatch> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, 20);
        page.setRecords(List.of(batch));
        page.setTotal(1);
        when(batchMapper.selectPage(any(), any())).thenReturn(page);
        com.hnucm.allergy.user.SysUser user = new com.hnucm.allergy.user.SysUser();
        user.setUserId(9L);
        user.setUsername("admin");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user));

        var result = service.listBatches("FAILED", "GRAPH", 1, 20);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).operatorName()).isEqualTo("admin");
        assertThat(result.items().get(0).canRetry()).isTrue();
    }
}
