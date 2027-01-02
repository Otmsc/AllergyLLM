package com.allergyllm.platform.rag.embedding;

import com.allergyllm.platform.rag.retrieval.ChineseTokenizer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LocalHashEmbeddingProviderTest {

    private final LocalHashEmbeddingProvider provider =
            new LocalHashEmbeddingProvider(new ChineseTokenizer());

    @Test
    void isDeterministicAndNormalized() {
        float[] first = provider.embed("阿莫西林胶囊说明书");
        float[] second = provider.embed("阿莫西林胶囊说明书");

        assertThat(first).containsExactly(second);
        double norm = 0;
        for (float value : first) {
            norm += value * value;
        }
        assertThat(Math.sqrt(norm)).isCloseTo(1.0, within(0.001));
    }

    @Test
    void similarChineseTextIsCloserThanUnrelatedText() {
        float[] query = provider.embed("阿莫西林胶囊");
        float[] related = provider.embed("阿莫西林胶囊 禁忌 不良反应");
        float[] unrelated = provider.embed("布洛芬缓释胶囊 退热");

        assertThat(cosine(query, related)).isGreaterThan(cosine(query, unrelated));
    }

    @Test
    void recordsExplicitLocalModelNameAndVersion() {
        assertThat(provider.name()).isEqualTo("local-hash-ngram-v1");
        assertThat(provider.version()).isEqualTo("1.0.0");
        assertThat(provider.dimension()).isEqualTo(512);
    }

    private double cosine(float[] left, float[] right) {
        double dot = 0;
        double leftNorm = 0;
        double rightNorm = 0;
        for (int i = 0; i < left.length; i++) {
            dot += left[i] * right[i];
            leftNorm += left[i] * left[i];
            rightNorm += right[i] * right[i];
        }
        return dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
    }

    private static org.assertj.core.data.Offset<Double> within(double value) {
        return org.assertj.core.data.Offset.offset(value);
    }
}
