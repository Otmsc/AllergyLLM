package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("drug_ingredient")
public class DrugIngredient {

    @TableId(value = "drug_ingredient_id", type = IdType.AUTO)
    private Long drugIngredientId;

    private Long drugId;

    private Long ingredientId;

    private String ingredientRole;

    private String contentDesc;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
