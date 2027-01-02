package com.allergyllm.platform.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * DeepSeek（OpenAI 兼容 chat/completions）客户端。
 * - API Key 只从环境变量读取（LlmProperties），不落盘；
 * - 非流式调用支持超时控制与异常映射，重试由 LlmService 负责；
 * - 流式调用解析 SSE（data: {...} / [DONE]），不做重试。
 */
@Component
public class DeepSeekLlmProvider implements LlmProvider {

    private static final Logger log = LoggerFactory.getLogger(DeepSeekLlmProvider.class);
    private static final int MAX_STREAM_MISS_DELTAS = 400;

    private final LlmProperties properties;
    private final ObjectMapper objectMapper;
    private final ExecutorService streamExecutor;

    public DeepSeekLlmProvider(LlmProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.streamExecutor = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "llm-stream");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public String name() {
        return properties.getProvider();
    }

    @Override
    public String model() {
        return properties.getModel();
    }

    @Override
    public boolean available() {
        return properties.getApiKey() != null && !properties.getApiKey().isBlank();
    }

    @Override
    public LlmReply chat(List<LlmTurn> messages) {
        requireAvailable();
        Map<String, Object> body = buildBody(messages, false);
        String response = postJson(body, properties.getTimeoutMs());
        JsonNode root = parse(response);
        JsonNode choice = root.path("choices").path(0);
        String content = choice.path("message").path("content").asText("");
        if (content.isBlank()) {
            throw new LlmException("EMPTY_RESPONSE", "模型未返回内容");
        }
        String finishReason = choice.path("finish_reason").asText(null);
        String model = root.path("model").asText(properties.getModel());
        return new LlmReply(content.trim(), finishReason, model, parseUsage(root));
    }

