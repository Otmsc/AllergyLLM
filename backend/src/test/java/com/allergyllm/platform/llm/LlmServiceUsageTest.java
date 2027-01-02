package com.allergyllm.platform.llm;

import com.allergyllm.platform.mapper.AiLlmUsageMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DEC-069 阶段四：LlmService 用量落库。
 * 关键约束：流式回调发生在 llm-stream 线程，上下文必须在调用线程捕获；
 * 落库失败不能影响正常回答；旧两参构造器保持可用（不记录）。
 */
class LlmServiceUsageTest {

    private final LlmProvider provider = Mockito.mock(LlmProvider.class);
    private final AiLlmUsageMapper mapper = Mockito.mock(AiLlmUsageMapper.class);
    private final LlmProperties properties = new LlmProperties();
    private final LlmService service = new LlmService(provider, properties, new LlmUsageRecorder(mapper));

    @AfterEach
    void clearContext() {
        LlmUsageContext.clear();
    }

    @Test
    void chatRecordsUsageWithContext() {
        when(provider.name()).thenReturn("DEEPSEEK");
        when(provider.chat(any())).thenReturn(
                new LlmReply("ok", "stop", "deepseek-chat", new LlmUsage(10, 20, 30)));
        LlmUsageContext.set(7L, 42L, "AGENT");

        LlmReply reply = service.chat(List.of(LlmTurn.user("q")));

        assertThat(reply.content()).isEqualTo("ok");
        ArgumentCaptor<AiLlmUsage> captor = ArgumentCaptor.forClass(AiLlmUsage.class);
        verify(mapper).insert(captor.capture());
        AiLlmUsage row = captor.getValue();
        assertThat(row.getUserId()).isEqualTo(7L);
        assertThat(row.getConversationId()).isEqualTo(42L);
        assertThat(row.getPurpose()).isEqualTo("AGENT");
        assertThat(row.getProvider()).isEqualTo("DEEPSEEK");
        assertThat(row.getModel()).isEqualTo("deepseek-chat");
        assertThat(row.getPromptTokens()).isEqualTo(10);
        assertThat(row.getCompletionTokens()).isEqualTo(20);
        assertThat(row.getTotalTokens()).isEqualTo(30);
        assertThat(row.getElapsedMs()).isNotNull().isGreaterThanOrEqualTo(0);
        assertThat(row.getFirstTokenMs()).isNull();
        assertThat(row.getCreatedAt()).isNotNull();
    }

    @Test
    void chatWithoutContextRecordsUnknownPurpose() {
        when(provider.name()).thenReturn("DEEPSEEK");
        when(provider.chat(any())).thenReturn(new LlmReply("ok", "stop", "deepseek-chat"));

        service.chat(List.of(LlmTurn.user("q")));

        ArgumentCaptor<AiLlmUsage> captor = ArgumentCaptor.forClass(AiLlmUsage.class);
        verify(mapper).insert(captor.capture());
        assertThat(captor.getValue().getPurpose()).isEqualTo("UNKNOWN");
        assertThat(captor.getValue().getUserId()).isNull();
        assertThat(captor.getValue().getPromptTokens()).isNull();
    }

