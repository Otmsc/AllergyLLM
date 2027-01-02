package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.rag.dto.RagViews;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EntityRecognizerTest {

    @Mock
    private KnowledgeDictionary dictionary;

    private EntityRecognizer recognizer;

    @BeforeEach
    void setUp() {
        Drug amoxicillin = drug(1, "阿莫西林胶囊");
        Drug ibuprofen = drug(3, "布洛芬缓释胶囊");
        when(dictionary.drug(1L)).thenReturn(amoxicillin);
        when(dictionary.drug(3L)).thenReturn(ibuprofen);
        when(dictionary.terms()).thenReturn(List.of(
                term("DRUG", 1, "阿莫西林胶囊", "阿莫西林胶囊", "GENERIC_NAME", 1.0),
                term("DRUG", 1, "阿莫仙", "阿莫西林胶囊", "BRAND_NAME", 0.98),
                term("DRUG", 3, "布洛芬缓释胶囊", "布洛芬缓释胶囊", "GENERIC_NAME", 1.0),
                term("DRUG", 3, "芬必得", "布洛芬缓释胶囊", "BRAND_NAME", 0.98),
                term("INGREDIENT", 1, "阿莫西林", "阿莫西林", "GENERIC_NAME", 1.0),
                term("ALLERGEN", 1, "青霉素类", "青霉素类", "GENERIC_NAME", 1.0)));
        recognizer = new EntityRecognizer(dictionary);
    }

    @Test
    void recognizesGenericNameAndIngredient() {
        List<RagViews.EntityItem> entities = recognizer.recognize("阿莫西林胶囊有什么禁忌");

        assertThat(entities).anyMatch(item -> "DRUG".equals(item.type()) && item.id() == 1L);
        assertThat(entities).anyMatch(item -> "INGREDIENT".equals(item.type()) && item.id() == 1L);
    }

    @Test
    void recognizesBrandAlias() {
        List<RagViews.EntityItem> entities = recognizer.recognize("阿莫仙是做什么用的");

        assertThat(entities).anyMatch(item -> "DRUG".equals(item.type()) && item.id() == 1L
                && "BRAND_NAME".equals(item.matchedBy()));
    }

    @Test
    void recognizesMultipleDrugsByCoreName() {
        List<RagViews.EntityItem> entities = recognizer.recognize("阿莫西林和布洛芬能一起吃吗");

        assertThat(entities).anyMatch(item -> "DRUG".equals(item.type()) && item.id() == 1L);
        assertThat(entities).anyMatch(item -> "DRUG".equals(item.type()) && item.id() == 3L);
    }

    @Test
    void recognizesAllergenWithCategorySuffix() {
        List<RagViews.EntityItem> entities = recognizer.recognize("青霉素过敏可以吃阿莫西林吗");

        assertThat(entities).anyMatch(item -> "ALLERGEN".equals(item.type())
                && "青霉素类".equals(item.name()));
    }

    private KnowledgeDictionary.DictTerm term(String type, long id, String name, String canonical,
                                              String kind, double confidence) {
        return new KnowledgeDictionary.DictTerm(type, id, name, canonical, name, kind, confidence);
    }

    private Drug drug(long id, String name) {
        Drug drug = new Drug();
        drug.setDrugId(id);
        drug.setGenericName(name);
        drug.setDrugStatus(1);
        return drug;
    }
}
