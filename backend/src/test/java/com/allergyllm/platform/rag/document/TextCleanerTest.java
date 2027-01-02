package com.allergyllm.platform.rag.document;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextCleanerTest {

    private final TextCleaner cleaner = new TextCleaner();

    @Test
    void removesControlCharsPageNumbersAndRepeatedHeaders() {
        String raw = "页眉\n\n1\n阿莫西林胶囊说明书\n\u0007\n页眉\n第 2 页\n页眉\n禁忌：对青霉素过敏者禁用。\n";
        String cleaned = cleaner.clean(raw);

        assertThat(cleaned).doesNotContain("\u0007").doesNotContain("页眉");
        assertThat(cleaned).contains("对青霉素过敏者禁用。");
    }

    @Test
    void keepsMeaningfulRepeatedSectionLines() {
        String raw = "禁忌：第一条\n禁忌：第二条\n禁忌：第三条\n";
        String cleaned = cleaner.clean(raw);

        assertThat(cleaned.split("\\n")).hasSize(3);
        assertThat(cleaned).contains("禁忌");
    }

    @Test
    void normalizesFullWidthCharactersAndWhitespace() {
        String cleaned = cleaner.clean("阿莫西林　　胶囊\r\n\r\n\r\n说明书");

        assertThat(cleaned).isEqualTo("阿莫西林 胶囊\n说明书");
    }
}
