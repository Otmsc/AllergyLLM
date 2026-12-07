package com.hnucm.allergy.rag.embedding;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.rag.RagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * BUG-060 回归：远程 Embedding 逐批重试 + 管理端严格模式禁止静默降级为哈希向量。
 */
@ExtendWith(MockitoExtension.class)
class EmbeddingServiceTest {

    @Mock(lenient = true) private LocalHashEmbeddingProvider localProvider;
    @Mock(lenient = true) private OpenAiCompatibleEmbeddingProvider remoteProvider;

    private RagProperties properties;
    private EmbeddingService service;

    @BeforeEach
    void setUp() {
        properties = new RagProperties();
        service = new EmbeddingService(properties, localProvider, remoteProvider, new ObjectMapper());
        when(localProvider.embed(anyString())).thenReturn(new float[]{0.1f, 0.2f});
        when(localProvider.name()).thenReturn("local-hash-ngram-v1");
        when(localProvider.version()).thenReturn("2024-01");
        when(remoteProvider.name()).thenReturn("BAAI/bge-m3");
        when(remoteProvider.version()).thenReturn("2024-01");
    }

    private void remoteAvailable(boolean available) {
        when(remoteProvider.available()).thenReturn(available);
    }

    private List<float[]> vectors(int count) {
        List<float[]> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            result.add(new float[]{0.5f, 0.6f});
        }
        return result;
    }

    @Test
    void strictRemoteSuccessReturnsRemoteVectors() {
        remoteAvailable(true);
        when(remoteProvider.embedBatch(anyList())).thenReturn(vectors(2));

        List<EmbeddingResult> results = service.embedDocumentsStrict(List.of("文本一", "文本二"));

        assertThat(results).hasSize(2);
        assertThat(results.get(0).provider()).isEqualTo("REMOTE");
        assertThat(results.get(0).model()).isEqualTo("BAAI/bge-m3");
        assertThat(results.get(0).fallback()).isFalse();
    }

    @Test
    void strictRemoteFailureThrowsAfterThreeAttempts() {
        remoteAvailable(true);
        when(remoteProvider.embedBatch(anyList())).thenThrow(new IllegalStateException("429 限流"));

        assertThatThrownBy(() -> service.embedDocumentsStrict(List.of("文本一")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("429");
        verify(remoteProvider, times(3)).embedBatch(anyList());
    }

    @Test
    void strictRetriesTransientFailureThenSucceeds() {
        remoteAvailable(true);
        when(remoteProvider.embedBatch(anyList()))
                .thenThrow(new IllegalStateException("瞬时超时"))
                .thenReturn(vectors(1));

        List<EmbeddingResult> results = service.embedDocumentsStrict(List.of("文本一"));

        assertThat(results).hasSize(1);
        assertThat(results.get(0).provider()).isEqualTo("REMOTE");
        verify(remoteProvider, times(2)).embedBatch(anyList());
    }

    @Test
    void strictWithoutRemoteConfiguredUsesLocalHash() {
        remoteAvailable(false);

        List<EmbeddingResult> results = service.embedDocumentsStrict(List.of("文本一"));

        assertThat(results).hasSize(1);
        assertThat(results.get(0).provider()).isEqualTo("LOCAL_HASH");
        assertThat(results.get(0).model()).isEqualTo("local-hash-ngram-v1");
    }

    @Test
    void queryPathFallsBackToLocalOnRemoteFailure() {
        remoteAvailable(true);
        when(remoteProvider.embedBatch(anyList())).thenThrow(new IllegalStateException("服务不可用"));

        List<EmbeddingResult> results = service.embedDocuments(List.of("查询文本"));

        assertThat(results).hasSize(1);
        assertThat(results.get(0).provider()).isEqualTo("LOCAL_HASH");
        verify(remoteProvider, times(3)).embedBatch(anyList());
    }

    @Test
    void emptyTextsReturnEmptyList() {
        assertThat(service.embedDocumentsStrict(List.of())).isEmpty();
        assertThat(service.embedDocuments(List.of())).isEmpty();
        assertThat(service.embedDocumentsStrict(null)).isEmpty();
    }

    @Test
    void strictSplitsBatchesByConfiguredSize() {
        remoteAvailable(true);
        properties.getEmbedding().setBatchSize(16);
        when(remoteProvider.embedBatch(anyList())).thenAnswer(invocation -> {
            List<String> batch = invocation.getArgument(0);
            return vectors(batch.size());
        });
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            texts.add("文本" + i);
        }

        List<EmbeddingResult> results = service.embedDocumentsStrict(texts);

        assertThat(results).hasSize(20);
        verify(remoteProvider, times(2)).embedBatch(anyList());
    }
}
