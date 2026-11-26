package com.hnucm.allergy.knowledge.dto;

import com.hnucm.allergy.knowledge.Drug;

import java.util.List;

public record DrugDetailView(Long drugId, String genericName, String brandName, String manufacturer,
                             String approvalNo, String dosageForm, String strength, String regionCode,
                             String labelVersion, List<IngredientItemView> ingredients,
                             List<SourceItemView> sources) {

    public static DrugDetailView from(Drug drug, List<IngredientItemView> ingredients,
                                      List<SourceItemView> sources) {
        return new DrugDetailView(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                drug.getManufacturer(), drug.getApprovalNo(), drug.getDosageForm(), drug.getStrength(),
                drug.getRegionCode(), drug.getLabelVersion(), ingredients, sources);
    }
}
