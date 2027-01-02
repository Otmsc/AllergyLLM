package com.allergyllm.platform.allergen;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("allergen")
public class Allergen {

    @TableId(value = "allergen_id", type = IdType.AUTO)
    private Long allergenId;

    private String standardName;

    private String categoryCode;

    private String description;

    private String riskNote;

    private Integer recordStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
