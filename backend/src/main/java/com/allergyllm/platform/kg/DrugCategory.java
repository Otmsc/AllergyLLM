package com.allergyllm.platform.kg;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("drug_category")
public class DrugCategory {

    @TableId(value = "category_id", type = IdType.AUTO)
    private Long categoryId;

    private String categoryCode;

    private String categoryName;

    private String categoryType;

    private String description;

    private Integer recordStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
