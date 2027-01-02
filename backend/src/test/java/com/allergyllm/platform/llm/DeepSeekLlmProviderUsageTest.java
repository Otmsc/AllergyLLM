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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DEC-069 阶段四：DeepSeek Provider 的 token 用量解析。
 * 非流式解析 usage 字段；流式必须携带 stream_options.include_usage 并把 usage chunk 回调给 sink。
 */
class DeepSeekLlmProviderUsageTest {

    private HttpServer server;
    private int port;
    private final List<String> requestBodies = new CopyOnWriteArrayList<>();
    private volatile String responseBody = "{\"choices\":[{\"message\":{\"content\":\"回答内容\"},"
            + "\"finish_reason\":\"stop\"}],\"model\":\"deepseek-chat\"}";
    private volatile String ssePayload = "";

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requestBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = !ssePayload.isEmpty()
                    ? ssePayload.getBytes(StandardCharsets.UTF_8)
                    : responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(200, body.length);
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

    private DeepSeekLlmProvider provider() {
        LlmProperties properties = new LlmProperties();
        properties.setBaseUrl("http://127.0.0.1:" + port + "/v1");
        properties.setApiKey("test-key");
        properties.setModel("deepseek-chat");
        properties.setTimeoutMs(2000);
        properties.setConnectTimeoutMs(1000);
        properties.setStreamReadTimeoutMs(2000);
        return new DeepSeekLlmProvider(properties, new ObjectMapper());
    }

    @Test
    void chatParsesUsageTokens() {
        responseBody = "{\"choices\":[{\"message\":{\"content\":\"回答\"},\"finish_reason\":\"stop\"}],"
                + "\"model\":\"deepseek-chat\","
                + "\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":34,\"total_tokens\":46}}";
        LlmReply reply = provider().chat(List.of(LlmTurn.user("问题")));
        assertThat(reply.usage()).isNotNull();
        assertThat(reply.usage().promptTokens()).isEqualTo(12);
        assertThat(reply.usage().completionTokens()).isEqualTo(34);
        assertThat(reply.usage().totalTokens()).isEqualTo(46);
    }

    @Test
    void chatWithoutUsageReturnsNullUsage() {
        LlmReply reply = provider().chat(List.of(LlmTurn.user("问题")));
        assertThat(reply.content()).isEqualTo("回答内容");
        assertThat(reply.usage()).isNull();
    }

    @Test
    void streamRequestsIncludeUsageAndDeliversUsageChunk() throws Exception {
        ssePayload = "data: {\"choices\":[{\"delta\":{\"content\":\"你\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{\"content\":\"好\"},\"finish_reason\":null}]}\n\n"
                + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":6,\"total_tokens\":11}}\n\n"
                + "data: [DONE]\n\n";
        List<String> deltas = new CopyOnWriteArrayList<>();
        AtomicReference<LlmUsage> usageRef = new AtomicReference<>();
        AtomicReference<String> finishRef = new AtomicReference<>();
        CountDownLatch finished = new CountDownLatch(1);
        provider().stream(List.of(LlmTurn.user("问题")), new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
                deltas.add(text);
            }

            @Override
            public void onFinish(String finishReason) {
                finishRef.set(finishReason);
                finished.countDown();
            }

            @Override
            public void onError(LlmException exception) {
                finished.countDown();
            }

            @Override
            public void onUsage(LlmUsage usage) {
                usageRef.set(usage);
            }
        });
        assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(requestBodies.get(0)).contains("stream_options").contains("\"include_usage\":true");
        assertThat(deltas).containsExactly("你", "好");
        assertThat(finishRef.get()).isEqualTo("stop");
        assertThat(usageRef.get()).isNotNull();
        assertThat(usageRef.get().totalTokens()).isEqualTo(11);
    }
}
