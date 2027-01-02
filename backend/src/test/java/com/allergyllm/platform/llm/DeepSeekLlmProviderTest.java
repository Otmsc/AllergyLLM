package com.allergyllm.platform.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeepSeekLlmProviderTest {

    private HttpServer server;
    private int port;
    private final AtomicInteger requests = new AtomicInteger();
    private final List<String> requestBodies = new ArrayList<>();
    private volatile int responseStatus = 200;
    private volatile String responseBody = "{\"choices\":[{\"message\":{\"content\":\"回答内容\"},"
            + "\"finish_reason\":\"stop\"}],\"model\":\"deepseek-chat\"}";
    private volatile long handlerDelayMs = 0;
    private volatile String ssePayload = "";

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requests.incrementAndGet();
            requestBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (handlerDelayMs > 0) {
                try {
                    Thread.sleep(handlerDelayMs);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] body = responseStatus >= 200 && responseStatus < 300 && !ssePayload.isEmpty()
                    ? ssePayload.getBytes(StandardCharsets.UTF_8)
                    : responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(responseStatus, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private LlmProperties properties(int timeoutMs) {
        LlmProperties properties = new LlmProperties();
        properties.setBaseUrl("http://127.0.0.1:" + port + "/v1");
        properties.setApiKey("test-key");
        properties.setModel("deepseek-chat");
        properties.setTimeoutMs(timeoutMs);
        properties.setConnectTimeoutMs(1000);
        properties.setStreamReadTimeoutMs(2000);
        properties.setMaxRetries(0);
        properties.setRetryBackoffMs(5);
        return properties;
    }

    private DeepSeekLlmProvider provider(LlmProperties properties) {
        return new DeepSeekLlmProvider(properties, new ObjectMapper());
    }

    @Test
    void chatReturnsContentOnSuccess() {
        DeepSeekLlmProvider provider = provider(properties(2000));

        LlmReply reply = provider.chat(List.of(LlmTurn.user("阿莫西林胶囊的禁忌")));

        assertThat(reply.content()).isEqualTo("回答内容");
        assertThat(reply.finishReason()).isEqualTo("stop");
        assertThat(requestBodies.get(0)).contains("deepseek-chat").contains("stream\":false");
        assertThat(requestBodies.get(0)).doesNotContain("test-key");
    }

    @Test
    void chatMapsUnauthorized() {
        responseStatus = 401;
        responseBody = "{\"error\":{\"message\":\"invalid api key\"}}";
        DeepSeekLlmProvider provider = provider(properties(2000));

        assertThatThrownBy(() -> provider.chat(List.of(LlmTurn.user("问题"))))
                .isInstanceOf(LlmException.class)
                .hasMessageContaining("API Key 无效");
    }

    @Test
    void chatMapsTimeout() {
        handlerDelayMs = 2000;
        DeepSeekLlmProvider provider = provider(properties(300));

        assertThatThrownBy(() -> provider.chat(List.of(LlmTurn.user("问题"))))
                .isInstanceOf(LlmException.class)
                .extracting(ex -> ((LlmException) ex).kind())
                .isEqualTo("TIMEOUT");
    }

    @Test
    void notConfiguredThrowsBeforeNetwork() {
        LlmProperties properties = properties(2000);
        properties.setApiKey("");
        DeepSeekLlmProvider provider = provider(properties);

        assertThatThrownBy(() -> provider.chat(List.of(LlmTurn.user("问题"))))
                .isInstanceOf(LlmException.class)
                .extracting(ex -> ((LlmException) ex).kind())
                .isEqualTo("NOT_CONFIGURED");
        assertThat(requests.get()).isZero();
    }

    @Test
    void streamDeliversDeltasAndFinish() {
        ssePayload = "data: {\"choices\":[{\"delta\":{\"content\":\"你\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\"好\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                + "data: [DONE]\n\n";
        DeepSeekLlmProvider provider = provider(properties(3000));
        List<String> deltas = new ArrayList<>();
        List<String> finishes = new ArrayList<>();
        List<LlmException> errors = new ArrayList<>();

        StreamHandle handle = provider.stream(List.of(LlmTurn.user("问题")), new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
                deltas.add(text);
            }

            @Override
            public void onFinish(String finishReason) {
                finishes.add(finishReason);
            }

            @Override
            public void onError(LlmException exception) {
                errors.add(exception);
            }
        });

        await(() -> !finishes.isEmpty() || !errors.isEmpty(), 3000);
        assertThat(String.join("", deltas)).isEqualTo("你好");
        assertThat(finishes).containsExactly("stop");
        assertThat(errors).isEmpty();
        assertThat(handle.active()).isTrue();
    }

    @Test
    void streamDeliversReasoningBeforeAnswerAndRequestsThinking() {
        ssePayload = "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"先分析\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"再回答\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\"最终回答\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                + "data: [DONE]\n\n";
        DeepSeekLlmProvider provider = provider(properties(3000));
        List<String> reasonings = new ArrayList<>();
        List<String> deltas = new ArrayList<>();
        List<String> finishes = new ArrayList<>();
        List<LlmException> errors = new ArrayList<>();

        provider.stream(List.of(LlmTurn.user("问题")), new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
                deltas.add(text);
            }

            @Override
            public void onReasoning(String text) {
                reasonings.add(text);
            }

            @Override
            public void onFinish(String finishReason) {
                finishes.add(finishReason);
            }

            @Override
            public void onError(LlmException exception) {
                errors.add(exception);
            }
        });

        await(() -> !finishes.isEmpty() || !errors.isEmpty(), 3000);
        assertThat(String.join("", reasonings)).isEqualTo("先分析再回答");
        assertThat(String.join("", deltas)).isEqualTo("最终回答");
        assertThat(finishes).containsExactly("stop");
        assertThat(errors).isEmpty();
        assertThat(requestBodies.get(0)).contains("\"thinking\"").contains("\"enabled\"");
    }

    @Test
    void streamOmitsThinkingWhenDisabled() {
        LlmProperties properties = properties(3000);
        properties.setThinkingEnabled(false);
        ssePayload = "data: {\"choices\":[{\"delta\":{\"content\":\"好\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                + "data: [DONE]\n\n";
        DeepSeekLlmProvider provider = provider(properties);
        List<String> finishes = new ArrayList<>();
        provider.stream(List.of(LlmTurn.user("问题")), new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
            }

            @Override
            public void onFinish(String finishReason) {
                finishes.add(finishReason);
            }

            @Override
            public void onError(LlmException exception) {
            }
        });

        await(() -> !finishes.isEmpty(), 3000);
        assertThat(requestBodies.get(0)).doesNotContain("\"thinking\"");
    }

    @Test
    void streamMapsHttpError() {
        responseStatus = 429;
        responseBody = "{\"error\":{\"message\":\"rate limited\"}}";
        DeepSeekLlmProvider provider = provider(properties(3000));
        List<LlmException> errors = new ArrayList<>();

        provider.stream(List.of(LlmTurn.user("问题")), new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
            }

            @Override
            public void onFinish(String finishReason) {
            }

            @Override
            public void onError(LlmException exception) {
                errors.add(exception);
            }
        });

        await(() -> !errors.isEmpty(), 3000);
        assertThat(errors).hasSize(1);
        assertThat(errors.get(0).kind()).isEqualTo("HTTP_429");
    }

    @Test
    void llmServiceRetriesTransientErrors() {
        responseStatus = 500;
        responseBody = "{\"error\":{\"message\":\"internal\"}}";
        LlmProperties properties = properties(2000);
        properties.setMaxRetries(2);
        properties.setRetryBackoffMs(60);
        LlmService service = new LlmService(provider(properties), properties);
        // 前两次 500，第三次由后台线程切换为成功
        Thread flipper = new Thread(() -> {
            sleep(100);
            responseStatus = 200;
            responseBody = "{\"choices\":[{\"message\":{\"content\":\"重试成功\"},"
                    + "\"finish_reason\":\"stop\"}],\"model\":\"deepseek-chat\"}";
        });
        flipper.start();

        LlmReply reply = service.chat(List.of(LlmTurn.user("问题")));

        assertThat(reply.content()).isEqualTo("重试成功");
        assertThat(requests.get()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void llmServiceDoesNotRetryUnauthorized() {
        responseStatus = 401;
        LlmProperties properties = properties(2000);
        properties.setMaxRetries(3);
        LlmService service = new LlmService(provider(properties), properties);

        assertThatThrownBy(() -> service.chat(List.of(LlmTurn.user("问题"))))
                .isInstanceOf(LlmException.class)
                .extracting(ex -> ((LlmException) ex).kind())
                .isEqualTo("UNAUTHORIZED");
        assertThat(requests.get()).isEqualTo(1);
    }

    private void await(java.util.function.BooleanSupplier condition, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline && !condition.getAsBoolean()) {
            sleep(20);
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
