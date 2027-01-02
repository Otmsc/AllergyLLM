package com.allergyllm.platform.rag;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("allergen_alias")
public class AllergenAlias {

    @TableId(value = "alias_id", type = IdType.AUTO)
    private Long aliasId;

    private Long allergenId;

    private String aliasName;

    private String languageCode;

    private LocalDateTime createdAt;
}
