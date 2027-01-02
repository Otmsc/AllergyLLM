package com.allergyllm.platform.rag.document;

import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.query.EntityRecognizer;
import com.allergyllm.platform.rag.query.KnowledgeDictionary;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class DocumentMetadataExtractor {

    private static final Set<String> DOC_TYPES = Set.of(
            "DRUG_LABEL", "PHARMACOPOEIA", "GUIDELINE", "DATABASE_ENTRY", "OTHER");

    private final EntityRecognizer entityRecognizer;
    private final KnowledgeDictionary dictionary;

    public DocumentMetadataExtractor(EntityRecognizer entityRecognizer, KnowledgeDictionary dictionary) {
        this.entityRecognizer = entityRecognizer;
        this.dictionary = dictionary;
    }

    public ExtractResult extract(String providedTitle, String providedDocType, String text,
                                 String fileName, Long applicableDrugId, String applicableDrugNames) {
        String title = resolveTitle(providedTitle, text, fileName);
        String docType = resolveDocType(providedDocType, title + " " + fileName);
        Set<String> drugNames = new LinkedHashSet<>();
        Long drugId = applicableDrugId;

        if (drugId != null) {
            Drug drug = dictionary.drug(drugId);
            if (drug != null) {
                addName(drugNames, drug.getGenericName());
                addName(drugNames, drug.getBrandName());
            }
        }
        if (applicableDrugNames != null && !applicableDrugNames.isBlank()) {
            for (String name : applicableDrugNames.split("[、,，/]")) {
                addName(drugNames, name);
            }
        }
        if (drugNames.isEmpty()) {
            String sample = text.length() > 5000 ? text.substring(0, 5000) : text;
            List<RagViews.EntityItem> entities = entityRecognizer.recognize(sample);
            for (RagViews.EntityItem entity : entities) {
                if ("DRUG".equals(entity.type())) {
                    addName(drugNames, entity.name());
                    if (drugId == null && drugNames.size() == 1) {
                        drugId = entity.id();
                    } else if (drugNames.size() > 1) {
                        drugId = null;
                    }
                }
            }
        }
        String names = drugNames.isEmpty() ? null : String.join("、", drugNames);
        return new ExtractResult(title, docType, drugId, names);
    }

    private String resolveTitle(String providedTitle, String text, String fileName) {
        if (providedTitle != null && !providedTitle.isBlank()) {
            return truncate(providedTitle.trim(), 200);
        }
        for (String line : text.split("\\n")) {
            String value = line.replaceFirst("^#+\\s*", "").trim();
            if (value.length() >= 4) {
                return truncate(value, 200);
            }
        }
        String base = fileName == null ? "未命名文档" : fileName.replaceAll("\\.[^.]+$", "");
        return truncate(base.isBlank() ? "未命名文档" : base, 200);
    }

    private String resolveDocType(String providedDocType, String context) {
        if (providedDocType != null && !providedDocType.isBlank()) {
            String value = providedDocType.trim().toUpperCase(Locale.ROOT);
            if (DOC_TYPES.contains(value)) {
                return value;
            }
        }
        String text = context == null ? "" : context;
        if (text.contains("药典")) {
            return "PHARMACOPOEIA";
        }
        if (text.contains("指南") || text.contains("共识") || text.contains("guideline")) {
            return "GUIDELINE";
        }
        if (text.contains("说明书") || text.contains("label")) {
            return "DRUG_LABEL";
        }
        if (text.contains("数据库") || text.contains("database")) {
            return "DATABASE_ENTRY";
        }
        return "OTHER";
    }

    private void addName(Set<String> names, String name) {
        if (name != null && !name.isBlank()) {
            names.add(name.trim());
        }
    }

    private String truncate(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    public record ExtractResult(String title, String docType, Long applicableDrugId,
                                String applicableDrugNames) {
    }
}
