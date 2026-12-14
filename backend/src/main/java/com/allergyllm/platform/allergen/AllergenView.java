package com.hnucm.allergy.allergen;

public record AllergenView(Long allergenId, String standardName, String categoryCode, String description) {

    public static AllergenView from(Allergen allergen) {
        return new AllergenView(allergen.getAllergenId(), allergen.getStandardName(),
                allergen.getCategoryCode(), allergen.getDescription());
    }
}
