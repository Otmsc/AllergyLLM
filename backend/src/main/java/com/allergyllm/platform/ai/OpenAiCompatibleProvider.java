package com.allergyllm.platform.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容接口提供方（chat/completions）。
 * 只有配置了 app.ai.api-key 才会启用；未配置时由规则模板提供方兜底。
 */
@Component
public class OpenAiCompatibleProvider implements AiAdviceProvider {

    public static final String NAME = "OPENAI_COMPATIBLE";
    private static final String SYSTEM_PROMPT = String.join("\n",
            "你是安全用药平台的用药安全信息整理助手。",
            "只依据用户提供的规则引擎结果做通俗解释，不得改变、新增或推翻风险结论，不得推荐具体药品、剂量或处方。",
            "必须输出严格 JSON（不要 Markdown 代码块），且只包含四个字符串字段：",
            "explanation（对规则结果的通俗解释）、alternatives（替代药物方向的说明，只建议咨询专业人员）、",
            "seeDoctor（就医提醒）、emergency（严重过敏的应急处理）。",
            "每条内容不超过 120 个汉字，必须声明不构成诊断或处方，使用简体中文。");

    private final ObjectMapper objectMapper;
    private final TemplateAdviceProvider fallbackSections;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final long timeoutMs;

    public OpenAiCompatibleProvider(ObjectMapper objectMapper,
                                    TemplateAdviceProvider fallbackSections,
                                    @Value("${app.ai.base-url:https://api.openai.com/v1}") String baseUrl,
                                    @Value("${app.ai.api-key:}") String apiKey,
                                    @Value("${app.ai.model:gpt-4o-mini}") String model,
                                    @Value("${app.ai.timeout-ms:8000}") long timeoutMs) {
        this.objectMapper = objectMapper;
        this.fallbackSections = fallbackSections;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public boolean available() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public AdviceResult generate(AiAdviceInput input) {
        if (!available()) {
            throw new IllegalStateException("未配置外部模型 API Key");
        }
        try {
            String body = objectMapper.writeValueAsString(buildBody(input));
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(timeoutMs))
                    .build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimTrailingSlash(baseUrl) + "/chat/completions"))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("模型接口返回 HTTP " + response.statusCode());
            }
            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new IllegalStateException("模型未返回内容");
            }
            AdviceSections sections = parseSections(content, input);
            Integer promptTokens = root.path("usage").path("prompt_tokens").isNumber()
                    ? root.path("usage").path("prompt_tokens").asInt() : null;
            Integer completionTokens = root.path("usage").path("completion_tokens").isNumber()
                    ? root.path("usage").path("completion_tokens").asInt() : null;
            String raw = objectMapper.writeValueAsString(sections);
            return new AdviceResult(sections, raw, promptTokens, completionTokens);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("模型调用被中断", ex);
        } catch (Exception ex) {
            throw new IllegalStateException("模型调用失败：" + ex.getMessage(), ex);
        }
    }

    private Map<String, Object> buildBody(AiAdviceInput input) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.put("messages", List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", userPrompt(input))));
        return body;
    }

    String userPrompt(AiAdviceInput input) {
        StringBuilder sb = new StringBuilder("规则引擎结构化结果：\n");
        sb.append("药品：").append(nullToDash(input.drugName())).append('\n');
        sb.append("筛查状态：").append(nullToDash(input.matchStatus())).append('\n');
        sb.append("风险等级：").append(nullToDash(input.riskLevel())).append('\n');
        sb.append("命中条数：").append(input.matchedCount()).append('\n');
        sb.append("系统结论：").append(nullToDash(input.resultSummary())).append('\n');
        sb.append("命中详情：");
        if (input.hits() == null || input.hits().isEmpty()) {
            sb.append("无");
        } else {
            sb.append(input.hits().stream().limit(5)
                    .map(hit -> hit.ingredientName() + "→" + hit.allergenName()
                            + "(" + nullToDash(hit.matchType()) + "/" + nullToDash(hit.riskLevel()) + ")")
                    .reduce((a, b) -> a + "；" + b).orElse("无"));
        }
        return sb.toString();
    }

    /**
     * 解析模型返回的 JSON；字段缺失或格式异常时回退到同输入的规则模板内容，避免空展示。
     */
    AdviceSections parseSections(String content, AiAdviceInput input) {
        AdviceSections fallback = fallbackSections.sectionsOf(input);
        try {
            String cleaned = content.trim();
            if (cleaned.startsWith("```")) {
                int start = cleaned.indexOf('{');
                int end = cleaned.lastIndexOf('}');
                cleaned = start >= 0 && end > start ? cleaned.substring(start, end + 1) : cleaned;
            }
            JsonNode node = objectMapper.readTree(cleaned);
            return new AdviceSections(
                    textOr(node, "explanation", fallback.explanation()),
                    textOr(node, "alternatives", fallback.alternatives()),
                    textOr(node, "seeDoctor", fallback.seeDoctor()),
                    textOr(node, "emergency", fallback.emergency()));
        } catch (Exception ex) {
            return fallback;
        }
    }

    private String textOr(JsonNode node, String field, String defaultValue) {
        String value = node.path(field).asText("");
        return value.isBlank() ? defaultValue : value;
    }

    private String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String nullToDash(String value) {
        return value == null || value.isBlank() ? "未记录" : value;
    }
}
