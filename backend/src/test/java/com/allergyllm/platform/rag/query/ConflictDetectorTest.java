package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.rag.dto.RagViews;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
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

    @Test
    void conflictNotesCarryAuthorityTierAndDates() {
        RagViews.DocumentHit negative = datedDocument(1, "文档A",
                "禁忌：对青霉素类过敏者禁用阿莫西林。",
                "REGULATORY_LABEL", LocalDate.of(2020, 1, 1), LocalDate.of(2023, 5, 1), "v1");
        RagViews.DocumentHit positive = datedDocument(2, "文档B",
                "用药说明：对青霉素类过敏者可以使用阿莫西林。",
                "PUBLIC_DATABASE", null, null, "v2");

        ConflictDetector.Result result = detector.detect(List.of(negative, positive), entities());

        assertThat(result.detected()).isTrue();
        assertThat(result.notes()).anySatisfy(note -> assertThat(note)
                .contains("监管来源").contains("2020-01-01").contains("2023-05-01").contains("v1"));
        assertThat(result.notes()).anySatisfy(note -> assertThat(note)
                .contains("公开资料").contains("未标注"));
    }

    @Test
    void conflictNotesFlagMultipleLabelVersionsOfSameDrug() {
        RagViews.DocumentHit negative = datedDocument(1, "文档A",
                "禁忌：对青霉素类过敏者禁用阿莫西林。",
                "REGULATORY_LABEL", null, LocalDate.of(2020, 1, 1), "v1");
        RagViews.DocumentHit positive = datedDocument(2, "文档B",
                "用药说明：对青霉素类过敏者可以使用阿莫西林。",
                "REGULATORY_LABEL", null, LocalDate.of(2024, 1, 1), "v2");

        ConflictDetector.Result result = detector.detect(List.of(negative, positive), entities());

        assertThat(result.detected()).isTrue();
        assertThat(result.notes()).anySatisfy(note -> assertThat(note)
                .contains("多个说明书版本").contains("v1").contains("v2")
                .contains("不构成裁决"));
    }

    @Test
    void noVersionNoteWhenConflictNotDetected() {
        RagViews.DocumentHit negative = datedDocument(1, "文档A",
                "禁忌：对青霉素类过敏者禁用阿莫西林。",
                "REGULATORY_LABEL", null, null, "v1");
        RagViews.DocumentHit samePolarity = datedDocument(2, "文档B",
                "注意事项：对青霉素类过敏者不宜使用阿莫西林。",
                "REGULATORY_LABEL", null, null, "v2");

        ConflictDetector.Result result = detector.detect(List.of(negative, samePolarity), entities());

        assertThat(result.detected()).isFalse();
        assertThat(result.notes()).isEmpty();
    }

    private RagViews.DocumentHit document(long id, String title, String snippet) {
        return new RagViews.DocumentHit(id, id, 1, title, "DRUG_LABEL", 1L, "阿莫西林胶囊",
                1L, "来源", "REGULATORY_LABEL", "发布者", "说明书", null, null, null,
                "v1", "APPROVED", true, snippet, 0.1, 10, 0.5,
                List.of("BM25"), List.of());
    }

    private RagViews.DocumentHit datedDocument(long id, String title, String snippet,
                                               String sourceType, LocalDate publishDate,
                                               LocalDate revisionDate, String version) {
        return new RagViews.DocumentHit(id, id, 1, title, "DRUG_LABEL", 1L, "阿莫西林胶囊",
                1L, "来源", sourceType, "发布者", "说明书", null, publishDate, revisionDate,
                version, "APPROVED", true, snippet, 0.1, 10, 0.5,
                List.of("BM25"), List.of());
    }

    private List<RagViews.EntityItem> entities() {
        return List.of(new RagViews.EntityItem("DRUG", 1L, "阿莫西林", "GENERIC_NAME", 1.0),
                new RagViews.EntityItem("ALLERGEN", 1L, "青霉素类", "GENERIC_NAME", 1.0));
    }
}
