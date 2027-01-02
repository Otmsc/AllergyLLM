package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ingredient")
public class Ingredient {

    @TableId(value = "ingredient_id", type = IdType.AUTO)
    private Long ingredientId;

    private String standardName;

    private String englishName;

    private String ingredientType;

    private String description;

    private Integer recordStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
