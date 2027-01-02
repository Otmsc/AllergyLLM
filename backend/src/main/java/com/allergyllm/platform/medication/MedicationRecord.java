package com.allergyllm.platform.medication;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("medication_record")
public class MedicationRecord {

    @TableId(value = "medication_id", type = IdType.AUTO)
    private Long medicationId;

    private Long profileId;

    private Long drugId;

    private String drugNameSnapshot;

    private String doseDesc;

    private String frequencyDesc;

    private LocalDate startDate;

    private LocalDate endDate;

    private String medicationStatus;

    private String note;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
