package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("knowledge_source")
public class KnowledgeSource {

    @TableId(value = "source_id", type = IdType.AUTO)
    private Long sourceId;

    private String sourceName;

    private String sourceType;

    private String publisher;

    private String sourceUrl;

    private String documentTitle;

    private String documentNo;

    private LocalDate publishedDate;

    private LocalDate revisionDate;

    private LocalDateTime retrievedAt;

    private String licenseNote;

    private Long createdBy;

    private Integer sourceStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
