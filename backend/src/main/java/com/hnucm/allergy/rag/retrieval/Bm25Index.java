package com.hnucm.allergy.rag.retrieval;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 纯 Java BM25 索引，数据量在课程项目规模内（万级分段以下）足够。
 * k1=1.2、b=0.75 为通用默认值，可通过配置覆盖。
 */
public class Bm25Index {

    private final List<Document> documents = new ArrayList<>();
    private final Map<String, Integer> documentFrequency = new HashMap<>();
    private final double averageLength;
    private final double k1;
    private final double b;

    public Bm25Index(List<DocumentInput> inputs, double k1, double b) {
        this.k1 = k1;
        this.b = b;
        long totalLength = 0;
        for (DocumentInput input : inputs) {
            Map<String, Integer> frequencies = new HashMap<>();
            for (String token : input.tokens()) {
                if (token != null && !token.isBlank()) {
                    frequencies.merge(token, 1, Integer::sum);
                }
            }
            int length = frequencies.values().stream().mapToInt(Integer::intValue).sum();
            totalLength += length;
            documents.add(new Document(input.id(), frequencies, length));
            for (String token : frequencies.keySet()) {
                documentFrequency.merge(token, 1, Integer::sum);
            }
        }
        this.averageLength = documents.isEmpty() ? 0 : (double) totalLength / documents.size();
    }

    public int size() {
        return documents.size();
    }

    public Map<Long, Double> score(List<String> queryTokens) {
        Map<Long, Double> scores = new HashMap<>();
        if (documents.isEmpty() || averageLength <= 0 || queryTokens.isEmpty()) {
            return scores;
        }
        Set<String> unique = new HashSet<>(queryTokens);
        for (Document document : documents) {
            double score = 0;
            for (String token : unique) {
                Integer frequency = document.frequencies().get(token);
                if (frequency == null) {
                    continue;
                }
                int df = documentFrequency.getOrDefault(token, 0);
                double idf = Math.log(1 + (documents.size() - df + 0.5) / (df + 0.5));
                double tf = frequency;
                double denominator = tf + k1 * (1 - b + b * document.length() / averageLength);
                score += idf * tf * (k1 + 1) / denominator;
            }
            if (score > 0) {
                scores.put(document.id(), score);
            }
        }
        return scores;
    }

    public record DocumentInput(long id, List<String> tokens) {
    }

    private record Document(long id, Map<String, Integer> frequencies, int length) {
    }
}
