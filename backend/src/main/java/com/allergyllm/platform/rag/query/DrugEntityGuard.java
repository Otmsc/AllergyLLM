package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.support.TextNormalizer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 库外药名守卫（DEC-061 / B2，BUG-045 根治）。
 *
 * <p>语义向量与 BM25 子串都会把"库外药名"（如司美格鲁肽、帕博利珠单抗）误召回到无关说明书，
 * 仅靠相似度阈值无法干净切分。本守卫用保守的词缀启发识别"药名形态实体"：
 * 当问题含药名词缀、却没有任何已识别的药品实体，且候选药名在知识词典与命中文档正文中均不存在时，
 * 判定为库外药名，提示证据不足。科普问句（无药名词缀）与库内药名（已被词典识别）不受影响，
 * 避免重蹈 DEC-037 误伤。守卫只影响"证据不足"判定，不生成任何医学结论，规则引擎权威不变。
 */
@Component
public class DrugEntityGuard {

    /** 常见药品通用名词缀（化学药/生物药），用于识别"药名形态"而非具体词典词条。 */
    private static final List<String> DRUG_SUFFIXES = List.of(
            "替尼", "单抗", "格鲁肽", "鲁肽", "西林", "沙星", "洛韦", "沙韦", "他汀",
            "普利", "沙坦", "地平", "拉唑", "昔布", "瑞洛", "曲普坦", "司特", "列汀",
            "格列酮", "泊利", "妥昔", "康唑", "硝唑", "环素", "霉素", "卡因", "洛尔");

    private static final Pattern CANDIDATE_PATTERN = Pattern.compile(
            "[\\u4e00-\\u9fa5]{2,6}(?:" + String.join("|", DRUG_SUFFIXES) + ")");

    private final KnowledgeDictionary dictionary;

    public DrugEntityGuard(KnowledgeDictionary dictionary) {
        this.dictionary = dictionary;
    }

    /**
     * @param cleanedQuery 清洗后的问题
     * @param entities     已识别实体（药品/成分/过敏原）
     * @param documents    本次命中的已审核文档
     * @return true 表示问题指向库外药名且无任何可引用证据，应判证据不足
     */
    public boolean isOutOfKnowledgeDrug(String cleanedQuery, List<RagViews.EntityItem> entities,
                                        List<RagViews.DocumentHit> documents) {
        // 库内药名已被词典识别 -> 有证据，放行（保守：只要有一个已知药品就不强制拒答）
        for (RagViews.EntityItem entity : entities) {
            if ("DRUG".equals(entity.type())) {
                return false;
            }
        }
        List<String> candidates = extractCandidates(cleanedQuery);
        if (candidates.isEmpty()) {
            return false;
        }
        String docText = documentText(documents);
        for (String candidate : candidates) {
            String key = TextNormalizer.matchKey(candidate);
            if (key.length() < 3) {
                continue;
            }
            // 候选药名若出现在词典或命中文档正文，说明有可引用证据，放行
            if (dictionaryContains(key) || docText.contains(key)) {
                return false;
            }
        }
        return true;
    }

    private List<String> extractCandidates(String cleanedQuery) {
        String compact = TextNormalizer.matchKey(cleanedQuery);
        if (compact.isEmpty()) {
            return List.of();
        }
        List<String> candidates = new ArrayList<>();
        Matcher matcher = CANDIDATE_PATTERN.matcher(compact);
        while (matcher.find()) {
            candidates.add(matcher.group());
        }
        return candidates;
    }

    private boolean dictionaryContains(String key) {
        for (KnowledgeDictionary.DictTerm term : dictionary.terms()) {
            String termKey = term.matchKey();
            if (termKey.length() >= 3 && (termKey.contains(key) || key.contains(termKey))) {
                return true;
            }
        }
        return false;
    }

    private String documentText(List<RagViews.DocumentHit> documents) {
        StringBuilder builder = new StringBuilder();
        for (RagViews.DocumentHit document : documents) {
            builder.append(document.title()).append(' ')
                    .append(document.applicableDrugNames() == null ? "" : document.applicableDrugNames())
                    .append(' ')
                    .append(document.snippet() == null ? "" : document.snippet()).append(' ');
        }
        return TextNormalizer.matchKey(builder.toString());
    }
}
