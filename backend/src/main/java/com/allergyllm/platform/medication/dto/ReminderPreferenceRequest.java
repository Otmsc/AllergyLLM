package com.allergyllm.platform.medication.dto;

/** 用药计划提醒偏好（DEC-105）：应用内提醒开关 / 是否已设手机闹钟。 */
public record ReminderPreferenceRequest(Boolean reminderEnabled, Boolean alarmEnabled) {
}
