package com.hnucm.allergy.rag.embedding;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.rag.RagProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

    private final RagProperties properties;
    private final LocalHashEmbeddingProvider localProvider;
    private final OpenAiCompatibleEmbeddingProvider remoteProvider;
    private final ObjectMapper objectMapper;

    public EmbeddingService(RagProperties properties, LocalHashEmbeddingProvider localProvider,
                            OpenAiCompatibleEmbeddingProvider remoteProvider, ObjectMapper objectMapper) {
        this.properties = properties;
        this.localProvider = localProvider;
        this.remoteProvider = remoteProvider;
        this.objectMapper = objectMapper;
    }

    public boolean remoteConfigured() {
        return remoteProvider.available();
    }

    public String configuredModel() {
        return remoteProvider.available() ? remoteProvider.name() : localProvider.name();
    }

    public String configuredVersion() {
        return remoteProvider.available() ? remoteProvider.version() : localProvider.version();
    }

    public int configuredDimension() {
        return remoteProvider.available() ? remoteProvider.dimension() : localProvider.dimension();
    }

    public List<EmbeddingResult> embedDocuments(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (remoteProvider.available()) {
            try {
                return embedRemote(texts);
            } catch (Exception ex) {
                log.warn("远程 Embedding 调用失败，本次降级为本地哈希向量：{}", ex.getMessage());
            }
        }
        List<EmbeddingResult> results = new ArrayList<>(texts.size());
        for (String text : texts) {
            results.add(localResult(localProvider.embed(text), false));
        }
        return results;
    }

    public EmbeddingResult embedQuery(String text) {
        return embedDocuments(List.of(text)).get(0);
    }

    public String toJson(float[] vector) {
        try {
            return objectMapper.writeValueAsString(vector);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("向量序列化失败", ex);
        }
    }

    private List<EmbeddingResult> embedRemote(List<String> texts) {
        int batchSize = Math.max(1, properties.getEmbedding().getBatchSize());
        List<EmbeddingResult> results = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += batchSize) {
            int to = Math.min(from + batchSize, texts.size());
            List<float[]> vectors = remoteProvider.embedBatch(texts.subList(from, to));
            for (float[] vector : vectors) {
                results.add(new EmbeddingResult(vector, remoteProvider.name(), remoteProvider.version(),
                        vector.length, "REMOTE", false));
            }
        }
        return results;
    }

    private EmbeddingResult localResult(float[] vector, boolean fallback) {
        return new EmbeddingResult(vector, localProvider.name(), localProvider.version(),
                vector.length, fallback ? "LOCAL_FALLBACK" : "LOCAL_HASH", fallback);
    }
}
