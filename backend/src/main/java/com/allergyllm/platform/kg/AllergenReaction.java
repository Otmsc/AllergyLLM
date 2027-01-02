package com.allergyllm.platform.kg;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("allergen_reaction")
public class AllergenReaction {

    @TableId(value = "allergen_reaction_id", type = IdType.AUTO)
    private Long allergenReactionId;

    private Long allergenId;

    private Long reactionId;

    private String relationType;

    private Long sourceId;

    private String reviewStatus;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
