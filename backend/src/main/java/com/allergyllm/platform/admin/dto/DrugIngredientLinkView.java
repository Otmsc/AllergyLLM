package com.allergyllm.platform.admin.dto;

public record DrugIngredientLinkView(Long drugIngredientId, Long drugId, Long ingredientId,
                                     String standardName, String englishName, String ingredientType,
                                     String ingredientRole, String contentDesc, Integer sortNo) {
}
