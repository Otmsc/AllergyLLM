package com.hnucm.allergy.rag.query;

import com.hnucm.allergy.rag.dto.RagViews;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConflictDetectorTest {

    private final ConflictDetector detector = new ConflictDetector();

    @Test
    void detectsOppositeConclusionsAcrossApprovedDocuments() {
        List<RagViews.DocumentHit> documents = List.of(
                document(1, "文档A", "禁忌：对青霉素类过敏者禁用阿莫西林。"),
                document(2, "文档B", "用药说明：对青霉素类过敏者可以使用阿莫西林。"));

        ConflictDetector.Result result = detector.detect(documents, entities());

        assertThat(result.detected()).isTrue();
        assertThat(result.notes()).isNotEmpty();
    }

    @Test
    void doesNotFlagSamePolarity() {
        List<RagViews.DocumentHit> documents = List.of(
                document(1, "文档A", "禁忌：对青霉素类过敏者禁用阿莫西林。"),
                document(2, "文档B", "注意事项：对青霉素类过敏者不宜使用阿莫西林。"));

        assertThat(detector.detect(documents, entities()).detected()).isFalse();
    }

    @Test
    void doesNotFlagWithoutAllergenContext() {
        List<RagViews.DocumentHit> documents = List.of(
                document(1, "文档A", "禁忌：对青霉素类过敏者禁用阿莫西林。"),
                document(2, "文档B", "用药说明：对青霉素类过敏者可以使用阿莫西林。"));

        assertThat(detector.detect(documents, List.of(
                new RagViews.EntityItem("DRUG", 1L, "阿莫西林", "GENERIC_NAME", 1.0))).detected())
                .isFalse();
    }

    @Test
    void requiresMinimumTwoDocuments() {
        List<RagViews.DocumentHit> documents = List.of(
                document(1, "文档A", "禁忌：对青霉素类过敏者禁用阿莫西林。"));

        assertThat(detector.detect(documents, entities()).detected()).isFalse();
    }

    private RagViews.DocumentHit document(long id, String title, String snippet) {
        return new RagViews.DocumentHit(id, id, 1, title, "DRUG_LABEL", 1L, "阿莫西林胶囊",
                1L, "来源", "REGULATORY_LABEL", "发布者", "说明书", null, null, null,
                "v1", "APPROVED", true, snippet, 0.1, 10, 0.5,
                List.of("BM25"), List.of());
    }

    private List<RagViews.EntityItem> entities() {
        return List.of(new RagViews.EntityItem("DRUG", 1L, "阿莫西林", "GENERIC_NAME", 1.0),
                new RagViews.EntityItem("ALLERGEN", 1L, "青霉素类", "GENERIC_NAME", 1.0));
    }
}
