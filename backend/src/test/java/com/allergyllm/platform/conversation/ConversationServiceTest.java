package com.allergyllm.platform.conversation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.llm.LlmTurn;
import com.allergyllm.platform.mapper.AiConversationMapper;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConversationServiceTest {

    @Mock
    private AiConversationMapper conversationMapper;
    @Mock
    private AiConversationMessageMapper messageMapper;

    private ConversationService service;

    @BeforeEach
    void setUp() {
        service = new ConversationService(conversationMapper, messageMapper, new ObjectMapper());
    }

    @Test
    void ownershipEnforcedWithNotFound() {
        AiConversation conversation = conversation(10L, 1L, 1);

        when(conversationMapper.selectById(10L)).thenReturn(conversation);

        assertThatThrownBy(() -> service.requireOwned(2L, 10L))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void endedConversationRejected() {
        AiConversation conversation = conversation(10L, 1L, 0);

        when(conversationMapper.selectById(10L)).thenReturn(conversation);

        assertThatThrownBy(() -> service.requireOwned(1L, 10L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已结束");
    }

    @Test
    void contextTurnsTruncateAndLimit() {
        when(messageMapper.selectList(any())).thenReturn(messages());

        List<LlmTurn> turns = service.contextTurns(1L);

        assertThat(turns).hasSize(8);
        assertThat(turns.get(0).role()).isEqualTo("user");
        assertThat(turns.get(0).content()).hasSize(ConversationService.MAX_CONTEXT_CHARS);
    }

    @Test
    void appendIncrementsMessageCount() {
        AiConversation conversation = conversation(1L, 1L, 1);
        conversation.setMessageCount(3);
        when(conversationMapper.selectById(1L)).thenReturn(conversation);

        AiConversationMessage message = new AiConversationMessage();
        message.setRole("USER");
        message.setContent("问题");
        service.append(1L, message);

        ArgumentCaptor<AiConversation> captor = ArgumentCaptor.forClass(AiConversation.class);
        verify(conversationMapper).updateById(captor.capture());
        assertThat(captor.getValue().getMessageCount()).isEqualTo(4);
    }

    private List<AiConversationMessage> messages() {
        java.util.ArrayList<AiConversationMessage> list = new java.util.ArrayList<>();
        // 模拟数据库按 message_id DESC 返回
        for (int i = 0; i < 8; i++) {
            AiConversationMessage message = new AiConversationMessage();
            message.setMessageId(108L - i);
            message.setConversationId(1L);
            message.setRole(i % 2 == 0 ? "ASSISTANT" : "USER");
            message.setContent("内容".repeat(300));
            message.setRecordStatus(1);
            list.add(message);
        }
        return list;
    }

    private AiConversation conversation(Long id, Long userId, int status) {
        AiConversation conversation = new AiConversation();
        conversation.setConversationId(id);
        conversation.setUserId(userId);
        conversation.setRecordStatus(status);
        conversation.setMessageCount(0);
        return conversation;
    }
}
