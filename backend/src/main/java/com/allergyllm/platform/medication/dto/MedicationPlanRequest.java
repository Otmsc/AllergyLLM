package com.allergyllm.platform.medication.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * 用药计划新增/编辑请求。时间点格式 HH:mm，由服务层规范化与校验。
 */
public record MedicationPlanRequest(
        Long drugId,
        @NotBlank @Size(max = 150) String drugName,
        @Size(max = 100) String doseDesc,
        @Size(max = 100) String frequencyDesc,
        Integer timesPerDay,
        List<String> scheduleTimes,
        @NotNull LocalDate startDate,
        LocalDate endDate,
        String planStatus,
        @Size(max = 500) String note) {
}
