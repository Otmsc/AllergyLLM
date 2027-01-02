package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.agent.dto.AgentViews;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.conversation.AiConversation;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.conversation.dto.ConversationViews;
import com.allergyllm.platform.mapper.AiConversationMapper;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import com.allergyllm.platform.mapper.SysUserMapper;
import com.allergyllm.platform.user.SysUser;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 管理端 AI 对话审计（只读）：会话分页（含用户名）、消息回读（含证据/工具调用/来源/提示）、
 * 工具调用审计。数据复用既有三张表，不做表结构变更；/api/admin/** 已由安全配置限定 ADMIN。
 */
@Service
public class AdminConversationService {

    private static final int MAX_PAGE_SIZE = 50;

    private final AiConversationMapper conversationMapper;
    private final AiConversationMessageMapper messageMapper;
    private final SysUserMapper userMapper;
    private final ToolAuditService toolAuditService;
    private final ObjectMapper objectMapper;

    public AdminConversationService(AiConversationMapper conversationMapper,
                                    AiConversationMessageMapper messageMapper,
                                    SysUserMapper userMapper,
                                    ToolAuditService toolAuditService,
                                    ObjectMapper objectMapper) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.userMapper = userMapper;
        this.toolAuditService = toolAuditService;
        this.objectMapper = objectMapper;
    }

    /** 会话分页；username 非空时按用户名模糊匹配过滤。审计视角包含已结束会话。 */
    public PageView<ConversationAuditView> list(String username, int page, int size) {
        return list(username, null, page, size);
    }

    /** 会话分页；username 模糊过滤，userId 精确过滤（两者可同时使用）。 */
    public PageView<ConversationAuditView> list(String username, Long userId, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        LambdaQueryWrapper<AiConversation> wrapper = Wrappers.<AiConversation>lambdaQuery();
        if (userId != null) {
            wrapper.eq(AiConversation::getUserId, userId);
        }
        if (username != null && !username.isBlank()) {
            List<Long> userIds = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                            .like(SysUser::getUsername, username.trim()))
                    .stream().map(SysUser::getUserId).toList();
            if (userIds.isEmpty()) {
                return new PageView<>(0, pageNo, pageSize, List.of());
            }
            wrapper.in(AiConversation::getUserId, userIds);
        }
        wrapper.orderByDesc(AiConversation::getUpdatedAt);
        IPage<AiConversation> result = conversationMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        Map<Long, String> names = usernames(result.getRecords());
        List<ConversationAuditView> items = result.getRecords().stream()
                .map(row -> new ConversationAuditView(row.getConversationId(), row.getUserId(),
                        names.get(row.getUserId()), row.getTitle(), row.getMessageCount(),
                        row.getRecordStatus(), row.getCreatedAt(), row.getUpdatedAt()))
                .toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    /** 消息回读：含证据列表（检索了哪些知识）、工具调用摘要、回答来源与完整提示文案。 */
    public PageView<MessageAuditView> messages(Long conversationId, int page, int size) {
        AiConversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 200);
        IPage<AiConversationMessage> result = messageMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<AiConversationMessage>lambdaQuery()
                        .eq(AiConversationMessage::getConversationId, conversationId)
                        .orderByAsc(AiConversationMessage::getMessageId));
        List<MessageAuditView> items = result.getRecords().stream().map(this::toView).toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    /** 会话内工具调用审计（含脱敏检索词、状态、耗时）。 */
    public PageView<ToolAuditService.AuditView> tools(Long conversationId, int page, int size) {
        return toolAuditService.listByConversation(conversationId, page, size);
    }

    private Map<Long, String> usernames(List<AiConversation> rows) {
        List<Long> ids = rows.stream().map(AiConversation::getUserId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getUserId, SysUser::getUsername, (a, b) -> a));
    }

    private MessageAuditView toView(AiConversationMessage message) {
        return new MessageAuditView(message.getMessageId(), message.getRole(), message.getContent(),
                message.getAnswerSource(), message.getEvidenceStatus(), message.getLlmProvider(),
                message.getLlmModel(), message.getFallback() != null && message.getFallback() == 1,
                message.getWarning(),
                readList(message.getEvidenceJson(), new TypeReference<List<ConversationViews.EvidenceView>>() {
                }),
                readList(message.getCitationsJson(), new TypeReference<List<ConversationViews.CitationView>>() {
                }),
                readList(message.getToolCallsJson(), new TypeReference<List<AgentViews.ToolCallView>>() {
                }),
                readValue(message.getRiskResultJson(), ConversationViews.RiskResultView.class),
                message.getRecordStatus(), message.getCreatedAt());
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

    public record ConversationAuditView(Long conversationId, Long userId, String username,
                                        String title, Integer messageCount, Integer recordStatus,
                                        LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record MessageAuditView(Long messageId, String role, String content, String answerSource,
                                   String evidenceStatus, String llmProvider, String llmModel,
                                   boolean fallback, String warning,
                                   List<ConversationViews.EvidenceView> evidence,
                                   List<ConversationViews.CitationView> citations,
                                   List<AgentViews.ToolCallView> toolCalls,
                                   ConversationViews.RiskResultView riskResult,
                                   Integer recordStatus, LocalDateTime createdAt) {
    }
}
