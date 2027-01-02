package com.allergyllm.platform.medication;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("adverse_reaction")
public class AdverseReaction {

    @TableId(value = "reaction_id", type = IdType.AUTO)
    private Long reactionId;

    private Long profileId;

    private Long medicationId;

    private String drugNameSnapshot;

    private LocalDateTime occurredAt;

    private String symptomDesc;

    private String severityCode;

    private String outcomeDesc;

    private String reportSource;

    private String note;

    private LocalDateTime createdAt;
}