    @Override
    public StreamHandle stream(List<LlmTurn> messages, StreamSink sink) {
        requireAvailable();
        Map<String, Object> body = buildBody(messages, true);
        long streamTimeoutMs = Math.max(properties.getStreamReadTimeoutMs() * 4L, 120_000L);
        try {
            String requestBody = objectMapper.writeValueAsString(body);
            HttpClient client = httpClient(properties.getConnectTimeoutMs());
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimTrailingSlash(properties.getBaseUrl()) + "/chat/completions"))
                    .timeout(Duration.ofMillis(streamTimeoutMs))
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("Accept", "text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<java.io.InputStream> response = client
                    .sendAsync(request, HttpResponse.BodyHandlers.ofInputStream())
                    .get(properties.getStreamReadTimeoutMs(), java.util.concurrent.TimeUnit.MILLISECONDS);
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                sink.onError(mapHttpError(response.statusCode(), ""));
                return StreamHandle.none();
            }
            StreamHandle handle = new StreamHandle(response.body());
            streamExecutor.execute(() -> readStream(handle, sink));
            return handle;
        } catch (java.util.concurrent.TimeoutException ex) {
            sink.onError(LlmException.timeout("模型流式响应建立超时"));
            return StreamHandle.none();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            sink.onError(new LlmException("INTERRUPTED", "流式请求被中断", ex));
            return StreamHandle.none();
        } catch (java.io.IOException ex) {
            sink.onError(LlmException.network("模型连接失败：" + ex.getMessage(), ex));
            return StreamHandle.none();
        } catch (Exception ex) {
            sink.onError(new LlmException("STREAM_ERROR", "流式请求失败：" + ex.getMessage(), ex));
            return StreamHandle.none();
        }
    }

    private void readStream(StreamHandle handle, StreamSink sink) {
        String finishReason = null;
        int missedDeltas = 0;
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(handle.inputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.io.IOException("流式读取被中断");
                }
                String trimmed = line.trim();
                if (trimmed.isEmpty() || !trimmed.startsWith("data:")) {
                    continue;
                }
                String data = trimmed.substring(5).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                JsonNode root;
                try {
                    root = objectMapper.readTree(data);
                } catch (java.io.IOException ex) {
                    missedDeltas++;
                    continue;
                }
                // DEC-069：末帧 usage chunk（choices 为空）单独回调，不计入内容增量
                if (root.path("usage").isObject()) {
                    LlmUsage usage = parseUsage(root);
                    if (usage != null) {
                        sink.onUsage(usage);
                    }
                }
                JsonNode choice = root.path("choices").path(0);
                JsonNode deltaNode = choice.path("delta");
                // DEC-108：思考模式先返回 reasoning_content，最终回答在 content
                String reasoning = deltaNode.path("reasoning_content").asText(null);
                String delta = deltaNode.path("content").asText(null);
                boolean delivered = false;
                if (reasoning != null && !reasoning.isEmpty()) {
                    sink.onReasoning(reasoning);
                    delivered = true;
                }
                if (delta != null && !delta.isEmpty()) {
                    sink.onDelta(delta);
                    delivered = true;
                }
                if (!delivered) {
                    missedDeltas++;
                }
                if (finishReason == null && choice.path("finish_reason").isTextual()) {
                    finishReason = choice.path("finish_reason").asText();
                }
                if (missedDeltas > MAX_STREAM_MISS_DELTAS) {
                    throw new java.io.IOException("流式响应格式异常");
                }
            }
            sink.onFinish(finishReason);
        } catch (java.io.IOException ex) {
            sink.onError(new LlmException("STREAM_INTERRUPTED",
                    handle.active() ? "流式响应中断：" + ex.getMessage() : "流式响应已取消"));
        } catch (Exception ex) {
            sink.onError(new LlmException("STREAM_ERROR", "流式解析失败：" + ex.getMessage(), ex));
        }
    }

    private java.io.InputStream handleInputStream(StreamHandle handle) {
        // StreamHandle 持有可能被外部关闭的输入流；直接由 handle.close() 关闭流，读取线程收到 IOException。
        return handle.inputStream();
    }

    private String postJson(Map<String, Object> body, int timeoutMs) {
        requireAvailable();
        try {
            String requestBody = objectMapper.writeValueAsString(body);
            HttpClient client = httpClient(properties.getConnectTimeoutMs());
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimTrailingSlash(properties.getBaseUrl()) + "/chat/completions"))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw mapHttpError(response.statusCode(), response.body());
            }
            return response.body();
        } catch (java.net.http.HttpTimeoutException ex) {
            throw LlmException.timeout("模型响应超时（" + timeoutMs + "ms）");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new LlmException("INTERRUPTED", "模型调用被中断", ex);
        } catch (LlmException ex) {
            throw ex;
        } catch (IOException ex) {
            throw LlmException.network("模型连接失败：" + ex.getMessage(), ex);
        } catch (Exception ex) {
            throw new LlmException("UNKNOWN", "模型调用失败：" + ex.getMessage(), ex);
        }
    }

    private LlmException mapHttpError(int status, String body) {
        if (status == 401 || status == 403) {
            return LlmException.unauthorized("API Key 无效或无权限（HTTP " + status + "）");
        }
        if (status == 429) {
            return LlmException.http(status, "模型服务限流（HTTP 429）");
        }
        String snippet = body == null ? "" : body.replaceAll("\\s+", " ");
        if (snippet.length() > 160) {
            snippet = snippet.substring(0, 160) + "…";
        }
        return LlmException.http(status, "模型接口返回 HTTP " + status + (snippet.isBlank() ? "" : "：" + snippet));
    }

    private JsonNode parse(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root.has("error")) {
                JsonNode error = root.path("error");
                throw new LlmException("API_ERROR",
                        "模型接口错误：" + error.path("message").asText("未知错误"));
            }
            return root;
        } catch (IOException ex) {
            throw new LlmException("BAD_RESPONSE", "模型响应解析失败", ex);
        }
    }

    private Map<String, Object> buildBody(List<LlmTurn> messages, boolean stream) {
        List<Map<String, String>> list = new ArrayList<>(messages.size());
        for (LlmTurn turn : messages) {
            list.add(Map.of("role", turn.role(), "content", turn.content() == null ? "" : turn.content()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("temperature", properties.getTemperature());
        if (properties.getMaxTokens() > 0) {
            body.put("max_tokens", properties.getMaxTokens());
        }
        body.put("stream", stream);
        if (stream) {
            // DEC-069：要求流式接口在末帧返回 usage，用于 token 统计
            body.put("stream_options", Map.of("include_usage", true));
            // DEC-108：思考模式（DeepSeek V3.2 兼容）；非流式 JSON 分析不开启
            if (properties.isThinkingEnabled()) {
                body.put("thinking", Map.of("type", "enabled"));
            }
        }
        body.put("messages", list);
        return body;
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

    private HttpClient httpClient(int connectTimeoutMs) {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
    }

    private void requireAvailable() {
        if (!available()) {
            throw new LlmException("NOT_CONFIGURED", "未配置 LLM API Key");
        }
    }

    private String trimTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "https://api.deepseek.com/v1";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
