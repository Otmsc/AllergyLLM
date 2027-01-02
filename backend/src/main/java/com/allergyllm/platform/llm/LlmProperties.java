package com.allergyllm.platform.llm;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 大模型服务配置。API Key 只能通过环境变量注入，不提供配置文件默认值；
 * 未配置时 available()=false，由调用方降级为本地知识模板。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.llm")
public class LlmProperties {

    /** OpenAI 兼容接口地址，默认 DeepSeek。 */
    private String baseUrl = "https://api.deepseek.com/v1";
    private String apiKey = "";
    private String model = "deepseek-chat";
    /** 提供方标识，仅用于记录与展示。 */
    private String provider = "DEEPSEEK";
    private int timeoutMs = 15000;
    private int connectTimeoutMs = 5000;
    /** 非流式请求的最大重试次数（不含首次）。 */
    private int maxRetries = 2;
    private int retryBackoffMs = 500;
    private double temperature = 0.3;
    /** 0 表示不传 max_tokens，使用服务端默认。 */
    private int maxTokens = 1024;
    /** 流式读取等待数据行的最长时间，防止半开连接挂死。 */
    private int streamReadTimeoutMs = 30000;

    /**
     * DEC-108：流式对话是否向模型请求思考过程（DeepSeek 兼容 thinking: {type: enabled}）；
     * 仅用于流式（AI 助手），非流式 JSON 分析不开启，避免额外耗时。
     */
    private boolean thinkingEnabled = true;
    /** DEC-069 成本估算单价（元/百万 token）：仅用于管理端估算展示，非账单实扣。 */
    private double pricePromptPerM = 2.0;
    private double priceCompletionPerM = 3.0;
}
