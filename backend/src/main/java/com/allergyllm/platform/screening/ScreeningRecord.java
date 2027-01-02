package com.allergyllm.platform.screening;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("screening_record")
public class ScreeningRecord {

    @TableId(value = "screening_id", type = IdType.AUTO)
    private Long screeningId;

    private Long profileId;

    private Long operatorUserId;

    private Long drugId;

    private String inputDrugName;

    private String drugNameSnapshot;

    private String manufacturerSnapshot;

    private String strengthSnapshot;

    private String labelVersionSnapshot;

    private String matchStatus;

    private String riskLevel;

    private Integer matchedCount;

    private String resultSummary;

    private LocalDateTime createdAt;
}
