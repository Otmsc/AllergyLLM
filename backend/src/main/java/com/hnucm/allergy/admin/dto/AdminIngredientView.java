package com.hnucm.allergy.admin.dto;

import com.hnucm.allergy.knowledge.Ingredient;

import java.time.LocalDateTime;

public record AdminIngredientView(Long ingredientId, String standardName, String englishName,
                                  String ingredientType, String description, Integer recordStatus,
                                  long allergenRuleCount, LocalDateTime updatedAt) {

    public static AdminIngredientView of(Ingredient ingredient, long allergenRuleCount) {
        return new AdminIngredientView(ingredient.getIngredientId(), ingredient.getStandardName(),
                ingredient.getEnglishName(), ingredient.getIngredientType(), ingredient.getDescription(),
                ingredient.getRecordStatus(), allergenRuleCount, ingredient.getUpdatedAt());
    }
}
