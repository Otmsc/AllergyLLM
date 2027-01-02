package com.allergyllm.platform.kg;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("knowledge_reaction")
public class KnowledgeReaction {

    @TableId(value = "reaction_id", type = IdType.AUTO)
    private Long reactionId;

    private String reactionCode;

    private String reactionName;

    private String reactionType;

    private String severityCode;

    private String description;

    private Integer recordStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
