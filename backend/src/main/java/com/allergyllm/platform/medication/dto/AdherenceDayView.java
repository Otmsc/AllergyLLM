package com.hnucm.allergy.medication.dto;

import java.time.LocalDate;

public record AdherenceDayView(
        LocalDate date,
        int planned,
        int taken,
        int skipped,
        int missed,
        int pending) {
}
