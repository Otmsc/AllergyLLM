package com.allergyllm.platform.rag.retrieval;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.allergyllm.platform.knowledge.KnowledgeSource;
import com.allergyllm.platform.mapper.KnowledgeSourceMapper;
import com.allergyllm.platform.mapper.RagChunkMapper;
import com.allergyllm.platform.mapper.RagDocumentMapper;
import com.allergyllm.platform.rag.RagChunk;
import com.allergyllm.platform.rag.RagDocument;
import com.allergyllm.platform.rag.RagProperties;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Bm25RetrieverWarmupTest {

    @Mock(lenient = true) private RagDocumentMapper documentMapper;
    @Mock(lenient = true) private RagChunkMapper chunkMapper;
    @Mock(lenient = true) private KnowledgeSourceMapper sourceMapper;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(
                new MybatisConfiguration(), "bm25-warmup-test");
        TableInfoHelper.initTableInfo(assistant, RagDocument.class);
        TableInfoHelper.initTableInfo(assistant, RagChunk.class);
        TableInfoHelper.initTableInfo(assistant, KnowledgeSource.class);
    }

    private Bm25Retriever retriever() {
        return new Bm25Retriever(documentMapper, chunkMapper, sourceMapper,
                new ChineseTokenizer(), new RagProperties());
    }

    @Test
    void warmupBuildsIndexFromApprovedChunks() {
        when(documentMapper.selectList(any())).thenReturn(List.of(document(1L)));
        when(chunkMapper.selectList(any())).thenReturn(List.of(chunk(11L, 1L, "阿莫西林胶囊说明书：对青霉素类过敏者禁用。")));
        when(sourceMapper.selectBatchIds(any())).thenReturn(List.of());

        assertThat(retriever().warmup()).isEqualTo(1);
    }

    @Test
    void warmupReplacesSnapshotWithFreshData() {
        when(documentMapper.selectList(any())).thenReturn(List.of(document(1L)));
        when(chunkMapper.selectList(any()))
                .thenReturn(List.of(chunk(11L, 1L, "阿莫西林胶囊说明书：对青霉素类过敏者禁用。")))
                .thenReturn(List.of(
                        chunk(11L, 1L, "阿莫西林胶囊说明书：对青霉素类过敏者禁用。"),
                        chunk(12L, 1L, "用法用量：口服，一次 0.5g，每 8 小时一次。")));
        when(sourceMapper.selectBatchIds(any())).thenReturn(List.of());

        Bm25Retriever retriever = retriever();
        assertThat(retriever.warmup()).isEqualTo(1);
        assertThat(retriever.warmup()).isEqualTo(2);
    }

    @Test
    void warmupOnEmptyLibraryReturnsZero() {
        when(documentMapper.selectList(any())).thenReturn(List.of());

        assertThat(retriever().warmup()).isZero();
    }

    private RagDocument document(long id) {
        RagDocument document = new RagDocument();
        document.setDocumentId(id);
        document.setDocumentTitle("阿莫西林胶囊说明书");
        document.setDocType("DRUG_LABEL");
        document.setSourceId(1L);
        document.setReviewStatus("APPROVED");
        document.setRecordStatus(1);
        return document;
    }

    private RagChunk chunk(long id, long documentId, String content) {
        RagChunk chunk = new RagChunk();
        chunk.setChunkId(id);
        chunk.setDocumentId(documentId);
        chunk.setChunkNo(1);
        chunk.setContent(content);
        chunk.setRecordStatus(1);
        return chunk;
    }
}
