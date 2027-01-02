package com.allergyllm.platform.medication.dto;

public record ReminderIcsView(
        String filename,
        String content,
        int eventCount) {
}
