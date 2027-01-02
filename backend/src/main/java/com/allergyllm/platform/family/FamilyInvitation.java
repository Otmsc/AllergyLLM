package com.allergyllm.platform.family;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("family_invitation")
public class FamilyInvitation {

    @TableId(value = "invitation_id", type = IdType.AUTO)
    private Long invitationId;

    private Long ownerUserId;

    private Long profileId;

    private String permissionCode;

    private String tokenHash;

    private LocalDateTime expiresAt;

    private LocalDateTime acceptedAt;

    private Long acceptedByUserId;

    private LocalDateTime revokedAt;

    private LocalDateTime createdAt;
}