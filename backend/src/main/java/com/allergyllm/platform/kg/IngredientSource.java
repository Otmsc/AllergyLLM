package com.allergyllm.platform.kg;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ingredient_source")
public class IngredientSource {

    @TableId(value = "ingredient_source_id", type = IdType.AUTO)
    private Long ingredientSourceId;

    private Long ingredientId;

    private Long sourceId;

    private String sourceItemRef;

    private Integer isPrimary;

    private String verifiedStatus;

    private Long verifiedBy;

    private LocalDateTime verifiedAt;

    private LocalDateTime createdAt;
}
