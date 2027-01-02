package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("drug_source")
public class DrugSource {

    @TableId(value = "drug_source_id", type = IdType.AUTO)
    private Long drugSourceId;

    private Long drugId;

    private Long sourceId;

    private String sourceItemRef;

    private Integer isPrimary;

    private String verifiedStatus;

    private Long verifiedBy;

    private LocalDateTime verifiedAt;

    private LocalDateTime createdAt;
}
