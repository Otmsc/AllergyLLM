package com.allergyllm.platform.rag.retrieval;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.RagChunkMapper;
import com.allergyllm.platform.mapper.RagDocumentMapper;
import com.allergyllm.platform.rag.RagChunk;
import com.allergyllm.platform.rag.RagDocument;
import com.allergyllm.platform.rag.RagProperties;
import com.allergyllm.platform.rag.embedding.EmbeddingResult;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VectorRetrieverTest {

    @Mock(lenient = true) private RagDocumentMapper documentMapper;
    @Mock(lenient = true) private RagChunkMapper chunkMapper;
    @Mock(lenient = true) private KnowledgeSourceMapper sourceMapper;

    private static final Bm25Retriever.RagSearchFilter APPROVED_ONLY =
            new Bm25Retriever.RagSearchFilter(null, null, false);
    private static final Bm25Retriever.RagSearchFilter WITH_PENDING =
            new Bm25Retriever.RagSearchFilter(null, null, true);

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(
                new MybatisConfiguration(), "vector-retriever-test");
        TableInfoHelper.initTableInfo(assistant, RagDocument.class);
        TableInfoHelper.initTableInfo(assistant, RagChunk.class);
        TableInfoHelper.initTableInfo(assistant, KnowledgeSource.class);
    }

    private VectorRetriever retriever() {
        return new VectorRetriever(documentMapper, chunkMapper, sourceMapper,
                new RagProperties(), new ObjectMapper());
    }

    private EmbeddingResult query(float[] vector) {
        return new EmbeddingResult(vector, "test-model", "v1", vector.length, "LOCAL", false);
    }

    private void stubLibrary(RagDocument document, RagChunk... chunks) {
        when(documentMapper.selectList(any())).thenReturn(List.of(document));
        when(chunkMapper.selectList(any())).thenReturn(List.of(chunks));
        when(sourceMapper.selectBatchIds(any())).thenReturn(List.of());
    }

    @Test
    void warmupBuildsSnapshotFromEmbeddedChunks() {
        stubLibrary(document(1L, "APPROVED"),
                chunk(11L, 1L, "[1,0]", "test-model", "v1"),
                chunk(12L, 1L, "[0,1]", "test-model", "v1"));

        assertThat(retriever().warmup()).isEqualTo(2);
    }

    @Test
    void retrieveAfterWarmupDoesNotReadDatabaseAgain() {
        stubLibrary(document(1L, "APPROVED"), chunk(11L, 1L, "[1,0]", "test-model", "v1"));
        VectorRetriever retriever = retriever();
        retriever.warmup();

        List<RetrievalHit> first = retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, null);
        List<RetrievalHit> second = retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, null);

        assertThat(first).hasSize(1);
        assertThat(first.get(0).chunkId()).isEqualTo(11L);
        assertThat(first.get(0).vectorScore()).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(second).hasSize(1);
        verify(documentMapper, times(1)).selectList(any());
        verify(chunkMapper, times(1)).selectList(any());
    }

    @Test
    void firstRetrieveLazilyBuildsSnapshotOnce() {
        stubLibrary(document(1L, "APPROVED"), chunk(11L, 1L, "[1,0]", "test-model", "v1"));
        VectorRetriever retriever = retriever();

        assertThat(retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, null)).hasSize(1);
        assertThat(retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, null)).hasSize(1);
        verify(documentMapper, times(1)).selectList(any());
        verify(chunkMapper, times(1)).selectList(any());
    }

    @Test
    void invalidateForcesSnapshotRebuild() {
        stubLibrary(document(1L, "APPROVED"), chunk(11L, 1L, "[1,0]", "test-model", "v1"));
        VectorRetriever retriever = retriever();
        retriever.warmup();
        retriever.invalidate();

        assertThat(retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, null)).hasSize(1);
        verify(documentMapper, times(2)).selectList(any());
        verify(chunkMapper, times(2)).selectList(any());
    }

    @Test
    void chunksWithDifferentModelOrVersionAreIgnored() {
        stubLibrary(document(1L, "APPROVED"),
                chunk(11L, 1L, "[1,0]", "other-model", "v1"),
                chunk(12L, 1L, "[1,0]", "test-model", "v2"));
        VectorRetriever retriever = retriever();
        retriever.warmup();

        assertThat(retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, null)).isEmpty();
    }

    @Test
    void pendingDocumentsRequireIncludeUnreviewed() {
        stubLibrary(document(1L, "PENDING"), chunk(11L, 1L, "[1,0]", "test-model", "v1"));
        VectorRetriever retriever = retriever();
        retriever.warmup();

        assertThat(retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, null)).isEmpty();
        assertThat(retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, WITH_PENDING, null)).hasSize(1);
    }

    @Test
    void requestedMinScoreOverridesProviderDefault() {
        stubLibrary(document(1L, "APPROVED"), chunk(11L, 1L, "[0,1]", "test-model", "v1"));
        VectorRetriever retriever = retriever();
        retriever.warmup();

        assertThat(retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, null)).isEmpty();
        List<RetrievalHit> hits = retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, -1.0);
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).vectorScore()).isCloseTo(0.0, org.assertj.core.data.Offset.offset(1e-9));
    }

    @Test
    void dimensionMismatchIsSkipped() {
        stubLibrary(document(1L, "APPROVED"), chunk(11L, 1L, "[1,0,0]", "test-model", "v1"));
        VectorRetriever retriever = retriever();
        retriever.warmup();

        assertThat(retriever.retrieve(query(new float[]{1, 0}), List.of(), 5, APPROVED_ONLY, -1.0)).isEmpty();
    }

    @Test
    void invalidVectorJsonIsSkippedDuringBuild() {
        stubLibrary(document(1L, "APPROVED"),
                chunk(11L, 1L, "not-json", "test-model", "v1"),
                chunk(12L, 1L, "[1,0]", "test-model", "v1"));

        assertThat(retriever().warmup()).isEqualTo(1);
    }

    private RagDocument document(long id, String reviewStatus) {
        RagDocument document = new RagDocument();
        document.setDocumentId(id);
        document.setDocumentTitle("阿莫西林胶囊说明书");
        document.setDocType("DRUG_LABEL");
        document.setSourceId(1L);
        document.setReviewStatus(reviewStatus);
        document.setRecordStatus(1);
        return document;
    }

    private RagChunk chunk(long id, long documentId, String embeddingJson, String model, String version) {
        RagChunk chunk = new RagChunk();
        chunk.setChunkId(id);
        chunk.setDocumentId(documentId);
        chunk.setChunkNo(1);
        chunk.setContent("阿莫西林胶囊说明书：对青霉素类过敏者禁用。");
        chunk.setRecordStatus(1);
        chunk.setEmbeddingJson(embeddingJson);
        chunk.setEmbeddingModel(model);
        chunk.setEmbeddingVersion(version);
        return chunk;
    }
}
