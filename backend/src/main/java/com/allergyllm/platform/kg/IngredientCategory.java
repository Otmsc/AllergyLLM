package com.allergyllm.platform.kg;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ingredient_category")
public class IngredientCategory {

    @TableId(value = "ingredient_category_id", type = IdType.AUTO)
    private Long ingredientCategoryId;

    private Long ingredientId;

    private Long categoryId;

    private Integer isPrimary;

    private Long sourceId;

    private String reviewStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
