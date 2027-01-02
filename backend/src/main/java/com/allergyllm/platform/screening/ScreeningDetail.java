package com.allergyllm.platform.screening;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("screening_detail")
public class ScreeningDetail {

    @TableId(value = "detail_id", type = IdType.AUTO)
    private Long detailId;

    private Long screeningId;

    private Long ingredientId;

    private Long drugIngredientId;

    private Long profileAllergyId;

    private Long allergenId;

    private Long relationId;

    private String ingredientNameSnapshot;

    private String ingredientRoleSnapshot;

    private String allergenNameSnapshot;

    private String allergyRecordSnapshot;

    /** 非库字段：evaluate 只读路径携带的结构化严重度/确认状态（DEC-076 LLM 外发最小化用） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String severityCode;

    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String recordStatus;

    private String matchBasisSnapshot;

    private String sourceTitleSnapshot;

    private String matchStatus;

    private String matchType;

    private String reason;

    private Long sourceId;

    private String evidenceLevelSnapshot;

    private String evidenceQuoteSnapshot;

    private String evidenceLocatorSnapshot;

    private LocalDateTime createdAt;
}
