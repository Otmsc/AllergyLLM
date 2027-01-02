package com.allergyllm.platform.medication;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用药计划：用户自行录入的服药安排，仅用于提醒与打卡，不生成任何用药建议。
 */
@Data
@TableName("medication_plan")
public class MedicationPlan {

    @TableId(value = "plan_id", type = IdType.AUTO)
    private Long planId;

    private Long profileId;

    private Long drugId;

    private String drugNameSnapshot;

    private String doseDesc;

    private String frequencyDesc;

    private Integer timesPerDay;

    private String scheduleTimes;

    private LocalDate startDate;

    private LocalDate endDate;

    private String planStatus;

    /** DEC-105：应用内提醒开关（1 开 / 0 关） */
    private Integer reminderEnabled;

    /** DEC-105：是否已一键设置手机闹钟（安卓端） */
    private Integer alarmEnabled;

    private String note;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
