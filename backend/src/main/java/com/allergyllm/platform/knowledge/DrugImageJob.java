package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 拍照识药作业记录（DEC-104）：原图识别后即删，仅留 OCR 文本与候选药品，用于追溯与排障。 */
@Data
@TableName("drug_image_job")
public class DrugImageJob {

    @TableId(value = "job_id", type = IdType.AUTO)
    private Long jobId;

    private Long userId;

    private String imageSha256;

    private String ocrText;

    private String candidatesJson;

    private Long chosenDrugId;

    private String status;

    private String provider;

    private BigDecimal confidence;

    private Integer durationMs;

    private String errorMessage;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
