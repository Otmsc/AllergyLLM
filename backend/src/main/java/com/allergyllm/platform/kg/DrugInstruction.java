package com.allergyllm.platform.kg;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("drug_instruction")
public class DrugInstruction {

    @TableId(value = "instruction_id", type = IdType.AUTO)
    private Long instructionId;

    private Long drugId;

    private String sectionCode;

    private String sectionTitle;

    private String content;

    private Long sourceId;

    private String labelVersion;

    private String reviewStatus;

    private Integer recordStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
