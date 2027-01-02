package com.allergyllm.platform.admin.dto;

import com.allergyllm.platform.allergen.Allergen;

import java.util.List;

public record AdminAllergenView(Long allergenId, String standardName, String categoryCode,
                                String description, String riskNote, Integer recordStatus,
                                List<String> aliases) {

    public static AdminAllergenView from(Allergen allergen, List<String> aliases) {
        return new AdminAllergenView(allergen.getAllergenId(), allergen.getStandardName(),
                allergen.getCategoryCode(), allergen.getDescription(), allergen.getRiskNote(),
                allergen.getRecordStatus(), aliases == null ? List.of() : aliases);
    }
}
