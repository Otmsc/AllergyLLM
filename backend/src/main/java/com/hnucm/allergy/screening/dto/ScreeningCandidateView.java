package com.hnucm.allergy.screening.dto;

import com.hnucm.allergy.knowledge.Drug;

public record ScreeningCandidateView(Long drugId, String genericName, String brandName,
                                     String manufacturer, String strength) {

    public static ScreeningCandidateView from(Drug drug) {
        return new ScreeningCandidateView(drug.getDrugId(), drug.getGenericName(), drug.getBrandName(),
                drug.getManufacturer(), drug.getStrength());
    }
}
