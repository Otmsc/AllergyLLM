package com.hnucm.allergy.rag;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hnucm.allergy.mapper.RagChunkMapper;
import com.hnucm.allergy.mapper.RagDocumentMapper;
import com.hnucm.allergy.rag.document.RagDocumentService;
import com.hnucm.allergy.rag.dto.RagViews;
import com.hnucm.allergy.rag.embedding.EmbeddingService;
import com.hnucm.allergy.rag.query.KnowledgeDictionary;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class RagStatusService {

    private final RagDocumentService documentService;
    private final RagDocumentMapper documentMapper;
    private final RagChunkMapper chunkMapper;
    private final EmbeddingService embeddingService;
    private final KnowledgeDictionary dictionary;
    private final RagProperties properties;

    public RagStatusService(RagDocumentService documentService, RagDocumentMapper documentMapper,
                            RagChunkMapper chunkMapper, EmbeddingService embeddingService,
                            KnowledgeDictionary dictionary, RagProperties properties) {
        this.documentService = documentService;
        this.documentMapper = documentMapper;
        this.chunkMapper = chunkMapper;
        this.embeddingService = embeddingService;
        this.dictionary = dictionary;
        this.properties = properties;
    }

    public RagViews.RagStatusView status() {
        List<Long> approvedIds = documentMapper.selectList(Wrappers.<RagDocument>lambdaQuery()
                        .select(RagDocument::getDocumentId)
                        .eq(RagDocument::getReviewStatus, "APPROVED")
                        .eq(RagDocument::getRecordStatus, 1))
                .stream().map(RagDocument::getDocumentId).toList();
        long approvedChunks = documentService.countApprovedChunks(approvedIds);
        String thresholds = "bm25Weight=" + properties.getFusion().getBm25Weight()
                + ", vectorWeight=" + properties.getFusion().getVectorWeight()
                + ", rrfK=" + properties.getFusion().getRrfK()
                + ", vectorMinScore=" + (properties.getEmbedding().getMinScore() >= 0
                ? properties.getEmbedding().getMinScore() : "auto(local 0.10 / remote 0.30)")
                + ", high=" + properties.getFusion().getHighThreshold()
                + ", medium=" + properties.getFusion().getMediumThreshold();
        return new RagViews.RagStatusView(embeddingService.remoteConfigured(),
                embeddingService.remoteConfigured() ? "OPENAI_COMPATIBLE" : "LOCAL_HASH",
                embeddingService.configuredModel(), embeddingService.configuredVersion(),
                embeddingService.configuredDimension(), approvedIds.size(), (int) approvedChunks,
                (int) documentService.countPendingDocuments(), "MySQL ai_rag_chunk.embedding_json",
                "Java BM25 (k1=" + properties.getBm25().getK1() + ", b=" + properties.getBm25().getB()
                        + ", 中文二元组)", dictionary.size(), thresholds,
                LocalDateTime.now().toString());
    }
}
