package com.allergyllm.platform.rag.document;

import com.allergyllm.platform.mapper.RagChunkMapper;
import com.allergyllm.platform.mapper.RagDocumentMapper;
import com.allergyllm.platform.rag.RagChunk;
import com.allergyllm.platform.rag.RagDocument;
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
