package com.allergyllm.platform.admin.dto;

import com.allergyllm.platform.knowledge.Ingredient;

import java.time.LocalDateTime;
import java.util.List;

public record AdminIngredientView(Long ingredientId, String standardName, String englishName,
                                  String ingredientType, String description, Integer recordStatus,
                                  long allergenRuleCount, LocalDateTime updatedAt, List<String> aliases) {

    public static AdminIngredientView of(Ingredient ingredient, long allergenRuleCount, List<String> aliases) {
        return new AdminIngredientView(ingredient.getIngredientId(), ingredient.getStandardName(),
                ingredient.getEnglishName(), ingredient.getIngredientType(), ingredient.getDescription(),
                ingredient.getRecordStatus(), allergenRuleCount, ingredient.getUpdatedAt(),
                aliases == null ? List.of() : aliases);
    }
}
