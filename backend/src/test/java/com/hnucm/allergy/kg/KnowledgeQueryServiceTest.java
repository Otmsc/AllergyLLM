package com.hnucm.allergy.kg;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hnucm.allergy.allergen.Allergen;
import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.knowledge.Drug;
import com.hnucm.allergy.knowledge.DrugIngredient;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class KnowledgeQueryServiceTest {

    @Mock private DrugMapper drugMapper;
    @Mock private DrugAliasMapper drugAliasMapper;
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

    private KnowledgeQueryService service;

    @BeforeEach
    void setUp() {
        service = new KnowledgeQueryService(drugMapper, drugAliasMapper, ingredientMapper, allergenMapper,
                drugIngredientMapper, ingredientAllergenMapper, sourceMapper, drugSourceMapper,
                categoryMapper, ingredientCategoryMapper, reactionMapper, allergenReactionMapper,
                instructionMapper, ingredientSourceMapper);
    }

    private Drug drug(long id, String name) {
        Drug drug = new Drug();
        drug.setDrugId(id);
        drug.setGenericName(name);
        drug.setDrugStatus(1);
        return drug;
    }

    private Ingredient ingredient(long id, String name) {
        Ingredient ingredient = new Ingredient();
        ingredient.setIngredientId(id);
        ingredient.setStandardName(name);
        ingredient.setIngredientType("ACTIVE");
        ingredient.setRecordStatus(1);
        return ingredient;
    }

    private Allergen allergen(long id, String name) {
        Allergen allergen = new Allergen();
        allergen.setAllergenId(id);
        allergen.setStandardName(name);
        allergen.setCategoryCode("DRUG");
        allergen.setRecordStatus(1);
        return allergen;
    }

    private IngredientAllergen rule(long id, long ingredientId, long allergenId, String status) {
        IngredientAllergen rule = new IngredientAllergen();
        rule.setRelationId(id);
        rule.setIngredientId(ingredientId);
        rule.setAllergenId(allergenId);
        rule.setMatchType("DIRECT");
        rule.setRiskLevel("HIGH");
        rule.setMatchBasis("已审核说明书依据");
        rule.setSourceId(9L);
        rule.setReviewStatus(status);
        return rule;
    }

    private KnowledgeSource source() {
        KnowledgeSource source = new KnowledgeSource();
        source.setSourceId(9L);
        source.setSourceName("国家药品监督管理局");
        source.setSourceType("REGULATORY_LABEL");
        source.setDocumentTitle("阿莫西林胶囊说明书");
        source.setRevisionDate(LocalDate.of(2025, 1, 1));
        source.setSourceStatus(1);
        return source;
    }

    @Test
    void searchDrugShouldReturnIngredientAndApprovedRelationCounts() {
        Drug drug = drug(1L, "阿莫西林胶囊");
        Page<Drug> page = new Page<>();
        page.setRecords(List.of(drug));
        page.setTotal(1);
        when(drugMapper.selectPage(any(), any())).thenReturn(page);
        when(drugIngredientMapper.selectList(any())).thenReturn(List.of(link(1L, 10L), link(1L, 11L)));
        when(ingredientAllergenMapper.selectList(any())).thenReturn(List.of(rule(1L, 10L, 3L, "APPROVED")));

        var result = service.searchDrugs("阿莫西林", 1, 10);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items().get(0).ingredientCount()).isEqualTo(2);
        assertThat(result.items().get(0).approvedRelationCount()).isEqualTo(1);
    }

    @Test
    void missingDrugShouldReturn404() {
        when(drugMapper.selectById(999L)).thenReturn(null);

        assertThatThrownBy(() -> service.getDrug(999L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("药品不存在");
    }

    @Test
    void multiIngredientDrugShouldReturnAllIngredients() {
        when(drugMapper.selectById(1L)).thenReturn(drug(1L, "复方感冒药"));
        when(drugIngredientMapper.selectList(any())).thenReturn(List.of(link(1L, 10L), link(1L, 11L)));
        when(ingredientMapper.selectBatchIds(any())).thenReturn(List.of(
                ingredient(10L, "对乙酰氨基酚"), ingredient(11L, "伪麻黄碱")));
        when(ingredientCategoryMapper.selectList(any())).thenReturn(List.of());
        when(instructionMapper.selectList(any())).thenReturn(List.of());
        when(drugSourceMapper.selectList(any())).thenReturn(List.of());
        when(ingredientSourceMapper.selectList(any())).thenReturn(List.of());
        when(ingredientAllergenMapper.selectList(any())).thenReturn(List.of());

        KnowledgeViews.DrugDetail detail = service.getDrug(1L);

        assertThat(detail.ingredients()).hasSize(2);
        assertThat(detail.ingredients()).extracting(KnowledgeViews.IngredientItem::standardName)
                .containsExactly("对乙酰氨基酚", "伪麻黄碱");
    }

    @Test
    void missingIngredientShouldBeMarkedUnknownInsteadOfGuessed() {
        when(drugMapper.selectById(1L)).thenReturn(drug(1L, "数据缺失药品"));
        when(drugIngredientMapper.selectList(any())).thenReturn(List.of(link(1L, 99L)));
        when(ingredientMapper.selectBatchIds(any())).thenReturn(List.of());
        when(ingredientCategoryMapper.selectList(any())).thenReturn(List.of());

        var items = service.listDrugIngredients(1L);

        assertThat(items).hasSize(1);
        assertThat(items.get(0).standardName()).isEqualTo("未记录成分");
    }

    @Test
    void sameIngredientShouldBeSharedByMultipleDrugs() {
        when(ingredientMapper.selectById(10L)).thenReturn(ingredient(10L, "阿莫西林"));
        when(drugIngredientMapper.selectList(any())).thenReturn(List.of(link(1L, 10L), link(2L, 10L)));
        when(ingredientCategoryMapper.selectList(any())).thenReturn(List.of());
        when(drugMapper.selectBatchIds(any())).thenReturn(List.of(
                drug(1L, "阿莫西林胶囊"), drug(2L, "阿莫西林颗粒")));
        when(ingredientAllergenMapper.selectList(any())).thenReturn(List.of());

        var detail = service.getIngredient(10L);

        assertThat(detail.ingredient().drugCount()).isEqualTo(2);
        assertThat(detail.drugs()).hasSize(2);
    }

    @Test
    void unapprovedRelationShouldNotBeFormal() {
        when(ingredientAllergenMapper.selectById(5L)).thenReturn(rule(5L, 10L, 3L, "PENDING"));
        when(ingredientMapper.selectBatchIds(any())).thenReturn(List.of(ingredient(10L, "阿莫西林")));
        when(allergenMapper.selectBatchIds(any())).thenReturn(List.of(allergen(3L, "青霉素类")));
        when(sourceMapper.selectBatchIds(any())).thenReturn(List.of(source()));

        var relation = service.getRelation(5L);

        assertThat(relation.reviewStatus()).isEqualTo("PENDING");
        assertThat(relation.formal()).isFalse();
        assertThat(relation.source().documentTitle()).isEqualTo("阿莫西林胶囊说明书");
    }

    @Test
    void pathShouldOnlyReturnApprovedRelationsByDefault() {
        when(drugMapper.selectById(1L)).thenReturn(drug(1L, "阿莫西林胶囊"));
        when(allergenMapper.selectById(3L)).thenReturn(allergen(3L, "青霉素类"));
        when(drugIngredientMapper.selectList(any())).thenReturn(List.of(link(1L, 10L)));
        when(ingredientAllergenMapper.selectList(any())).thenReturn(List.of(rule(5L, 10L, 3L, "PENDING")));
        when(ingredientMapper.selectBatchIds(any())).thenReturn(List.of(ingredient(10L, "阿莫西林")));
        when(allergenMapper.selectBatchIds(any())).thenReturn(List.of(allergen(3L, "青霉素类")));
        when(sourceMapper.selectBatchIds(any())).thenReturn(List.of(source()));

        var result = service.getDrugAllergenPath(1L, 3L, false);

        assertThat(result.found()).isFalse();
        assertThat(result.status()).isEqualTo("NOT_APPROVED");
        assertThat(result.paths()).isEmpty();
    }

    private DrugIngredient link(long drugId, long ingredientId) {
        DrugIngredient link = new DrugIngredient();
        link.setDrugId(drugId);
        link.setIngredientId(ingredientId);
        link.setIngredientRole("ACTIVE");
        link.setSortNo(0);
        return link;
    }
}
