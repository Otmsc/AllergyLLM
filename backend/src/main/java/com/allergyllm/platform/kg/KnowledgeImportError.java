package com.allergyllm.platform.kg;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("knowledge_import_error")
public class KnowledgeImportError {

    @TableId(value = "error_id", type = IdType.AUTO)
    private Long errorId;

    private Long batchId;

    private Integer rowNo;

    private String columnName;

    private String errorCode;

    private String errorMessage;

    private String severity;

    private String rawData;

    private LocalDateTime createdAt;
}
