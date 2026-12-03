package com.hnucm.allergy.rag;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 混合 RAG 检索参数。所有阈值均可通过环境变量覆盖，默认值需在评测后调整。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.rag")
public class RagProperties {

    private int defaultTopK = 5;
    private int maxTopK = 20;
    private int maxCandidates = 60;
    private int maxQueryLength = 500;
    private int chunkSize = 450;
    private int chunkOverlap = 80;
    private int maxUploadTextChars = 1_000_000;
    private String uploadDir = "data/rag/uploads";
    private Bm25 bm25 = new Bm25();
    private Fusion fusion = new Fusion();
    private Embedding embedding = new Embedding();

    @Data
    public static class Bm25 {
        private double k1 = 1.2;
        private double b = 0.75;
        private double drugExactBoost = 6.0;
        private double ingredientExactBoost = 2.5;
        private double allergenExactBoost = 2.0;
        private double categoryExactBoost = 1.2;
    }

    @Data
    public static class Fusion {
        private double bm25Weight = 1.2;
        private double vectorWeight = 1.0;
        private int rrfK = 60;
        /** 融合分低于最高分的该比例时视为低质量结果（有精确实体命中的结果豁免）。 */
        private double minRelativeScore = 0.25;
        private double highThreshold = 0.55;
        private double mediumThreshold = 0.30;
    }

    @Data
    public static class Embedding {
        /** OpenAI 兼容 embeddings 接口，例如 https://api.siliconflow.cn/v1 */
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        /** 推荐 BAAI/bge-m3；未配置 api-key 时自动降级为本地哈希向量。 */
        private String model = "BAAI/bge-m3";
        private String version = "2024-01";
        private int dimension = 1024;
        private int timeoutMs = 8000;
        private int batchSize = 16;
        /** 小于 0 时按向量提供方自动选择阈值。 */
        private double minScore = -1;
    }
}
