package com.allergyllm.platform.knowledge;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 规则 AI 预审记录（每条规则保留最新一次；新规则/编辑/回滚重置为 QUEUED）。 */
@Data
@TableName("rule_ai_pre_review")
public class RuleAiPreReview {

    @TableId(value = "pre_review_id", type = IdType.AUTO)
    private Long preReviewId;

    private Long relationId;

    private String ruleHash;

    private String aiStatus;

    private String decision;

    private BigDecimal confidence;

    private String findingsJson;

    private String suggestedMatchType;

    private String suggestedRiskLevel;

    private String summary;

    private String model;

    private String promptVersion;

    private String errorMessage;

    private Long forcedBy;

    private String forcedReason;

    private LocalDateTime reviewedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
