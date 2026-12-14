package com.hnucm.allergy.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ingredient_allergen")
public class IngredientAllergen {

    @TableId(value = "relation_id", type = IdType.AUTO)
    private Long relationId;

    private Long ingredientId;

    private Long allergenId;

    private String matchType;

    private String riskLevel;

    private String matchBasis;

    private Long sourceId;

    private String reviewStatus;

    private Long reviewedBy;

    private LocalDateTime reviewedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
