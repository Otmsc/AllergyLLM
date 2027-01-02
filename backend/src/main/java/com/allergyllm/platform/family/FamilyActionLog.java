package com.allergyllm.platform.family;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 家庭照护操作日志：记录谁在何时对某份档案做了什么，供家庭成员追溯协同照护。
 */
@Data
@TableName("family_action_log")
public class FamilyActionLog {

    @TableId(value = "log_id", type = IdType.AUTO)
    private Long logId;

    private Long profileId;

    private Long operatorUserId;

    private String actorRole;

    private String actionType;

    private String targetType;

    private Long targetId;

    private String summary;

    private LocalDateTime createdAt;
}
