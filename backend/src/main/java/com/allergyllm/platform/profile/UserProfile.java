package com.allergyllm.platform.profile;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_profile")
public class UserProfile {

    @TableId(value = "profile_id", type = IdType.AUTO)
    private Long profileId;

    private Long ownerUserId;

    private Long linkedUserId;

    private String profileName;

    private String relationToOwner;

    private String remark;

    private Integer isDefault;

    private Integer profileStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
