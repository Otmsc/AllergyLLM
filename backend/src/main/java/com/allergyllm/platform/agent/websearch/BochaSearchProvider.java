package com.allergyllm.platform.agent.websearch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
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
 * 进阶外部源：博查 Web Search API（国内可达、面向 LLM/RAG 的结构化 JSON）。
 * 仅在基础源（Bing 抓取）失效时由 WebSearchService 调用；Key 经环境变量注入。
 * 2026-12-04 实测：Key 有效但账户额度不足时返回 403
 * {"message":"You do not have enough money or package quota"}，按失败降级。
 */
@Component
public class BochaSearchProvider implements WebSearchProvider {

    public static final String NAME = "BOCHA";

    private final WebSearchProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public BochaSearchProvider(WebSearchProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMs()))
                .build());
    }

    BochaSearchProvider(WebSearchProperties properties, ObjectMapper objectMapper,
                        HttpClient httpClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean available() {
        return properties.getBochaApiKey() != null && !properties.getBochaApiKey().isBlank();
    }

    @Override
    public List<WebResult> search(String query, int maxResults) {
        if (!available()) {
            throw new WebSearchException("博查 API Key 未配置");
        }
        String body;
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("query", query);
            payload.put("summary", true);
            payload.put("count", maxResults);
            payload.put("freshness", "noLimit");
            body = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new WebSearchException("博查请求序列化失败", ex);
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getBochaBaseUrl()))
                .timeout(Duration.ofMillis(properties.getTimeoutMs()))
                .header("Authorization", "Bearer " + properties.getBochaApiKey().trim())
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new WebSearchException("博查调用被中断", ex);
        } catch (Exception ex) {
            throw new WebSearchException("博查调用失败：" + ex.getMessage(), ex);
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(response.body());
        } catch (Exception ex) {
            throw new WebSearchException("博查响应解析失败（HTTP " + response.statusCode() + "）", ex);
        }
        if (response.statusCode() != 200) {
            // 只透出服务端 message（如额度不足），绝不回显 Key
            String message = root.path("message").asText("");
            throw new WebSearchException("博查返回 HTTP " + response.statusCode()
                    + (message.isBlank() ? "" : "：" + message));
        }
        if (root.path("code").asInt(-1) != 200) {
            throw new WebSearchException("博查业务失败：" + root.path("msg").asText("未知错误"));
        }
        List<WebResult> results = new ArrayList<>();
        for (JsonNode page : root.path("data").path("webPages").path("value")) {
            String title = page.path("name").asText("");
            String url = page.path("url").asText("");
            if (title.isBlank() || url.isBlank()) {
                continue;
            }
            String summary = page.path("summary").asText("");
            String snippet = summary.isBlank() ? page.path("snippet").asText("") : summary;
            results.add(new WebResult(title, url, snippet, page.path("siteName").asText(null)));
            if (results.size() >= maxResults) {
                break;
            }
        }
        if (results.isEmpty()) {
            throw new WebSearchException("博查返回空结果");
        }
        return results;
    }
}
