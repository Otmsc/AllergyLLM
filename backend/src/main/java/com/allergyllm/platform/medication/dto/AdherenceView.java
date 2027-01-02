package com.allergyllm.platform.medication.dto;

import java.util.List;

public record AdherenceView(
        int days,
        int planned,
        int taken,
        int skipped,
        int missed,
        int pending,
        int adherenceRate,
        List<AdherenceDayView> items) {
}
