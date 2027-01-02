package com.allergyllm.platform.knowledge.dto;

import java.time.LocalDate;

public record SourceItemView(Long sourceId, String sourceName, String sourceType, String publisher,
                             String documentTitle, String documentNo, LocalDate revisionDate,
                             Integer isPrimary, String verifiedStatus) {
}
