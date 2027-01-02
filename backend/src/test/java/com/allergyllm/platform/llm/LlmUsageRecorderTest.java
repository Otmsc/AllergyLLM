package com.allergyllm.platform.llm;

import com.allergyllm.platform.mapper.AiLlmUsageMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DEC-069 阶段四：用量记录器容错。审计落库属于旁路能力，任何失败都不得影响问答主链路。
 */
class LlmUsageRecorderTest {

    @Test
    void disabledRecorderIsNoop() {
        assertThatCode(() -> LlmUsageRecorder.disabled().record(
                new LlmUsageContext.Context(1L, 2L, "AGENT"), "DEEPSEEK", "deepseek-chat",
                new LlmUsage(1, 2, 3), null, 100)).doesNotThrowAnyException();
    }

    @Test
    void nullUsageStillRecordsElapsed() {
        AiLlmUsageMapper mapper = Mockito.mock(AiLlmUsageMapper.class);
        new LlmUsageRecorder(mapper).record(new LlmUsageContext.Context(1L, 2L, "CHAT"),
                "DEEPSEEK", "deepseek-chat", null, null, 123);
        ArgumentCaptor<AiLlmUsage> captor = ArgumentCaptor.forClass(AiLlmUsage.class);
        verify(mapper).insert(captor.capture());
        assertThat(captor.getValue().getElapsedMs()).isEqualTo(123);
        assertThat(captor.getValue().getPromptTokens()).isNull();
        assertThat(captor.getValue().getTotalTokens()).isNull();
    }

    @Test
    void nullContextUsesUnknownPurpose() {
        AiLlmUsageMapper mapper = Mockito.mock(AiLlmUsageMapper.class);
        new LlmUsageRecorder(mapper).record(null, "DEEPSEEK", "deepseek-chat",
                new LlmUsage(1, 2, 3), 5L, 100);
        ArgumentCaptor<AiLlmUsage> captor = ArgumentCaptor.forClass(AiLlmUsage.class);
        verify(mapper).insert(captor.capture());
        assertThat(captor.getValue().getPurpose()).isEqualTo("UNKNOWN");
        assertThat(captor.getValue().getUserId()).isNull();
        assertThat(captor.getValue().getFirstTokenMs()).isEqualTo(5L);
    }

    @Test
    void insertFailureIsSwallowed() {
        AiLlmUsageMapper mapper = Mockito.mock(AiLlmUsageMapper.class);
        when(mapper.insert(any(AiLlmUsage.class))).thenThrow(new RuntimeException("db down"));
        assertThatCode(() -> new LlmUsageRecorder(mapper).record(
                new LlmUsageContext.Context(1L, 2L, "AGENT"), "DEEPSEEK", "deepseek-chat",
                new LlmUsage(1, 2, 3), null, 100)).doesNotThrowAnyException();
    }
}
