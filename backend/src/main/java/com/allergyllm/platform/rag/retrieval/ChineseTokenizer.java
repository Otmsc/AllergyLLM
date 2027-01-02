package com.allergyllm.platform.rag.retrieval;

import com.allergyllm.platform.rag.support.TextNormalizer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 中文药学文本分词：汉字二元组 + 完整短语 + ASCII 词，避免引入额外分词服务。
 * 二元组对药品名、成分名和错别字更稳健；完整短语用于药名精确命中。
 */
@Component
public class ChineseTokenizer {

    private static final Pattern TOKEN_PATTERN =
            Pattern.compile("[\\p{IsHan}]+|[a-z0-9]+(?:[._-][a-z0-9]+)*");

    public List<String> tokenize(String text) {
        String normalized = TextNormalizer.normalize(text).toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return List.of();
        }
        Set<String> tokens = new LinkedHashSet<>();
        Matcher matcher = TOKEN_PATTERN.matcher(normalized);
        while (matcher.find()) {
            String run = matcher.group();
            if (isHanRun(run)) {
                addHanTokens(run, tokens);
            } else if (run.length() >= 2) {
                tokens.add(run);
            }
        }
        return new ArrayList<>(tokens);
    }

    private boolean isHanRun(String value) {
        return Character.UnicodeScript.of(value.codePointAt(0)) == Character.UnicodeScript.HAN;
    }

    private void addHanTokens(String run, Set<String> tokens) {
        int length = run.length();
        if (length == 1) {
            tokens.add(run);
            return;
        }
        for (int i = 0; i + 1 < length; i++) {
            tokens.add(run.substring(i, i + 2));
        }
        // 药名、成分名通常不超过 10 个汉字，保留完整短语提高精确匹配权重
        if (length <= 10) {
            tokens.add(run);
        }
    }
}