    @Test
    void streamCapturesContextAtCallTimeAndRecordsOnFinish() {
        when(provider.available()).thenReturn(true);
        when(provider.name()).thenReturn("DEEPSEEK");
        when(provider.model()).thenReturn("deepseek-chat");
        AtomicReference<LlmProvider.StreamSink> sinkRef = new AtomicReference<>();
        when(provider.stream(any(), any())).thenAnswer(invocation -> {
            sinkRef.set(invocation.getArgument(1));
            return StreamHandle.none();
        });
        LlmUsageContext.set(7L, 42L, "AGENT_STREAM");

        service.stream(List.of(LlmTurn.user("q")), noopSink());
        // HTTP 线程在流式完成前已清理上下文：记录仍必须使用调用时捕获的上下文
        LlmUsageContext.clear();
        sinkRef.get().onDelta("x");
        sinkRef.get().onUsage(new LlmUsage(5, 6, 11));
        sinkRef.get().onFinish("stop");

        ArgumentCaptor<AiLlmUsage> captor = ArgumentCaptor.forClass(AiLlmUsage.class);
        verify(mapper).insert(captor.capture());
        AiLlmUsage row = captor.getValue();
        assertThat(row.getUserId()).isEqualTo(7L);
        assertThat(row.getConversationId()).isEqualTo(42L);
        assertThat(row.getPurpose()).isEqualTo("AGENT_STREAM");
        assertThat(row.getTotalTokens()).isEqualTo(11);
        assertThat(row.getFirstTokenMs()).isNotNull();
    }

    @Test
    void streamErrorDoesNotRecordUsage() {
        when(provider.available()).thenReturn(true);
        AtomicReference<LlmProvider.StreamSink> sinkRef = new AtomicReference<>();
        when(provider.stream(any(), any())).thenAnswer(invocation -> {
            sinkRef.set(invocation.getArgument(1));
            return StreamHandle.none();
        });
        LlmUsageContext.set(7L, 42L, "AGENT_STREAM");
        service.stream(List.of(LlmTurn.user("q")), noopSink());
        sinkRef.get().onError(new LlmException("NETWORK", "连接失败"));
        verify(mapper, never()).insert(any(AiLlmUsage.class));
    }

    @Test
    void streamForwardsAllCallbacksToOriginalSink() {
        when(provider.available()).thenReturn(true);
        AtomicReference<LlmProvider.StreamSink> sinkRef = new AtomicReference<>();
        when(provider.stream(any(), any())).thenAnswer(invocation -> {
            sinkRef.set(invocation.getArgument(1));
            return StreamHandle.none();
        });
        StringBuilder deltas = new StringBuilder();
        AtomicReference<String> finish = new AtomicReference<>();
        AtomicReference<LlmUsage> usage = new AtomicReference<>();
        service.stream(List.of(LlmTurn.user("q")), new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
                deltas.append(text);
            }

            @Override
            public void onFinish(String finishReason) {
                finish.set(finishReason);
            }

            @Override
            public void onError(LlmException exception) {
            }

            @Override
            public void onUsage(LlmUsage received) {
                usage.set(received);
            }
        });
        sinkRef.get().onDelta("你");
        sinkRef.get().onUsage(new LlmUsage(1, 2, 3));
        sinkRef.get().onFinish("stop");
        assertThat(deltas.toString()).isEqualTo("你");
        assertThat(finish.get()).isEqualTo("stop");
        assertThat(usage.get().totalTokens()).isEqualTo(3);
    }

    @Test
    void legacyTwoArgConstructorStillWorks() {
        when(provider.chat(any())).thenReturn(new LlmReply("ok", "stop", "deepseek-chat"));
        LlmService legacy = new LlmService(provider, properties);
        assertThat(legacy.chat(List.of(LlmTurn.user("q"))).content()).isEqualTo("ok");
        verify(mapper, never()).insert(any(AiLlmUsage.class));
    }

    @Test
    void insertFailureDoesNotBreakChat() {
        when(provider.name()).thenReturn("DEEPSEEK");
        when(provider.chat(any())).thenReturn(new LlmReply("ok", "stop", "deepseek-chat"));
        when(mapper.insert(any(AiLlmUsage.class))).thenThrow(new RuntimeException("db down"));
        assertThat(service.chat(List.of(LlmTurn.user("q"))).content()).isEqualTo("ok");
    }

    private LlmProvider.StreamSink noopSink() {
        return new LlmProvider.StreamSink() {
            @Override
            public void onDelta(String text) {
            }

            @Override
            public void onFinish(String finishReason) {
            }

            @Override
            public void onError(LlmException exception) {
            }
        };
    }
}
