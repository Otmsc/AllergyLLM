package com.allergyllm.platform.knowledge;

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

    private String fullName;

    private String englishName;

    private String manufacturer;

    private String approvalNo;

    private String dosageForm;

    private String strength;

    private String imageUrl;

    private String usageDosage;

    private String indications;

    private String contraindications;

    private String adverseReactions;

    private String storage;

    private String regionCode;

    private String labelVersion;

    private Integer drugStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
