package com.allergyllm.platform.medication.dto;

import java.time.LocalDateTime;

/**
 * 单个计划时间点的当日状态：TAKEN / SKIPPED / PENDING（今天及未来）/ MISSED（已过期未打卡）。
 */
public record PlanSlotView(
        Long logId,
        String slotTime,
        String status,
        String note,
        LocalDateTime recordedAt) {
}
