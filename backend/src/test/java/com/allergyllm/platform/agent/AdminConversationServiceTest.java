package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.conversation.AiConversation;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.mapper.AiConversationMapper;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminConversationServiceTest {

    @Mock(lenient = true) private AiConversationMapper conversationMapper;
    @Mock(lenient = true) private AiConversationMessageMapper messageMapper;
    @Mock(lenient = true) private SysUserMapper userMapper;
    @Mock(lenient = true) private ToolAuditService toolAuditService;

    private AdminConversationService service;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(
                new MybatisConfiguration(), "admin-conversation-test");
        TableInfoHelper.initTableInfo(assistant, AiConversation.class);
        TableInfoHelper.initTableInfo(assistant, AiConversationMessage.class);
        TableInfoHelper.initTableInfo(assistant, SysUser.class);
    }

    @BeforeEach
    void setUp() {
        service = new AdminConversationService(conversationMapper, messageMapper, userMapper,
                toolAuditService, new ObjectMapper());
    }

    private AiConversation conversation(long id, long userId) {
        AiConversation row = new AiConversation();
        row.setConversationId(id);
        row.setUserId(userId);
        row.setTitle("芒果有哪些过敏原");
        row.setMessageCount(2);
        row.setRecordStatus(1);
        row.setCreatedAt(LocalDateTime.of(2026, 12, 1, 10, 0));
        row.setUpdatedAt(LocalDateTime.of(2026, 12, 1, 10, 5));
        return row;
    }

    @Test
    void listJoinsUsername() {
        Page<AiConversation> page = new Page<>(1, 20);
        page.setRecords(List.of(conversation(5L, 9L)));
        page.setTotal(1);
        when(conversationMapper.selectPage(any(), any())).thenReturn(page);
        SysUser user = new SysUser();
        user.setUserId(9L);
        user.setUsername("tom");
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user));

        PageView<AdminConversationService.ConversationAuditView> result = service.list(null, 1, 20);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).username()).isEqualTo("tom");
        assertThat(result.items().get(0).title()).isEqualTo("芒果有哪些过敏原");
    }

    @Test
    void listFiltersByUsernameAndReturnsEmptyWhenNoMatch() {
        when(userMapper.selectList(any())).thenReturn(List.of());

        PageView<AdminConversationService.ConversationAuditView> result = service.list("不存在", 1, 20);

        assertThat(result.total()).isZero();
        assertThat(result.items()).isEmpty();
        verify(conversationMapper, never()).selectPage(any(), any());
    }


    @Test
    void listFiltersByUserIdExactly() {
        Page<AiConversation> page = new Page<>(1, 20);
        page.setRecords(List.of());
        page.setTotal(0);
        when(conversationMapper.selectPage(any(), any())).thenReturn(page);

        PageView<AdminConversationService.ConversationAuditView> result = service.list(null, 9L, 1, 20);

        assertThat(result.total()).isZero();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<AiConversation>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(conversationMapper).selectPage(any(), captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("user_id");
        verify(userMapper, never()).selectList(any());
    }

    @Test
    void messagesParseEvidenceToolCallsAndSource() {
        when(conversationMapper.selectById(5L)).thenReturn(conversation(5L, 9L));
        AiConversationMessage message = new AiConversationMessage();
        message.setMessageId(11L);
        message.setConversationId(5L);
        message.setRole("ASSISTANT");
        message.setContent("芒果过敏科普。");
        message.setAnswerSource("EXTERNAL_AUGMENTED");
        message.setWarning("AI 回答仅用于用药信息整理，不构成诊断或处方。");
        message.setEvidenceJson("[{\"type\":\"EXTERNAL\",\"title\":\"芒果过敏科普\","
                + "\"sourceName\":\"example.com\",\"sourceType\":\"WEB\","
                + "\"reviewStatus\":\"UNVERIFIED\",\"formal\":false,"
                + "\"url\":\"https://example.com/mango\",\"snippet\":\"片段\"}]");
        message.setToolCallsJson("[{\"toolName\":\"KNOWLEDGE_SEARCH\",\"status\":\"SUCCESS\","
                + "\"durationMs\":12}]");
        message.setRecordStatus(1);
        message.setCreatedAt(LocalDateTime.of(2026, 12, 1, 10, 1));
        Page<AiConversationMessage> page = new Page<>(1, 200);
        page.setRecords(List.of(message));
        page.setTotal(1);
        when(messageMapper.selectPage(any(), any())).thenReturn(page);

        PageView<AdminConversationService.MessageAuditView> result = service.messages(5L, 1, 200);

        AdminConversationService.MessageAuditView view = result.items().get(0);
        assertThat(view.answerSource()).isEqualTo("EXTERNAL_AUGMENTED");
        assertThat(view.evidence()).hasSize(1);
        assertThat(view.evidence().get(0).title()).isEqualTo("芒果过敏科普");
        assertThat(view.evidence().get(0).reviewStatus()).isEqualTo("UNVERIFIED");
        assertThat(view.toolCalls()).hasSize(1);
        assertThat(view.toolCalls().get(0).toolName()).isEqualTo("KNOWLEDGE_SEARCH");
        assertThat(view.warning()).contains("不构成诊断或处方");
    }

    @Test
    void messagesUnknownConversationThrowsNotFound() {
        when(conversationMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.messages(404L, 1, 200))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("会话不存在");
    }

    @Test
    void toolsDelegatesToAuditService() {
        PageView<ToolAuditService.AuditView> expected = new PageView<>(0, 1, 50, List.of());
        when(toolAuditService.listByConversation(5L, 1, 50)).thenReturn(expected);
        assertThat(service.tools(5L, 1, 50)).isSameAs(expected);
    }
}
