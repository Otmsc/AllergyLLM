package com.hnucm.allergy.rag.query;

import com.hnucm.allergy.rag.dto.RagViews;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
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
                polarities.add(new Polarity(document.title(), hasNegative, hasPositive));
            }
        }
        boolean hasNegative = polarities.stream().anyMatch(Polarity::negative);
        boolean hasPositive = polarities.stream().anyMatch(Polarity::positive);
        if (!hasNegative || !hasPositive) {
            return new Result(false, List.of());
        }
        List<String> notes = new ArrayList<>();
        String negativeTitle = polarities.stream()
                .filter(Polarity::negative).map(Polarity::title).findFirst().orElse("文档A");
        String positiveTitle = polarities.stream()
                .filter(Polarity::positive).map(Polarity::title).findFirst().orElse("文档B");
        notes.add("《" + negativeTitle + "》出现禁用/不宜等否定表述，而《" + positiveTitle
                + "》出现可用/安全等肯定表述，证据相互矛盾，请人工核对原始资料。");
        return new Result(true, List.copyOf(notes));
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

    private record Polarity(String title, boolean negative, boolean positive) {
    }

    public record Result(boolean detected, List<String> notes) {
    }
}
