package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.allergyllm.platform.conversation.AiConversation;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.llm.AiLlmUsage;
import com.allergyllm.platform.mapper.AiConversationMapper;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import com.allergyllm.platform.mapper.AiLlmUsageMapper;
import com.allergyllm.platform.mapper.AiToolCallLogMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiAuditCleanupServiceTest {

    @Mock(lenient = true) private AiConversationMapper conversationMapper;
    @Mock(lenient = true) private AiConversationMessageMapper messageMapper;
    @Mock(lenient = true) private AiToolCallLogMapper toolCallLogMapper;
    @Mock(lenient = true) private AiLlmUsageMapper llmUsageMapper;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(
                new MybatisConfiguration(), "ai-audit-cleanup-test");
        TableInfoHelper.initTableInfo(assistant, AiConversation.class);
        TableInfoHelper.initTableInfo(assistant, AiConversationMessage.class);
        TableInfoHelper.initTableInfo(assistant, AiToolCallLog.class);
        TableInfoHelper.initTableInfo(assistant, AiLlmUsage.class);
    }

    private AiAuditCleanupService service(int retentionDays, boolean enabled) {
        return new AiAuditCleanupService(conversationMapper, messageMapper, toolCallLogMapper, llmUsageMapper,
                retentionDays, enabled);
    }

    @Test
    void cleanupDeletesExpiredRowsAcrossFourTables() {
        when(toolCallLogMapper.delete(any())).thenReturn(7);
        when(messageMapper.delete(any())).thenReturn(12);
        when(conversationMapper.delete(any())).thenReturn(3);
        when(llmUsageMapper.delete(any())).thenReturn(9);

        AiAuditCleanupService.CleanupResult result = service(90, true).cleanup(90);

        assertThat(result.retentionDays()).isEqualTo(90);
        assertThat(result.toolLogs()).isEqualTo(7);
        assertThat(result.messages()).isEqualTo(12);
        assertThat(result.conversations()).isEqualTo(3);
        assertThat(result.usageRows()).isEqualTo(9);
        assertThat(result.cutoff()).isBefore(java.time.LocalDateTime.now());
        verify(toolCallLogMapper).delete(any());
        verify(messageMapper).delete(any());
        verify(conversationMapper).delete(any());
        verify(llmUsageMapper).delete(any());
    }

    @Test
    void cleanupClampsDaysToAtLeastOne() {
        AiAuditCleanupService.CleanupResult result = service(90, true).cleanup(0);
        assertThat(result.retentionDays()).isEqualTo(1);
    }

    @Test
    void constructorClampsRetentionDays() {
        assertThat(service(0, true).getRetentionDays()).isEqualTo(1);
        assertThat(service(30, false).isCleanupEnabled()).isFalse();
    }

    @Test
    void scheduledCleanupSkipsWhenDisabled() {
        service(90, false).scheduledCleanup();
        verify(toolCallLogMapper, never()).delete(any());
        verify(messageMapper, never()).delete(any());
        verify(conversationMapper, never()).delete(any());
        verify(llmUsageMapper, never()).delete(any());
    }

    @Test
    void scheduledCleanupRunsWhenEnabled() {
        service(90, true).scheduledCleanup();
        verify(toolCallLogMapper).delete(any());
        verify(messageMapper).delete(any());
        verify(conversationMapper).delete(any());
        verify(llmUsageMapper).delete(any());
    }
}
