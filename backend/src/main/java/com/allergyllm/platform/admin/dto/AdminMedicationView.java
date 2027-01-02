package com.allergyllm.platform.admin.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 管理端用药记录视图：用药记录本身 + 所属档案信息 + 关联反应汇总。
 */
public record AdminMedicationView(Long medicationId, Long profileId, String profileName,
                                  String ownerUsername, Long drugId, String drugName,
                                  String doseDesc, String frequencyDesc, LocalDate startDate,
                                  LocalDate endDate, String medicationStatus, String note,
                                  LocalDateTime createdAt, int reactionCount,
                                  String highestSeverity, LocalDateTime latestReactionAt,
                                  String latestSymptom) {
}
