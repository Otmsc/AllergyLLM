package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.rag.RagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QueryUnderstandingServiceTest {

    private QueryUnderstandingService service;

    @BeforeEach
    void setUp() {
        EntityRecognizer recognizer = mock(EntityRecognizer.class);
        KnowledgeDictionary dictionary = mock(KnowledgeDictionary.class);
        when(recognizer.recognize(anyString())).thenReturn(List.of());
        service = new QueryUnderstandingService(recognizer, dictionary, new RagProperties());
    }

    @Test
    void removesPolitenessAndTrailingParticle() {
        QueryUnderstandingService.QueryUnderstanding result =
                service.understand("请问 阿莫西林胶囊有什么禁忌吗？");

        assertThat(result.cleaned()).doesNotStartWith("请问").doesNotEndWith("吗");
        assertThat(result.cleaned()).contains("阿莫西林胶囊");
    }

    @Test
    void expandsLayTermsWithoutChangingOriginalQuery() {
        QueryUnderstandingService.QueryUnderstanding result = service.understand("消炎药有哪些");

        assertThat(result.original()).isEqualTo("消炎药有哪些");
        assertThat(result.rewritten()).contains("抗生素");
    }

    @Test
    void rejectsBlankQuery() {
        assertThatThrownBy(() -> service.understand("   ")).isInstanceOf(BizException.class);
    }
}
