package com.allergyllm.platform.rag;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("ai_rag_document")
public class RagDocument {

    @TableId(value = "document_id", type = IdType.AUTO)
    private Long documentId;

    private String documentTitle;

    private Long sourceId;

    private String docType;

    private Long applicableDrugId;

    private String applicableDrugNames;

    private LocalDate publishDate;

    private LocalDate revisionDate;

    private String version;

    private String reviewStatus;

    private String reviewComment;

    private Long reviewedBy;

    private LocalDateTime reviewedAt;

    private String originalFileName;

    private String fileHash;

    private String storedPath;

    private Long fileSize;

    private String rawText;

    private String cleanText;

    private String metadataJson;

    private Long previousDocumentId;

    private Integer recordStatus;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
