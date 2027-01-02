package com.allergyllm.platform.rag.document;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentChunkerTest {

    private final DocumentChunker chunker = new DocumentChunker();

    @Test
    void splitsLongTextAndKeepsChunksNearConfiguredSize() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            text.append("第").append(i).append("段：阿莫西林胶囊用于敏感菌感染，使用前应核对过敏史。\n");
        }
        List<String> chunks = chunker.chunk(text.toString(), 300, 50);

        assertThat(chunks).hasSizeGreaterThan(1);
        assertThat(chunks).allMatch(chunk -> chunk.length() <= 350);
    }

    @Test
    void hardSplitsSingleVeryLongSentence() {
        String text = "阿".repeat(1000);
        List<String> chunks = chunker.chunk(text, 240, 40);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allMatch(chunk -> chunk.length() <= 300);
    }

    @Test
    void blankTextReturnsNoChunks() {
        assertThat(chunker.chunk("   \n ", 300, 50)).isEmpty();
    }
}
