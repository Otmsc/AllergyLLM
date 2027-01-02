package com.allergyllm.platform.screening.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ScreeningView(Long screeningId, Long profileId, String profileName, Long operatorUserId,
                            Long drugId, String inputDrugName, String drugName, String manufacturer,
                            String strength, String labelVersion, String matchStatus, String riskLevel,
                            Integer matchedCount, String resultSummary, LocalDateTime createdAt,
                            List<ScreeningDetailView> details, List<ScreeningCandidateView> candidates,
                            String operatorName, String operatorRole) {
}
