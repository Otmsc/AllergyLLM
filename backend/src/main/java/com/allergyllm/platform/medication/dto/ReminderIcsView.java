package com.hnucm.allergy.medication.dto;

public record ReminderIcsView(
        String filename,
        String content,
        int eventCount) {
}
