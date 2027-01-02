package com.allergyllm.platform.rag;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.rag.dto.RagSearchRequest;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.embedding.EmbeddingResult;
import com.allergyllm.platform.rag.embedding.EmbeddingService;
import com.allergyllm.platform.rag.query.ConflictDetector;
import com.allergyllm.platform.rag.query.DrugEntityGuard;
import com.allergyllm.platform.rag.query.QueryUnderstandingService;
import com.allergyllm.platform.rag.query.RagGraphEnhancer;
import com.allergyllm.platform.rag.retrieval.Bm25Retriever;
import com.allergyllm.platform.rag.retrieval.RrfFusionService;
import com.allergyllm.platform.rag.retrieval.VectorRetriever;
import com.allergyllm.platform.security.AuthUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DEC-069 阶段一：检索通道消融开关。
 * 关闭向量通道时不得发起 Embedding 调用；关闭 BM25 时不得构建/查询 BM25；
 * 双通道同时关闭属于无效配置，必须显式报错而不是静默返回空结果。
 */
class RagSearchServiceChannelToggleTest {

    private QueryUnderstandingService understanding;
    private EmbeddingService embeddingService;
    private Bm25Retriever bm25Retriever;
    private VectorRetriever vectorRetriever;
    private RrfFusionService fusionService;
    private RagGraphEnhancer graphEnhancer;
    private ConflictDetector conflictDetector;
    private DrugEntityGuard drugEntityGuard;
    private RagProperties properties;
    private RagSearchService service;

    private final AuthUser user = new AuthUser(1L, "u", "USER");
    private final RagSearchRequest request = new RagSearchRequest("青霉素过敏", 5, null, null, null, null);

    @BeforeEach
    void setUp() {
        understanding = Mockito.mock(QueryUnderstandingService.class);
        embeddingService = Mockito.mock(EmbeddingService.class);
        bm25Retriever = Mockito.mock(Bm25Retriever.class);
        vectorRetriever = Mockito.mock(VectorRetriever.class);
        fusionService = Mockito.mock(RrfFusionService.class);
        graphEnhancer = Mockito.mock(RagGraphEnhancer.class);
        conflictDetector = Mockito.mock(ConflictDetector.class);
        drugEntityGuard = Mockito.mock(DrugEntityGuard.class);
        properties = new RagProperties();
        service = new RagSearchService(understanding, embeddingService, bm25Retriever,
                vectorRetriever, fusionService, graphEnhancer, conflictDetector,
                drugEntityGuard, properties);

        when(understanding.understand(anyString())).thenReturn(
                new QueryUnderstandingService.QueryUnderstanding("青霉素过敏", "青霉素过敏",
                        "青霉素过敏", List.of(), List.of()));
        when(embeddingService.embedQuery(anyString())).thenReturn(
                new EmbeddingResult(new float[]{0.1f}, "BAAI/bge-m3", "2024-01", 1024, "REMOTE", false));
        when(bm25Retriever.retrieve(any(), anyInt(), any())).thenReturn(List.of());
        when(vectorRetriever.retrieve(any(), anyList(), anyInt(), any(), anyDouble())).thenReturn(List.of());
        when(fusionService.fuse(anyList(), anyList(), anyInt(), anyBoolean())).thenReturn(List.of());
        when(graphEnhancer.enhance(anyList(), anyBoolean())).thenReturn(List.of());
        when(conflictDetector.detect(anyList(), anyList()))
                .thenReturn(new ConflictDetector.Result(false, List.of()));
    }

    @Test
    void vectorDisabledSkipsEmbeddingAndVectorChannel() {
        properties.getFusion().setVectorEnabled(false);
        RagViews.RagSearchResponse response = service.search(user, request);
        verify(embeddingService, never()).embedQuery(anyString());
        verify(vectorRetriever, never()).retrieve(any(), anyList(), anyInt(), any(), anyDouble());
        verify(bm25Retriever).retrieve(any(), anyInt(), any());
        assertThat(response.confidence().embeddingProvider()).isEqualTo("DISABLED");
        assertThat(response.confidence().vectorCandidates()).isZero();
    }

    @Test
    void bm25DisabledSkipsBm25Channel() {
        properties.getFusion().setBm25Enabled(false);
        RagViews.RagSearchResponse response = service.search(user, request);
        verify(bm25Retriever, never()).retrieve(any(), anyInt(), any());
        verify(embeddingService).embedQuery("青霉素过敏");
        verify(vectorRetriever).retrieve(any(), anyList(), anyInt(), any(), anyDouble());
        assertThat(response.confidence().bm25Candidates()).isZero();
        assertThat(response.confidence().embeddingProvider()).isEqualTo("REMOTE");
    }

    @Test
    void bothChannelsDisabledIsRejected() {
        properties.getFusion().setBm25Enabled(false);
        properties.getFusion().setVectorEnabled(false);
        assertThatThrownBy(() -> service.search(user, request))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
        verify(embeddingService, never()).embedQuery(anyString());
    }

    @Test
    void bothChannelsEnabledByDefault() {
        service.search(user, request);
        verify(embeddingService).embedQuery("青霉素过敏");
        verify(bm25Retriever).retrieve(any(), anyInt(), any());
        verify(vectorRetriever).retrieve(any(), anyList(), anyInt(), any(), anyDouble());
    }
}
