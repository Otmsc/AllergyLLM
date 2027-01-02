package com.allergyllm.platform.admin.dto;

import java.time.LocalDateTime;

public record SourceLinkView(Long linkId, Long sourceId, String sourceName, String sourceType,
                             String sourceItemRef, Integer isPrimary, String verifiedStatus,
                             Long verifiedBy, LocalDateTime verifiedAt) {
}
