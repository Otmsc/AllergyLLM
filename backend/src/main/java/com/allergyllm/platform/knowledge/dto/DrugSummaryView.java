package com.allergyllm.platform.knowledge.dto;

import com.allergyllm.platform.knowledge.Drug;

public record DrugSummaryView(Long drugId, String genericName, String brandName, String manufacturer,
                              String dosageForm, String strength, String imageUrl, String labelVersion) {

    public static DrugSummaryView from(Drug drug) {
        return new DrugSummaryView(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                drug.getManufacturer(), drug.getDosageForm(), drug.getStrength(), drug.getImageUrl(),
                drug.getLabelVersion());
    }
}
