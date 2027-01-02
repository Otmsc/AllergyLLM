package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.allergen.Allergen;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.knowledge.Ingredient;
import com.allergyllm.platform.rag.RagProperties;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.rag.support.TextNormalizer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 问题理解与查询改写：清理口语噪声、识别实体、补充规范名/别名与领域同义词。
 * 改写只影响召回，不作为证据，也不会改变规则引擎结论。
 */
@Component
public class QueryUnderstandingService {

    private static final Pattern LEADING_NOISE = Pattern.compile(
            "^(请问一下|请问|我想问一下|我想问|帮我查一下|帮我看看|帮我查|查一下|了解一下|想问一下)[，,：:\\s]*",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAILING_PARTICLE = Pattern.compile("[吗呢啊呀吧哈]+[？?。！!]*$");
    private static final Map<String, String> DOMAIN_EXPANSIONS = domainExpansions();

    private final EntityRecognizer entityRecognizer;
    private final KnowledgeDictionary dictionary;
    private final RagProperties properties;

    public QueryUnderstandingService(EntityRecognizer entityRecognizer, KnowledgeDictionary dictionary,
                                     RagProperties properties) {
        this.entityRecognizer = entityRecognizer;
        this.dictionary = dictionary;
        this.properties = properties;
    }

    public QueryUnderstanding understand(String rawQuery) {
        String normalized = TextNormalizer.normalize(rawQuery);
        if (normalized.isEmpty()) {
            throw new BizException(ErrorCode.VALIDATION, "请输入检索问题");
        }
        if (normalized.length() > properties.getMaxQueryLength()) {
            throw new BizException(ErrorCode.VALIDATION,
                    "问题长度不能超过 " + properties.getMaxQueryLength() + " 个字符");
        }
        String cleaned = LEADING_NOISE.matcher(normalized).replaceFirst("");
        cleaned = TRAILING_PARTICLE.matcher(cleaned).replaceFirst("").trim();
        if (cleaned.isEmpty()) {
            cleaned = normalized;
        }

        List<RagViews.EntityItem> entities = entityRecognizer.recognize(cleaned);
        Set<String> expansions = new LinkedHashSet<>();
        String compact = TextNormalizer.matchKey(cleaned);
        for (Map.Entry<String, String> entry : DOMAIN_EXPANSIONS.entrySet()) {
            if (compact.contains(TextNormalizer.matchKey(entry.getKey()))) {
                for (String value : entry.getValue().split("\\s+")) {
                    if (!value.isBlank() && !compact.contains(TextNormalizer.matchKey(value))) {
                        expansions.add(value);
                    }
                }
            }
        }
        for (RagViews.EntityItem entity : entities) {
            addCanonicalExpansions(entity, expansions, compact);
        }

        String rewritten = cleaned;
        if (!expansions.isEmpty()) {
            rewritten = cleaned + " " + String.join(" ", expansions);
            // 对扩展后的规范名再做一次实体识别，使“退烧药→布洛芬”等召回也受精确实体约束
            entities = mergeEntities(entities, entityRecognizer.recognize(rewritten));
        }
        if (rewritten.length() > properties.getMaxQueryLength() * 2L) {
            rewritten = rewritten.substring(0, properties.getMaxQueryLength() * 2);
        }
        return new QueryUnderstanding(rawQuery == null ? "" : rawQuery.trim(), cleaned,
                rewritten, entities, List.copyOf(expansions));
    }

    private List<RagViews.EntityItem> mergeEntities(List<RagViews.EntityItem> original,
                                                    List<RagViews.EntityItem> expanded) {
        Map<String, RagViews.EntityItem> merged = new LinkedHashMap<>();
        for (RagViews.EntityItem entity : original) {
            merged.put(entity.type() + ":" + entity.id(), entity);
        }
        for (RagViews.EntityItem entity : expanded) {
            merged.merge(entity.type() + ":" + entity.id(), entity,
                    (left, right) -> right.confidence() > left.confidence() ? right : left);
        }
        return List.copyOf(merged.values());
    }

    private void addCanonicalExpansions(RagViews.EntityItem entity, Set<String> expansions, String compact) {
        String name = null;
        String extra = null;
        if ("DRUG".equals(entity.type())) {
            Drug drug = dictionary.drug(entity.id());
            if (drug != null) {
                name = drug.getGenericName();
                extra = drug.getBrandName();
            }
        } else if ("INGREDIENT".equals(entity.type())) {
            Ingredient ingredient = dictionary.ingredient(entity.id());
            if (ingredient != null) {
                name = ingredient.getStandardName();
                extra = ingredient.getEnglishName();
            }
        } else if ("ALLERGEN".equals(entity.type())) {
            Allergen allergen = dictionary.allergen(entity.id());
            if (allergen != null) {
                name = allergen.getStandardName();
            }
        }
        for (String value : new String[]{name, extra}) {
            if (value != null && !value.isBlank() && !compact.contains(TextNormalizer.matchKey(value))) {
                expansions.add(value);
            }
        }
    }

    private static Map<String, String> domainExpansions() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("消炎药", "抗生素 抗菌药物");
        map.put("退烧药", "解热镇痛 退热 布洛芬 对乙酰氨基酚");
        map.put("拉肚子", "腹泻 蒙脱石");
        map.put("胃不舒服", "胃 抑酸 胃黏膜 多潘立酮 铝碳酸镁");
        map.put("头孢", "头孢菌素类 头孢克肟 头孢拉定 头孢氨苄");
        map.put("青霉素", "青霉素类 阿莫西林");
        map.put("β-内酰胺", "青霉素类 头孢菌素类 交叉反应");
        map.put("β内酰胺", "青霉素类 头孢菌素类 交叉反应");
        map.put("交叉过敏", "交叉反应");
        map.put("喝酒", "酒精 乙醇 禁忌");
        return Map.copyOf(map);
    }

    public record QueryUnderstanding(String original, String cleaned, String rewritten,
                                     List<RagViews.EntityItem> entities, List<String> expansions) {
    }
}
