package com.allergyllm.platform.knowledge.dto;

public record IngredientItemView(Long ingredientId, String name, String englishName, String ingredientType,
                                 String role, String contentDesc) {
}
