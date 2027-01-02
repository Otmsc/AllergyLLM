package com.allergyllm.platform.knowledge.dto;

import com.allergyllm.platform.knowledge.Drug;

import java.time.LocalDateTime;

/** 拍照识药结果（DEC-104）：只给候选药品与识别依据，不做任何风险结论。 */
public record DrugRecognizeView(
        Long jobId,
        String status,
        String provider,
        String ocrText,
        String warning,
        int candidateCount,
        java.util.List<Candidate> candidates) {

    public record Candidate(Long drugId, String genericName, String brandName, String fullName,
                            String manufacturer, String strength, String dosageForm,
                            String imageUrl, String approvalNo, String regionCode, int score,
                            String hitTerm) {

        public static Candidate from(Drug drug, int score, String hitTerm) {
            return new Candidate(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                    drug.getFullName(), drug.getManufacturer(), drug.getStrength(), drug.getDosageForm(),
                    drug.getImageUrl(), drug.getApprovalNo(), drug.getRegionCode(), score, hitTerm);
        }
    }

    /** DEC-107：历史识别记录（只返回有候选药品的作业，供识药页回看与还原）。 */
    public record HistoryItem(Long jobId, String status, String provider, LocalDateTime createdAt,
                              Long chosenDrugId, String chosenDrugName, int candidateCount,
                              java.util.List<Candidate> candidates) {
    }
}
