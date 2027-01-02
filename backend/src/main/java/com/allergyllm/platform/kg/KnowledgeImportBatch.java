package com.allergyllm.platform.kg;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("knowledge_import_batch")
public class KnowledgeImportBatch {

    @TableId(value = "batch_id", type = IdType.AUTO)
    private Long batchId;

    private String importType;

    private String fileName;

    private String fileHash;

    private Integer totalRows;

    private Integer successRows;

    private Integer skippedRows;

    private Integer failedRows;

    private String status;

    private Long operatorUserId;

    private String errorFileName;

    /** 原始上传文件内容（仅用于失败重试，不对外返回） */
    private byte[] fileContent;

    private Long retryOfBatchId;

    private Integer retryCount;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    private LocalDateTime createdAt;
}
