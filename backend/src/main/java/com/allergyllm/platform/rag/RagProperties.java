package com.allergyllm.platform.rag;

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
    /** 启动后异步预热 BM25 索引，避免首个查询承担全量构建耗时。 */
    private boolean warmupEnabled = true;
    private Bm25 bm25 = new Bm25();
    private Fusion fusion = new Fusion();
    private Embedding embedding = new Embedding();
    private Ocr ocr = new Ocr();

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
        /** DEC-069 消融评测开关：关闭后跳过对应检索通道（生产默认双开）。 */
        private boolean bm25Enabled = true;
        private boolean vectorEnabled = true;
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

    @Data
    public static class Ocr {
        /** 扫描版 PDF 的外部 OCR 开关；默认关闭，行为与旧版一致（明确报错）。 */
        private boolean enabled = false;
        /** 外部 OCR 命令模板，{file} 会替换为临时 PDF 路径，stdout 输出 UTF-8 文本。 */
        private String command = "";
        private int timeoutMs = 120_000;
        /** PDF 内嵌文本平均每页低于该字符数时判定为扫描件，走 OCR 分支。 */
        private int minCharsPerPage = 50;
    }
}
