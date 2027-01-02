package com.allergyllm.platform.rag;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ingredient_alias")
public class IngredientAlias {

    @TableId(value = "ingredient_alias_id", type = IdType.AUTO)
    private Long ingredientAliasId;

    private Long ingredientId;

    private String aliasName;

    private String languageCode;

    private LocalDateTime createdAt;
}
