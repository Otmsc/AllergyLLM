package com.allergyllm.platform.rag.retrieval;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChineseTokenizerTest {

    private final ChineseTokenizer tokenizer = new ChineseTokenizer();

    @Test
    void tokenizesChineseIntoBigramsAndWholePhrase() {
        List<String> tokens = tokenizer.tokenize("阿莫西林胶囊");

        assertThat(tokens).contains("阿莫", "莫西", "西林", "林胶", "胶囊", "阿莫西林胶囊");
    }

    @Test
    void tokenizesMixedChineseAndAscii() {
        List<String> tokens = tokenizer.tokenize("口服 Amoxicillin 0.25g");

        assertThat(tokens).contains("口服", "amoxicillin", "0.25g");
    }

    @Test
    void emptyTextReturnsNoTokens() {
        assertThat(tokenizer.tokenize("  \n ")).isEmpty();
    }
}
