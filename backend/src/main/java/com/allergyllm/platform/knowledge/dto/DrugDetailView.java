package com.allergyllm.platform.knowledge.dto;

import com.allergyllm.platform.knowledge.Drug;

import java.util.List;

public record DrugDetailView(Long drugId, String genericName, String brandName, String fullName,
                             String englishName, String manufacturer, String approvalNo, String dosageForm,
                             String strength, String imageUrl, String usageDosage, String indications,
                             String contraindications, String adverseReactions, String storage,
                             String regionCode, String labelVersion, List<IngredientItemView> ingredients,
                             List<SourceItemView> sources) {

    public static DrugDetailView from(Drug drug, List<IngredientItemView> ingredients,
                                      List<SourceItemView> sources) {
        return new DrugDetailView(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                drug.getFullName(), drug.getEnglishName(), drug.getManufacturer(), drug.getApprovalNo(),
                drug.getDosageForm(), drug.getStrength(), drug.getImageUrl(), drug.getUsageDosage(),
                drug.getIndications(), drug.getContraindications(), drug.getAdverseReactions(),
                drug.getStorage(), drug.getRegionCode(), drug.getLabelVersion(), ingredients, sources);
    }
}
