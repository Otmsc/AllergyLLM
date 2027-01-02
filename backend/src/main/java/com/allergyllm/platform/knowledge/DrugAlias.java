package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("drug_alias")
public class DrugAlias {

    @TableId(value = "drug_alias_id", type = IdType.AUTO)
    private Long drugAliasId;

    private Long drugId;

    private String aliasName;

    private String aliasType;

    private Long sourceId;

    private LocalDateTime createdAt;
}
