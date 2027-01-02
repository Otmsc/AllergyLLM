package com.allergyllm.platform.admin.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.allergyllm.platform.knowledge.Drug;

import java.time.LocalDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record AdminDrugView(Long drugId, String genericName, String brandName, String fullName,
                            String englishName, String manufacturer, String approvalNo,
                            String dosageForm, String strength, String imageUrl,
                            String usageDosage, String indications, String contraindications,
                            String adverseReactions, String storage, String regionCode,
                            String labelVersion, Integer drugStatus, long ingredientCount,
                            LocalDateTime updatedAt, List<String> aliases) {

    public static AdminDrugView of(Drug drug, long ingredientCount, List<String> aliases) {
        return new AdminDrugView(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                drug.getFullName(), drug.getEnglishName(), drug.getManufacturer(), drug.getApprovalNo(),
                drug.getDosageForm(), drug.getStrength(), drug.getImageUrl(), drug.getUsageDosage(),
                drug.getIndications(), drug.getContraindications(), drug.getAdverseReactions(),
                drug.getStorage(), drug.getRegionCode(), drug.getLabelVersion(), drug.getDrugStatus(),
                ingredientCount, drug.getUpdatedAt(), aliases == null ? List.of() : aliases);
    }
}
