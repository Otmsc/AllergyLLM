package com.allergyllm.platform.conversation;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.conversation.dto.ConversationViews;
import com.allergyllm.platform.llm.LlmTurn;
import com.allergyllm.platform.mapper.AiConversationMapper;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * AI 会话管理：会话与消息只与创建者绑定；所有读取/删除先校验归属，
 * 越权访问统一返回 404（不泄露会话存在性）。
 */
@Service
public class ConversationService {

    public static final int MAX_PAGE_SIZE = 50;
    public static final int MAX_CONTEXT_MESSAGES = 8;
    public static final int MAX_CONTEXT_CHARS = 400;
    private static final int MAX_TITLE_LENGTH = 120;

    private final AiConversationMapper conversationMapper;
    private final AiConversationMessageMapper messageMapper;
    private final ObjectMapper objectMapper;

    public ConversationService(AiConversationMapper conversationMapper,
                               AiConversationMessageMapper messageMapper, ObjectMapper objectMapper) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.objectMapper = objectMapper;
    }

    public ConversationViews.ConversationView create(Long userId, String title) {
        AiConversation conversation = new AiConversation();
        conversation.setUserId(userId);
        conversation.setTitle(normalizeTitle(title));
        conversation.setRecordStatus(1);
        conversation.setMessageCount(0);
        conversationMapper.insert(conversation);
        return toView(conversation);
    }

    public PageView<ConversationViews.ConversationView> list(Long userId, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        IPage<AiConversation> result = conversationMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<AiConversation>lambdaQuery()
                        .eq(AiConversation::getUserId, userId)
                        .eq(AiConversation::getRecordStatus, 1)
                        .orderByDesc(AiConversation::getUpdatedAt));
        return new PageView<>(result.getTotal(), pageNo, pageSize,
                result.getRecords().stream().map(this::toView).toList());
    }

    public PageView<ConversationViews.MessageView> messages(Long userId, Long conversationId,
                                                             int page, int size) {
        AiConversation conversation = requireOwned(userId, conversationId);
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        IPage<AiConversationMessage> result = messageMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<AiConversationMessage>lambdaQuery()
                        .eq(AiConversationMessage::getConversationId, conversation.getConversationId())
                        .eq(AiConversationMessage::getRecordStatus, 1)
                        .orderByAsc(AiConversationMessage::getMessageId));
        return new PageView<>(result.getTotal(), pageNo, pageSize,
                result.getRecords().stream().map(this::toView).toList());
    }

    public void end(Long userId, Long conversationId) {
        AiConversation conversation = requireOwned(userId, conversationId);
        conversation.setRecordStatus(0);
        conversationMapper.updateById(conversation);
    }

    /** 历史消息按时间正序返回，供模型上下文使用；每轮截断并限制轮数。 */
    public List<LlmTurn> contextTurns(Long conversationId) {
        if (conversationId == null) {
            return List.of();
        }
        List<AiConversationMessage> recent = messageMapper.selectList(
                Wrappers.<AiConversationMessage>lambdaQuery()
                        .eq(AiConversationMessage::getConversationId, conversationId)
                        .eq(AiConversationMessage::getRecordStatus, 1)
                        .orderByDesc(AiConversationMessage::getMessageId)
                        .last("LIMIT " + MAX_CONTEXT_MESSAGES));
        List<LlmTurn> turns = new ArrayList<>(recent.size());
        for (int i = recent.size() - 1; i >= 0; i--) {
            AiConversationMessage message = recent.get(i);
            turns.add(new LlmTurn("USER".equals(message.getRole()) ? "user" : "assistant",
                    truncate(message.getContent(), MAX_CONTEXT_CHARS)));
        }
        return turns;
    }

    /**
     * DEC-076：上一条助手回复是否携带成功的草稿工具（确认写入的紧邻性校验）。
     * 防止旧草稿跨话题后被一句孤立的肯定词触发写入。
     */
    public boolean lastAssistantHasDraftTool(Long userId, Long conversationId) {
        if (conversationId == null) {
            return false;
        }
        requireOwned(userId, conversationId);
        List<AiConversationMessage> last = messageMapper.selectList(
                Wrappers.<AiConversationMessage>lambdaQuery()
                        .eq(AiConversationMessage::getConversationId, conversationId)
                        .eq(AiConversationMessage::getRole, "ASSISTANT")
                        .eq(AiConversationMessage::getRecordStatus, 1)
                        .orderByDesc(AiConversationMessage::getMessageId)
                        .last("LIMIT 1"));
        if (last.isEmpty()) {
            return false;
        }
        String json = last.get(0).getToolCallsJson();
        return json != null
                && (json.contains("\"toolName\":\"MEDICATION_DRAFT\"") || json.contains("\"toolName\":\"REACTION_DRAFT\""))
                && json.contains("\"status\":\"SUCCESS\"");
    }

    public void append(Long conversationId, AiConversationMessage message) {
        message.setConversationId(conversationId);
        message.setRecordStatus(1);
        if (message.getCreatedAt() == null) {
            message.setCreatedAt(LocalDateTime.now());
        }
        messageMapper.insert(message);
        AiConversation conversation = conversationMapper.selectById(conversationId);
        if (conversation != null) {
            conversation.setMessageCount(
                    (conversation.getMessageCount() == null ? 0 : conversation.getMessageCount()) + 1);
            conversationMapper.updateById(conversation);
        }
    }

    public AiConversation requireOwned(Long userId, Long conversationId) {
        AiConversation conversation = conversationId == null ? null
                : conversationMapper.selectById(conversationId);
        if (conversation == null || conversation.getRecordStatus() == null
                || conversation.getRecordStatus() != 1
                || !conversation.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在或已结束");
        }
        return conversation;
    }

    public void setTitleFromFirstMessage(Long conversationId, String content) {
        AiConversation conversation = conversationMapper.selectById(conversationId);
        if (conversation != null && (conversation.getTitle() == null
                || conversation.getTitle().isBlank())) {
            conversation.setTitle(normalizeTitle(content));
            conversationMapper.updateById(conversation);
        }
    }

    private ConversationViews.ConversationView toView(AiConversation conversation) {
        return new ConversationViews.ConversationView(conversation.getConversationId(),
                conversation.getTitle(), conversation.getMessageCount(), conversation.getRecordStatus(),
                conversation.getCreatedAt(), conversation.getUpdatedAt());
    }

    private ConversationViews.MessageView toView(AiConversationMessage message) {
        return new ConversationViews.MessageView(message.getMessageId(), message.getRole(),
                message.getContent(), readList(message.getCitationsJson(),
                new TypeReference<List<ConversationViews.CitationView>>() {
                }), readList(message.getRelatedDrugsJson(),
                new TypeReference<List<ConversationViews.RelatedDrugView>>() {
                }), readValue(message.getRiskResultJson(), ConversationViews.RiskResultView.class),
                readValue(message.getRiskDetailsJson(), ConversationViews.RiskDetailsView.class),
                readList(message.getEvidenceJson(),
                        new TypeReference<List<ConversationViews.EvidenceView>>() {
                        }),
                message.getWarning(), message.getEvidenceStatus(), message.getLlmProvider(),
                message.getLlmModel(), message.getFallback() != null && message.getFallback() == 1,
                message.getAnswerSource(),
                readValue(message.getClarifyJson(), com.allergyllm.platform.symptom.dto.SymptomClarifyView.class),
                message.getReasoningContent(),
                message.getCreatedAt());
    }

    private <T> List<T> readList(String json, TypeReference<List<T>> type) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private <T> T readValue(String json, Class<T> type) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception ex) {
            return null;
        }
    }

    public String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("快照序列化失败", ex);
        }
    }

    private String normalizeTitle(String title) {
        if (title == null || title.isBlank()) {
            return null;
        }
        return truncate(title.trim(), MAX_TITLE_LENGTH);
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
