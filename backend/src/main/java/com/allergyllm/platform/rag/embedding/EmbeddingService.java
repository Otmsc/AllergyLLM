package com.allergyllm.platform.rag.embedding;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.rag.RagProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

    /** DEC-067 T3：查询向量有界 LRU 缓存。只缓存 REMOTE 成功结果；
     *  降级哈希向量不入缓存，避免与语义库向量混检（BUG-060 口径）。
     *  1024 条 × 1024 维 float ≈ 4MB 上限；模型配置进程内固定，无需失效。 */
    private static final int QUERY_CACHE_MAX = 1024;
    private final Map<String, EmbeddingResult> queryCache = Collections.synchronizedMap(
            new LinkedHashMap<String, EmbeddingResult>(256, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, EmbeddingResult> eldest) {
                    return size() > QUERY_CACHE_MAX;
                }
            });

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
        return embedLocal(texts);
    }

    /**
     * 管理端批量写入（重索引/审核/上传）专用：远程已配置时失败直接抛错，
     * 禁止把整库向量静默降级为本地哈希（BUG-060：哈希与语义向量不可混检）。
     */
    public List<EmbeddingResult> embedDocumentsStrict(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (remoteProvider.available()) {
            return embedRemote(texts);
        }
        return embedLocal(texts);
    }

    private List<EmbeddingResult> embedLocal(List<String> texts) {
        List<EmbeddingResult> results = new ArrayList<>(texts.size());
        for (String text : texts) {
            results.add(localResult(localProvider.embed(text), false));
        }
        return results;
    }

    public EmbeddingResult embedQuery(String text) {
        EmbeddingResult cached = queryCache.get(text);
        if (cached != null) {
            return cached;
        }
        EmbeddingResult result = embedDocuments(List.of(text)).get(0);
        if ("REMOTE".equals(result.provider()) && !result.fallback()) {
            queryCache.put(text, result);
        }
        return result;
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
            List<float[]> vectors = embedBatchWithRetry(texts.subList(from, to));
            for (float[] vector : vectors) {
                results.add(new EmbeddingResult(vector, remoteProvider.name(), remoteProvider.version(),
                        vector.length, "REMOTE", false));
            }
        }
        return results;
    }

    /** 单批最多 3 次尝试（退避 1s/2s），吸收限流与瞬时超时；仍失败则抛错由调用方决策。 */
    private List<float[]> embedBatchWithRetry(List<String> batch) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return remoteProvider.embedBatch(batch);
            } catch (RuntimeException ex) {
                last = ex;
                log.warn("远程 Embedding 批次调用第 {} 次失败：{}", attempt, ex.getMessage());
                if (attempt < 3) {
                    try {
                        Thread.sleep(1000L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw ex;
                    }
                }
            }
        }
        throw last;
    }

    private EmbeddingResult localResult(float[] vector, boolean fallback) {
        return new EmbeddingResult(vector, localProvider.name(), localProvider.version(),
                vector.length, fallback ? "LOCAL_FALLBACK" : "LOCAL_HASH", fallback);
    }
}
