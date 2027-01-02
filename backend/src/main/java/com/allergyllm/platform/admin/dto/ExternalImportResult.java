package com.allergyllm.platform.admin.dto;

public record ExternalImportResult(Long drugId, boolean created, Integer drugStatus,
                                   int ingredientCount, Long sourceId, boolean sourceLinkCreated) {
}
