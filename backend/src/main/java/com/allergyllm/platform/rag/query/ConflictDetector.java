package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.rag.dto.RagViews;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 粗粒度矛盾证据提示：只提示“不同已审核文档对同一药品+同一过敏原给出相反结论”，
 * 不自动判定谁对谁错，最终仍需人工核对原始说明书。
 * 没有明确过敏原上下文时不做矛盾判断，避免把“禁忌”与“用法”等不同章节误判为冲突。
 */
@Component
public class ConflictDetector {

    private static final List<String> NEGATIVE = List.of(
            "禁用", "禁止", "不宜", "避免使用", "不推荐", "慎用", "不建议");
    private static final List<String> POSITIVE = List.of(
            "可以使用", "可以服用", "可以合用", "可用", "安全", "无交叉过敏", "未见交叉过敏");
    private static final Pattern SENTENCE = Pattern.compile("(?<=[。！？!?；;\\n])");

    public Result detect(List<RagViews.DocumentHit> documents, List<RagViews.EntityItem> entities) {
        if (documents == null || documents.size() < 2) {
            return new Result(false, List.of());
        }
        Set<String> drugs = new LinkedHashSet<>();
        Set<String> allergens = new LinkedHashSet<>();
        for (RagViews.EntityItem entity : entities) {
            if ("DRUG".equals(entity.type())) {
                drugs.add(entity.name());
            } else if ("ALLERGEN".equals(entity.type())) {
                allergens.add(entity.name());
            }
        }
        if (allergens.isEmpty()) {
            return new Result(false, List.of());
        }

        List<Polarity> polarities = new ArrayList<>();
        for (RagViews.DocumentHit document : documents) {
            String text = (document.title() == null ? "" : document.title()) + " "
                    + (document.snippet() == null ? "" : document.snippet());
            boolean hasNegative = false;
            boolean hasPositive = false;
            for (String sentence : SENTENCE.split(text)) {
                String value = sentence.trim();
                if (value.isEmpty() || (drugs.isEmpty() && allergens.isEmpty())) {
                    continue;
                }
                if (!drugs.isEmpty() && drugs.stream().noneMatch(value::contains)) {
                    continue;
                }
                if (allergens.stream().noneMatch(name -> containsAllergen(value, name))) {
                    continue;
                }
                boolean negative = NEGATIVE.stream().anyMatch(value::contains);
                boolean positive = POSITIVE.stream().anyMatch(value::contains);
                if (negative != positive) {
                    hasNegative = hasNegative || negative;
                    hasPositive = hasPositive || positive;
                }
            }
            if (hasNegative ^ hasPositive) {
                polarities.add(new Polarity(document, hasNegative, hasPositive));
            }
        }
        boolean hasNegative = polarities.stream().anyMatch(Polarity::negative);
        boolean hasPositive = polarities.stream().anyMatch(Polarity::positive);
        if (!hasNegative || !hasPositive) {
            return new Result(false, List.of());
        }
        List<String> notes = new ArrayList<>();
        RagViews.DocumentHit negativeDoc = polarities.stream()
                .filter(Polarity::negative).map(Polarity::document).findFirst().orElse(null);
        RagViews.DocumentHit positiveDoc = polarities.stream()
                .filter(Polarity::positive).map(Polarity::document).findFirst().orElse(null);
        String negativeTitle = negativeDoc == null ? "文档A" : negativeDoc.title();
        String positiveTitle = positiveDoc == null ? "文档B" : positiveDoc.title();
        notes.add("《" + negativeTitle + "》出现禁用/不宜等否定表述，而《" + positiveTitle
                + "》出现可用/安全等肯定表述，证据相互矛盾，请人工核对原始资料。");
        // 权威分级与时效只用于帮人工排序核对顺序，不构成对错裁决。
        if (negativeDoc != null) {
            notes.add(sourceProfile(negativeDoc));
        }
        if (positiveDoc != null && positiveDoc != negativeDoc) {
            notes.add(sourceProfile(positiveDoc));
        }
        String versionNote = multiVersionNote(documents);
        if (versionNote != null) {
            notes.add(versionNote);
        }
        return new Result(true, List.copyOf(notes));
    }

    private String sourceProfile(RagViews.DocumentHit document) {
        return "《" + document.title() + "》来源分级：" + authorityLabel(document.sourceType())
                + "；发布日期 " + dateLabel(document.publishDate())
                + "；修订日期 " + dateLabel(document.revisionDate())
                + "；版本 " + (document.version() == null || document.version().isBlank()
                        ? "未标注" : document.version()) + "。";
    }

    private String authorityLabel(String sourceType) {
        if (sourceType == null) {
            return "未标注";
        }
        return switch (sourceType) {
            case "REGULATORY_LABEL" -> "监管来源（药监核准说明书，核对优先级最高）";
            case "OFFICIAL_DATABASE" -> "官方数据库";
            case "PUBLIC_DATABASE" -> "公开资料";
            case "MANUAL_REVIEW" -> "人工整理资料";
            default -> "其他来源";
        };
    }

    private String dateLabel(java.time.LocalDate date) {
        return date == null ? "未标注" : date.toString();
    }

    /** 同一药品出现多个说明书版本时提示按修订日期核对；仅在已判定冲突时追加。 */
    private String multiVersionNote(List<RagViews.DocumentHit> documents) {
        Map<Long, Set<String>> versionsByDrug = new LinkedHashMap<>();
        Map<Long, String> drugNames = new LinkedHashMap<>();
        for (RagViews.DocumentHit document : documents) {
            if (!"DRUG_LABEL".equals(document.docType()) || document.applicableDrugId() == null
                    || document.version() == null || document.version().isBlank()) {
                continue;
            }
            versionsByDrug.computeIfAbsent(document.applicableDrugId(), key -> new LinkedHashSet<>())
                    .add(document.version());
            drugNames.putIfAbsent(document.applicableDrugId(),
                    document.applicableDrugNames() == null ? "药品#" + document.applicableDrugId()
                            : document.applicableDrugNames());
        }
        for (Map.Entry<Long, Set<String>> entry : versionsByDrug.entrySet()) {
            if (entry.getValue().size() >= 2) {
                return "同一药品（" + drugNames.get(entry.getKey()) + "）命中多个说明书版本（"
                        + String.join("、", entry.getValue())
                        + "），差异可能来自版本更新，请优先核对修订日期较新的版本；本提示不构成裁决。";
            }
        }
        return null;
    }

    private boolean containsAllergen(String text, String allergen) {
        if (allergen == null || allergen.length() < 2) {
            return false;
        }
        if (text.contains(allergen)) {
            return true;
        }
        return allergen.endsWith("类") && allergen.length() > 3
                && text.contains(allergen.substring(0, allergen.length() - 1));
    }

    private record Polarity(RagViews.DocumentHit document, boolean negative, boolean positive) {
    }

    public record Result(boolean detected, List<String> notes) {
    }
}
