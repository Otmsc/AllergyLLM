package com.hnucm.allergy.family.dto;

import java.time.LocalDateTime;

public record FamilyActivityView(
        Long logId,
        Long profileId,
        Long operatorUserId,
        String operatorName,
        String actorRole,
        String actionType,
        String targetType,
        Long targetId,
        String summary,
        LocalDateTime createdAt) {
}
