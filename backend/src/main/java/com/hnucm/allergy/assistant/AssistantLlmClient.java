package com.hnucm.allergy.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hnucm.allergy.llm.LlmUsage;
import com.hnucm.allergy.llm.LlmUsageContext;
import com.hnucm.allergy.llm.LlmUsageRecorder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 助手的外部模型客户端（OpenAI 兼容 chat/completions）。
 * 未配置 app.ai.api-key 时 available() 为 false，由本地知识库模板回答。
 */
@Component
public class AssistantLlmClient {

    public static final String NAME = "OPENAI_COMPATIBLE";

    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final long timeoutMs;
    private final LlmUsageRecorder usageRecorder;

    public AssistantLlmClient(ObjectMapper objectMapper,
                              @Value("${app.ai.base-url:https://api.openai.com/v1}") String baseUrl,
                              @Value("${app.ai.api-key:}") String apiKey,
                              @Value("${app.ai.model:gpt-4o-mini}") String model,
                              @Value("${app.ai.timeout-ms:8000}") long timeoutMs,
                              LlmUsageRecorder usageRecorder) {
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.timeoutMs = timeoutMs;
        this.usageRecorder = usageRecorder;
    }

    public boolean available() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String model() {
        return model;
    }

    /**
     * 发送对话并返回纯文本答案。失败时抛出 IllegalStateException，由服务层降级为本地模板。
     */
    public String chat(String systemPrompt, List<Turn> history, String userContent) {
        if (!available()) {
            throw new IllegalStateException("未配置外部模型 API Key");
        }
        long start = System.nanoTime();
        try {
            String body = objectMapper.writeValueAsString(buildBody(systemPrompt, history, userContent));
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
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("模型接口返回 HTTP " + response.statusCode());
            }
            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new IllegalStateException("模型未返回内容");
            }
            usageRecorder.record(LlmUsageContext.capture(), NAME, model, parseUsage(root), null,
                    (System.nanoTime() - start) / 1_000_000);
            return content.trim();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("模型调用被中断", ex);
        } catch (Exception ex) {
            throw new IllegalStateException("模型调用失败：" + ex.getMessage(), ex);
        }
    }

    private Map<String, Object> buildBody(String systemPrompt, List<Turn> history, String userContent) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        if (history != null) {
            for (Turn turn : history) {
                messages.add(Map.of("role", turn.role(), "content", turn.content()));
            }
        }
        messages.add(Map.of("role", "user", "content", userContent));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.3);
        body.put("max_tokens", 800);
        body.put("messages", messages);
        return body;
    }

    private String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private LlmUsage parseUsage(JsonNode root) {
        JsonNode usage = root.path("usage");
        if (!usage.isObject()) {
            return null;
        }
        Integer prompt = usage.hasNonNull("prompt_tokens") ? usage.get("prompt_tokens").asInt() : null;
        Integer completion = usage.hasNonNull("completion_tokens") ? usage.get("completion_tokens").asInt() : null;
        Integer total = usage.hasNonNull("total_tokens") ? usage.get("total_tokens").asInt() : null;
        if (prompt == null && completion == null && total == null) {
            return null;
        }
        return new LlmUsage(prompt, completion, total);
    }

    public record Turn(String role, String content) {
    }
}
