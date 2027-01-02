package com.allergyllm.platform.rag.retrieval;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class Bm25IndexTest {

    private final ChineseTokenizer tokenizer = new ChineseTokenizer();

    @Test
    void ranksDocumentWithQueryTermsHigher() {
        Bm25Index index = new Bm25Index(List.of(
                new Bm25Index.DocumentInput(1, tokenizer.tokenize("阿莫西林 青霉素 过敏 禁忌")),
                new Bm25Index.DocumentInput(2, tokenizer.tokenize("布洛芬 退热 不良反应")),
                new Bm25Index.DocumentInput(3, tokenizer.tokenize("阿莫西林 用法 用量"))), 1.2, 0.75);

        Map<Long, Double> scores = index.score(tokenizer.tokenize("阿莫西林 禁忌"));

        assertThat(scores).containsKey(1L).doesNotContainKey(2L);
        assertThat(scores.get(1L)).isGreaterThan(scores.getOrDefault(3L, 0.0));
    }

    @Test
    void rareTermGetsHigherIdf() {
        Bm25Index index = new Bm25Index(List.of(
                new Bm25Index.DocumentInput(1, List.of("阿莫西林", "过敏")),
                new Bm25Index.DocumentInput(2, List.of("阿莫西林", "退热")),
                new Bm25Index.DocumentInput(3, List.of("阿莫西林", "用法"))), 1.2, 0.75);

        Map<Long, Double> scores = index.score(List.of("阿莫西林", "过敏"));

        assertThat(scores.get(1L)).isGreaterThan(scores.get(2L));
    }

    @Test
    void emptyQueryReturnsEmptyScores() {
        Bm25Index index = new Bm25Index(List.of(
                new Bm25Index.DocumentInput(1, List.of("阿莫西林"))), 1.2, 0.75);

        assertThat(index.score(List.of())).isEmpty();
    }
}
