package com.hnucm.allergy.admin.dto;

import com.hnucm.allergy.knowledge.Drug;

import java.time.LocalDateTime;

public record AdminDrugView(Long drugId, String genericName, String brandName, String fullName,
                            String englishName, String manufacturer, String approvalNo,
                            String dosageForm, String strength, String imageUrl,
                            String usageDosage, String indications, String contraindications,
                            String adverseReactions, String storage, String regionCode,
                            String labelVersion, Integer drugStatus, long ingredientCount,
                            LocalDateTime updatedAt) {

    public static AdminDrugView of(Drug drug, long ingredientCount) {
        return new AdminDrugView(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                drug.getFullName(), drug.getEnglishName(), drug.getManufacturer(), drug.getApprovalNo(),
                drug.getDosageForm(), drug.getStrength(), drug.getImageUrl(), drug.getUsageDosage(),
                drug.getIndications(), drug.getContraindications(), drug.getAdverseReactions(),
                drug.getStorage(), drug.getRegionCode(), drug.getLabelVersion(), drug.getDrugStatus(),
                ingredientCount, drug.getUpdatedAt());
    }
}
