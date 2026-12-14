package com.hnucm.allergy.admin.dto;

import com.hnucm.allergy.allergen.Allergen;

public record AdminAllergenView(Long allergenId, String standardName, String categoryCode,
                                String description, String riskNote, Integer recordStatus) {

    public static AdminAllergenView from(Allergen allergen) {
        return new AdminAllergenView(allergen.getAllergenId(), allergen.getStandardName(),
                allergen.getCategoryCode(), allergen.getDescription(), allergen.getRiskNote(),
                allergen.getRecordStatus());
    }
}
