package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.support.TextNormalizer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 基于药品/成分/过敏原标准名与别名的词典匹配。精确名称优先于别名，长名称优先于短名称；
 * 不进行模型推测，未收录的名称不会被“猜”成某个实体。
 */
@Component
public class EntityRecognizer {

    private static final List<String> FORM_SUFFIXES = List.of(
            "缓释胶囊", "肠溶胶囊", "缓释片", "肠溶片", "分散片", "口崩片", "咀嚼片", "胶囊", "片",
            "颗粒", "口服溶液", "混悬液", "注射液", "软膏", "乳膏", "滴眼液", "糖浆", "散", "丸", "栓");

    private static final Map<String, Integer> TYPE_ORDER = Map.of(
            "DRUG", 0, "INGREDIENT", 1, "ALLERGEN", 2, "CATEGORY", 3);

    private final KnowledgeDictionary dictionary;

    public EntityRecognizer(KnowledgeDictionary dictionary) {
        this.dictionary = dictionary;
    }

    public List<RagViews.EntityItem> recognize(String query) {
        String compact = TextNormalizer.matchKey(query);
        if (compact.isEmpty()) {
            return List.of();
        }
        List<Candidate> candidates = new ArrayList<>();
        Map<String, List<Span>> spansByType = new HashMap<>();
        Set<String> canonicalKeys = new HashSet<>();

        for (KnowledgeDictionary.DictTerm term : dictionary.terms()) {
            int position = compact.indexOf(term.matchKey());
            int matchedLength = term.matchKey().length();
            boolean suffixMatch = false;
            if (position < 0 && "ALLERGEN".equals(term.type())
                    && term.name().endsWith("类") && term.matchKey().length() > 3) {
                String shortened = term.matchKey().substring(0, term.matchKey().length() - 1);
                position = compact.indexOf(shortened);
                matchedLength = shortened.length();
                suffixMatch = true;
            }
            if (position < 0) {
                continue;
            }
            addCandidate(candidates, spansByType, canonicalKeys, term, position,
                    position + matchedLength, suffixMatch ? 0.90 : term.confidence(),
                    suffixMatch ? "SUFFIX_NAME" : term.kind());
        }

        // 剂型后缀剥离：用户只输入“阿莫西林”也能匹配“阿莫西林胶囊”
        for (Drug drug : dictionaryDrugs()) {
            String core = coreName(drug.getGenericName());
            String coreKey = TextNormalizer.matchKey(core);
            if (coreKey.length() < 3 || coreKey.equals(TextNormalizer.matchKey(drug.getGenericName()))) {
                continue;
            }
            int position = compact.indexOf(coreKey);
            if (position < 0) {
                continue;
            }
            KnowledgeDictionary.DictTerm term = new KnowledgeDictionary.DictTerm("DRUG", drug.getDrugId(),
                    core, drug.getGenericName(), coreKey, "CORE_NAME", 0.90);
            addCandidate(candidates, spansByType, canonicalKeys, term, position,
                    position + coreKey.length(), 0.90, "CORE_NAME");
        }

        Map<String, Candidate> best = new LinkedHashMap<>();
        for (Candidate candidate : candidates) {
            String key = candidate.type() + ":" + TextNormalizer.matchKey(candidate.canonicalName());
            Candidate existing = best.get(key);
            if (existing == null || candidate.confidence() > existing.confidence()) {
                best.put(key, candidate);
            }
        }
        return best.values().stream()
                .sorted(Comparator
                        .comparingInt((Candidate c) -> TYPE_ORDER.getOrDefault(c.type(), 9))
                        .thenComparing(Comparator.comparingDouble(Candidate::confidence).reversed())
                        .thenComparing(Comparator.comparingInt(
                                (Candidate c) -> c.name().length()).reversed()))
                .limit(20)
                .map(c -> new RagViews.EntityItem(c.type(), c.id(), c.name(), c.matchedBy(), c.confidence()))
                .toList();
    }

    private List<Drug> dictionaryDrugs() {
        // 词典只暴露查询接口；这里从词条反推药品会丢失剂型信息，因此直接遍历词条中的药品 id。
        Set<Long> ids = new HashSet<>();
        for (KnowledgeDictionary.DictTerm term : dictionary.terms()) {
            if ("DRUG".equals(term.type())) {
                ids.add(term.id());
            }
        }
        List<Drug> drugs = new ArrayList<>();
        for (Long id : ids) {
            Drug drug = dictionary.drug(id);
            if (drug != null) {
                drugs.add(drug);
            }
        }
        return drugs;
    }

    private void addCandidate(List<Candidate> candidates, Map<String, List<Span>> spansByType,
                              Set<String> canonicalKeys, KnowledgeDictionary.DictTerm term,
                              int start, int end, double confidence, String matchedBy) {
        if (spansByType.getOrDefault(term.type(), List.of()).stream()
                .anyMatch(span -> span.overlaps(start, end))) {
            return;
        }
        String canonicalKey = term.type() + ":" + TextNormalizer.matchKey(term.canonicalName());
        if (!canonicalKeys.add(canonicalKey)) {
            return;
        }
        spansByType.computeIfAbsent(term.type(), key -> new ArrayList<>()).add(new Span(start, end));
        candidates.add(new Candidate(term.type(), term.id(), term.name(), term.canonicalName(),
                matchedBy, confidence));
    }

    private String coreName(String genericName) {
        if (genericName == null) {
            return null;
        }
        for (String suffix : FORM_SUFFIXES) {
            if (genericName.endsWith(suffix) && genericName.length() - suffix.length() >= 3) {
                return genericName.substring(0, genericName.length() - suffix.length());
            }
        }
        return genericName;
    }

    private record Span(int start, int end) {
        boolean overlaps(int otherStart, int otherEnd) {
            return start < otherEnd && otherStart < end;
        }
    }

    private record Candidate(String type, Long id, String name, String canonicalName,
                             String matchedBy, double confidence) {
    }
}
