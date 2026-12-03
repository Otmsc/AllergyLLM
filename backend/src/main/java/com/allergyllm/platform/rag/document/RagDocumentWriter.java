package com.hnucm.allergy.rag.document;

import com.hnucm.allergy.mapper.RagChunkMapper;
import com.hnucm.allergy.mapper.RagDocumentMapper;
import com.hnucm.allergy.rag.RagChunk;
import com.hnucm.allergy.rag.RagDocument;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class RagDocumentWriter {

    private final RagDocumentMapper documentMapper;
    private final RagChunkMapper chunkMapper;

    public RagDocumentWriter(RagDocumentMapper documentMapper, RagChunkMapper chunkMapper) {
        this.documentMapper = documentMapper;
        this.chunkMapper = chunkMapper;
    }

    @Transactional
    public RagDocument save(RagDocument document, List<RagChunk> chunks) {
        documentMapper.insert(document);
        for (RagChunk chunk : chunks) {
            chunk.setDocumentId(document.getDocumentId());
            chunkMapper.insert(chunk);
        }
        return document;
    }
}
