package com.allergyllm.platform.profile;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("profile_allergy")
public class ProfileAllergy {

    @TableId(value = "profile_allergy_id", type = IdType.AUTO)
    private Long profileAllergyId;

    private Long profileId;

    private Long allergenId;

    private String reactionDesc;

    private String severityCode;

    private String recordStatus;

    private String sourceType;

    private LocalDate confirmedDate;

    private String note;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
