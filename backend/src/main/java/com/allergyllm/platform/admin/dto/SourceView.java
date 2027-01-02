package com.allergyllm.platform.admin.dto;

import com.allergyllm.platform.knowledge.KnowledgeSource;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record SourceView(Long sourceId, String sourceName, String sourceType, String publisher,
                         String sourceUrl, String documentTitle, String documentNo,
                         LocalDate publishedDate, LocalDate revisionDate, LocalDateTime retrievedAt,
                         String licenseNote, Long createdBy, Integer sourceStatus,
                         LocalDateTime createdAt, LocalDateTime updatedAt) {

    public static SourceView from(KnowledgeSource source) {
        return new SourceView(source.getSourceId(), source.getSourceName(), source.getSourceType(),
                source.getPublisher(), source.getSourceUrl(), source.getDocumentTitle(),
                source.getDocumentNo(), source.getPublishedDate(), source.getRevisionDate(),
                source.getRetrievedAt(), source.getLicenseNote(), source.getCreatedBy(),
                source.getSourceStatus(), source.getCreatedAt(), source.getUpdatedAt());
    }
}
