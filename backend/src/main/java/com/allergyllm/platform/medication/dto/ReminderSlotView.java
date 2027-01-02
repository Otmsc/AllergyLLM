package com.allergyllm.platform.medication.dto;

import java.time.LocalDateTime;

/**
 * 单条用药提醒点（DEC-105）：未来 N 天内某计划某时间点的提醒，Web 端系统通知与安卓端本地通知共用。
 *
 * @param planId          用药计划 ID
 * @param drugName        药品名称快照
 * @param doseDesc        剂量说明（可为空）
 * @param slotTime        时间点 HH:mm
 * @param at              提醒时间（服务器本地时区 Asia/Shanghai）
 * @param reminderEnabled 该计划是否开启提醒
 * @param alarmEnabled    该计划是否已设手机闹钟
 */
public record ReminderSlotView(Long planId, String drugName, String doseDesc, String slotTime,
                               LocalDateTime at, boolean reminderEnabled, boolean alarmEnabled) {
}
