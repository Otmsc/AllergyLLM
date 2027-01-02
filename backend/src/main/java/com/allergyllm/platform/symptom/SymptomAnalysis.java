package com.allergyllm.platform.symptom;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 过敏症状分析记录（DEC-104）：只存结构化结论与用户输入摘要，不存模型原始输出。 */
@Data
@TableName("symptom_analysis")
public class SymptomAnalysis {

    @TableId(value = "analysis_id", type = IdType.AUTO)
    private Long analysisId;

    private Long userId;

    private Long profileId;

    private String symptomText;

    private String triageLevel;

    private String resultJson;

    private Integer llmUsed;

    private LocalDateTime createdAt;
}
