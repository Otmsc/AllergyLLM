package com.allergyllm.platform.rag.embedding;

import com.allergyllm.platform.rag.retrieval.ChineseTokenizer;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 无外部模型时的确定性本地向量兜底：汉字二元组/英文词的带符号哈希向量。
 * 注意：它是词面哈希，不是医学语义模型，只用于离线演示与回归测试；
 * 生产环境必须配置 OpenAI 兼容的真实 Embedding 模型（推荐 BAAI/bge-m3）。
 */
@Component
public class LocalHashEmbeddingProvider implements EmbeddingProvider {

    public static final String MODEL = "local-hash-ngram-v1";
    public static final String VERSION = "1.0.0";
    private static final int DIMENSION = 512;

    private final ChineseTokenizer tokenizer;

    public LocalHashEmbeddingProvider(ChineseTokenizer tokenizer) {
        this.tokenizer = tokenizer;
    }

    @Override
    public String name() {
        return MODEL;
    }

    @Override
    public String version() {
        return VERSION;
    }

    @Override
    public int dimension() {
        return DIMENSION;
    }

    @Override
    public float[] embed(String text) {
        float[] vector = new float[DIMENSION];
        List<String> tokens = tokenizer.tokenize(text);
        if (tokens.isEmpty()) {
            return vector;
        }
        Map<String, Integer> frequencies = new HashMap<>();
        for (String token : tokens) {
            frequencies.merge(token, 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> entry : frequencies.entrySet()) {
            int hash = entry.getKey().hashCode();
            int index = Math.floorMod(hash, DIMENSION);
            float sign = ((hash >>> 16) & 1) == 0 ? 1.0f : -1.0f;
            double weight = 1.0 + Math.log(entry.getValue());
            vector[index] += (float) (sign * weight);
        }
        normalize(vector);
        return vector;
    }

    @Override
    public List<float[]> embedBatch(List<String> texts) {
        return texts.stream().map(this::embed).toList();
    }

    private void normalize(float[] vector) {
        double sum = 0;
        for (float value : vector) {
            sum += value * value;
        }
        if (sum <= 0) {
            return;
        }
        float norm = (float) Math.sqrt(sum);
        for (int i = 0; i < vector.length; i++) {
            vector[i] /= norm;
        }
    }
}
