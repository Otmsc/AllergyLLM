package com.allergyllm.platform.consent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_consent")
public class UserConsent {

    @TableId(value = "consent_id", type = IdType.AUTO)
    private Long consentId;

    private Long userId;

    private String consentVersion;

    private String purposeCode;

    private LocalDateTime agreedAt;

    private LocalDateTime withdrawnAt;

    private LocalDateTime createdAt;
}