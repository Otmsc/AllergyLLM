package com.allergyllm.platform.rag;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ai_rag_chunk")
public class RagChunk {

    @TableId(value = "chunk_id", type = IdType.AUTO)
    private Long chunkId;

    private Long documentId;

    private Integer chunkNo;

    private String content;

    private String contentHash;

    private Integer charCount;

    private Integer tokenCount;

    private String embeddingJson;

    private String embeddingModel;

    private String embeddingVersion;

    private Integer embeddingDim;

    private String metadataJson;

    private Integer recordStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
