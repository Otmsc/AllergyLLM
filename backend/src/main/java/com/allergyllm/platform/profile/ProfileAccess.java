package com.allergyllm.platform.profile;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("profile_access")
public class ProfileAccess {

    @TableId(value = "access_id", type = IdType.AUTO)
    private Long accessId;

    private Long profileId;

    private Long userId;

    private String permissionCode;

    /** 家属备注，档案所有者设置，仅用于成员列表展示 */
    private String memberRemark;

    private Long grantedByUserId;

    private Integer accessStatus;

    /** 共享授权有效期；NULL = 长期有效 */
    private LocalDateTime expiresAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
