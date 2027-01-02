package com.allergyllm.platform.rag.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.allergyllm.platform.rag.RagProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容 /embeddings 客户端。推荐通过环境变量配置 BAAI/bge-m3 等中文药学适配模型；
 * 未配置 api-key 时 available()=false，由调用方降级到本地哈希向量。
 */
@Component
public class OpenAiCompatibleEmbeddingProvider implements EmbeddingProvider {

    private final RagProperties properties;
    private final RestClient restClient;

    public OpenAiCompatibleEmbeddingProvider(RagProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(properties.getEmbedding().getTimeoutMs()));
        factory.setReadTimeout(Duration.ofMillis(properties.getEmbedding().getTimeoutMs()));
        this.restClient = RestClient.builder()
                .baseUrl(trimTrailingSlash(properties.getEmbedding().getBaseUrl()))
                .requestFactory(factory)
                .build();
    }

    public boolean available() {
        RagProperties.Embedding config = properties.getEmbedding();
        return config.getApiKey() != null && !config.getApiKey().isBlank()
                && config.getBaseUrl() != null && !config.getBaseUrl().isBlank();
    }

    @Override
    public String name() {
        return properties.getEmbedding().getModel();
    }

    @Override
    public String version() {
        return properties.getEmbedding().getVersion();
    }

    @Override
    public int dimension() {
        return properties.getEmbedding().getDimension();
    }

    @Override
    public float[] embed(String text) {
        return embedBatch(List.of(text)).get(0);
    }

    @Override
    public List<float[]> embedBatch(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", name());
        body.put("input", texts);
        JsonNode response = restClient.post()
                .uri("/embeddings")
                .header("Authorization", "Bearer " + properties.getEmbedding().getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (response == null || !response.path("data").isArray()) {
            throw new IllegalStateException("Embedding 服务返回缺少 data 数组");
        }
        List<VectorAt> vectors = new ArrayList<>();
        int fallbackIndex = 0;
        for (JsonNode item : response.path("data")) {
            JsonNode embedding = item.path("embedding");
            if (!embedding.isArray() || embedding.isEmpty()) {
                continue;
            }
            float[] vector = new float[embedding.size()];
            for (int i = 0; i < embedding.size(); i++) {
                vector[i] = (float) embedding.get(i).asDouble();
            }
            int index = item.has("index") ? item.get("index").asInt() : fallbackIndex;
            vectors.add(new VectorAt(index, vector));
            fallbackIndex++;
        }
        if (vectors.size() != texts.size()) {
            throw new IllegalStateException("Embedding 返回数量与请求不一致");
        }
        vectors.sort(Comparator.comparingInt(VectorAt::index));
        return vectors.stream().map(VectorAt::vector).toList();
    }

    private String trimTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "https://api.openai.com/v1";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private record VectorAt(int index, float[] vector) {
    }
}
