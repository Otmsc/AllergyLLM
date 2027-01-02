package com.allergyllm.platform.ai;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 辅助建议调用记录（对应 ai_advice_record 表）。
 * 只保存最小必要的非身份信息，不保存姓名、手机号等个人敏感信息。
 */
@Data
@TableName("ai_advice_record")
public class AiAdviceRecord {

    @TableId(value = "advice_id", type = IdType.AUTO)
    private Long adviceId;

    private Long screeningId;

    private String provider;

    private String modelName;

    private String promptVersion;

    private String inputSummary;

    private String responseText;

    private String requestStatus;

    private String errorMessage;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer latencyMs;

    private LocalDateTime createdAt;
}
