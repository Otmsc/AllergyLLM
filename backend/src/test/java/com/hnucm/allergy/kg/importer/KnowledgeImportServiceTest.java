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
                ingredientSourceMapper, batchMapper, errorMapper, auditMapper, new ObjectMapper(), transactionManager);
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
}
