package com.allergyllm.platform.medication;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用药计划打卡日志：按 (计划, 日期, 时间点) 唯一，记录已服用/已跳过。
 */
@Data
@TableName("medication_plan_log")
public class MedicationPlanLog {

    @TableId(value = "log_id", type = IdType.AUTO)
    private Long logId;

    private Long planId;

    private Long profileId;

    private LocalDate planDate;

    private String slotTime;

    private String logStatus;

    private String note;

    private Long recordedBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
