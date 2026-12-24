package com.hnucm.allergy.admin.dto;

public record ExternalImportResult(Long drugId, boolean created, Integer drugStatus,
                                   int ingredientCount, Long sourceId, boolean sourceLinkCreated) {
}
