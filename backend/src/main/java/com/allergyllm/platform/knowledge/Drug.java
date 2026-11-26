package com.hnucm.allergy.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("drug")
public class Drug {

    @TableId(value = "drug_id", type = IdType.AUTO)
    private Long drugId;

    private String genericName;

    private String brandName;

    private String manufacturer;

    private String approvalNo;

    private String dosageForm;

    private String strength;

    private String regionCode;

    private String labelVersion;

    private Integer drugStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
