package com.allergyllm.platform.rag;

import com.allergyllm.platform.rag.retrieval.Bm25Retriever;
import com.allergyllm.platform.rag.retrieval.VectorRetriever;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RagIndexWarmupListenerTest {

    @Mock(lenient = true) private Bm25Retriever bm25Retriever;
    @Mock(lenient = true) private VectorRetriever vectorRetriever;

    @Test
    void onReadyTriggersAsyncWarmupWhenEnabled() {
        RagProperties properties = new RagProperties();
        properties.setWarmupEnabled(true);
        when(bm25Retriever.warmup()).thenReturn(3);
        when(vectorRetriever.warmup()).thenReturn(3);

        new RagIndexWarmupListener(bm25Retriever, vectorRetriever, properties).onReady();

        verify(bm25Retriever, timeout(3000)).warmup();
        verify(vectorRetriever, timeout(3000)).warmup();
    }

    @Test
    void onReadySkipsWarmupWhenDisabled() {
        RagProperties properties = new RagProperties();
        properties.setWarmupEnabled(false);

        new RagIndexWarmupListener(bm25Retriever, vectorRetriever, properties).onReady();

        verify(bm25Retriever, never()).warmup();
        verify(vectorRetriever, never()).warmup();
    }

    @Test
    void warmupFailureIsSwallowedAndLogged() {
        RagProperties properties = new RagProperties();
        when(bm25Retriever.warmup()).thenThrow(new RuntimeException("db down"));
        when(vectorRetriever.warmup()).thenThrow(new RuntimeException("db down"));

        assertThatCode(() -> new RagIndexWarmupListener(bm25Retriever, vectorRetriever, properties).warmupQuietly())
                .doesNotThrowAnyException();
        verify(vectorRetriever).warmup();
    }
}
