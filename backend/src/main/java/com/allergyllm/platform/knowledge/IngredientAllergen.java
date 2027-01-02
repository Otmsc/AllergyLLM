package com.allergyllm.platform.knowledge;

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

    /** 证据等级 A/B/C/D、原文摘录、定位（DEC-103 证据链） */
    private String evidenceLevel;

    private String evidenceQuote;

    private String evidenceLocator;

    private String reviewStatus;

    private Long reviewedBy;

    private LocalDateTime reviewedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
