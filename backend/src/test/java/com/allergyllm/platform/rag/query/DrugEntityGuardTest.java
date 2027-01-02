package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.rag.dto.RagViews;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

/**
 * B2 库外药名守卫单测（DEC-061，BUG-045）：
 * 库外药名拒答 / 库内药名与文档含药名放行 / 科普与口语放行三组，确保保守不误伤。
 */
@ExtendWith(MockitoExtension.class)
class DrugEntityGuardTest {

    @Mock
    private KnowledgeDictionary dictionary;

    private DrugEntityGuard guard;

    @BeforeEach
    void setUp() {
        guard = new DrugEntityGuard(dictionary);
        lenient().when(dictionary.terms()).thenReturn(List.of(
                term("DRUG", 1L, "阿莫西林胶囊", "阿莫西林胶囊"),
                term("DRUG", 2L, "头孢克肟片", "头孢克肟片"),
                term("DRUG", 3L, "吉非替尼片", "吉非替尼片"),
                term("ALLERGEN", 10L, "青霉素类", "青霉素类")));
    }

    private KnowledgeDictionary.DictTerm term(String type, Long id, String name, String canonical) {
        return new KnowledgeDictionary.DictTerm(type, id, name, canonical,
                com.allergyllm.platform.rag.support.TextNormalizer.matchKey(canonical), "EXACT_NAME", 1.0);
    }

    private RagViews.DocumentHit doc(String title, String drugNames, String snippet) {
        return new RagViews.DocumentHit(1L, 1L, 0, title, "DRUG_LABEL", null, drugNames,
                1L, "来源", "OFFICIAL", "发布方", title, null, null, null, "v1",
                "APPROVED", true, snippet, 0.5, 6.0, 0.4, List.of("BM25"), List.of());
    }

    private RagViews.EntityItem drugEntity(String name) {
        return new RagViews.EntityItem("DRUG", 1L, name, "EXACT_NAME", 1.0);
    }

    // ---- 组一：库外药名应判证据不足 ----

    @Test
    void semaglutideOutOfKnowledge() {
        assertThat(guard.isOutOfKnowledgeDrug("司美格鲁肽的用法用量", List.of(),
                List.of(doc("艾司唑仑片（舒乐安定）药品说明书要点", "艾司唑仑片", "镇静催眠")))).isTrue();
    }

    @Test
    void pembrolizumabOutOfKnowledge() {
        assertThat(guard.isOutOfKnowledgeDrug("帕博利珠单抗有什么不良反应", List.of(),
                List.of(doc("吡格列酮片（瑞彤）药品说明书要点", "吡格列酮片", "降糖")))).isTrue();
    }

    @Test
    void rituximabOutOfKnowledge() {
        assertThat(guard.isOutOfKnowledgeDrug("利妥昔单抗注射液怎么用", List.of(),
                List.of(doc("重组人胰岛素注射液说明书要点", "重组人胰岛素注射液", "降糖")))).isTrue();
    }

    @Test
    void ticagrelorOutOfKnowledge() {
        assertThat(guard.isOutOfKnowledgeDrug("替格瑞洛片有什么禁忌", List.of(),
                List.of(doc("氯雷他定片（开瑞坦）药品说明书要点", "氯雷他定片", "抗过敏")))).isTrue();
    }

    @Test
    void baloxavirOutOfKnowledge() {
        assertThat(guard.isOutOfKnowledgeDrug("玛巴洛沙韦片能治流感吗", List.of(),
                List.of(doc("厄贝沙坦片（安博维）药品说明书要点", "厄贝沙坦片", "降压")))).isTrue();
    }

    // ---- 组二：库内药名 / 文档含药名应放行 ----

    @Test
    void recognizedInKnowledgeDrugPasses() {
        assertThat(guard.isOutOfKnowledgeDrug("阿莫西林胶囊的禁忌是什么",
                List.of(drugEntity("阿莫西林胶囊")),
                List.of(doc("阿莫西林胶囊药品说明书要点", "阿莫西林胶囊", "青霉素类抗菌")))).isFalse();
    }

    @Test
    void candidatePresentInDocumentPasses() {
        assertThat(guard.isOutOfKnowledgeDrug("司美格鲁肽的用法用量", List.of(),
                List.of(doc("GLP-1受体激动剂科普", "", "司美格鲁肽属于GLP-1受体激动剂")))).isFalse();
    }

    @Test
    void candidatePresentInDictionaryPasses() {
        assertThat(guard.isOutOfKnowledgeDrug("吉非替尼的禁忌", List.of(),
                List.of(doc("某说明书", "", "无关正文")))).isFalse();
    }

    // ---- 组三：科普 / 口语 / 无关问句应放行（无药名词缀）----

    @Test
    void commonAllergenSciencePasses() {
        assertThat(guard.isOutOfKnowledgeDrug("常见的过敏原有哪些种类", List.of(),
                List.of(doc("常见过敏原总览", "", "食物药物吸入性过敏原")))).isFalse();
    }

    @Test
    void colloquialPeachPasses() {
        assertThat(guard.isOutOfKnowledgeDrug("吃桃子嘴巴痒是为什么", List.of(),
                List.of(doc("常见过敏原总览", "", "口腔过敏综合征")))).isFalse();
    }

    @Test
    void colloquialShrimpPasses() {
        assertThat(guard.isOutOfKnowledgeDrug("吃完虾身上起疹子怎么办", List.of(),
                List.of(doc("海鲜过敏：虾蟹与鱼类的主要过敏原", "", "虾蟹过敏")))).isFalse();
    }

    @Test
    void irrelevantWeatherPasses() {
        assertThat(guard.isOutOfKnowledgeDrug("今天天气怎么样", List.of(), List.of())).isFalse();
    }
}
