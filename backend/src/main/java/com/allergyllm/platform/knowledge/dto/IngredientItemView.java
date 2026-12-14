package com.hnucm.allergy.knowledge.dto;

public record IngredientItemView(Long ingredientId, String name, String englishName, String ingredientType,
                                 String role, String contentDesc) {
}
