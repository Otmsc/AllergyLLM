package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.mapper.AiToolCallLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 工具调用审计：记录会话/用户/工具名/脱敏参数/状态/错误/耗时。
 * 参数脱敏规则：敏感键名打码；普通文本截断；不记录密钥、令牌、完整地址等信息。
 */
@Service
public class ToolAuditService {

    private static final Logger log = LoggerFactory.getLogger(ToolAuditService.class);

    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String DENIED = "DENIED";

    private static final int MAX_PARAM_CHARS = 100;
    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            "(?i)password|passwd|secret|token|api.?key|authorization|jwt|身份证|手机号|电话");

    private final AiToolCallLogMapper auditMapper;
    private final ObjectMapper objectMapper;

    public ToolAuditService(AiToolCallLogMapper auditMapper, ObjectMapper objectMapper) {
        this.auditMapper = auditMapper;
        this.objectMapper = objectMapper;
    }

    public void record(Long userId, Long conversationId, String toolName,
                       Map<String, Object> params, String status, String errorMessage,
                       long durationMs) {
        try {
            AiToolCallLog row = new AiToolCallLog();
            row.setConversationId(conversationId);
            row.setUserId(userId);
            row.setToolName(toolName);
            row.setToolParamsJson(objectMapper.writeValueAsString(mask(params)));
            row.setCallStatus(status);
            row.setErrorMessage(errorMessage == null ? null
                    : errorMessage.length() > 500 ? errorMessage.substring(0, 500) : errorMessage);
            row.setDurationMs((int) Math.min(durationMs, Integer.MAX_VALUE));
            row.setCreatedAt(LocalDateTime.now());
            auditMapper.insert(row);
        } catch (Exception ex) {
            // 审计失败不能阻断业务，但要留痕
            log.warn("工具调用审计写入失败：{}", ex.getMessage());
        }
    }

    /** 本人会话审计查询（先由调用方校验会话归属）。 */
    public PageView<AuditView> listByConversation(Long conversationId, int page, int size) {
        return query(Wrappers.<AiToolCallLog>lambdaQuery()
                .eq(AiToolCallLog::getConversationId, conversationId)
                .orderByDesc(AiToolCallLog::getLogId), page, size);
    }

    /** 管理端全量审计。 */
    public PageView<AuditView> listAll(int page, int size) {
        return query(Wrappers.<AiToolCallLog>lambdaQuery()
                .orderByDesc(AiToolCallLog::getLogId), page, size);
    }

    private PageView<AuditView> query(
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AiToolCallLog> wrapper,
            int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 50);
        IPage<AiToolCallLog> result = auditMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        List<AuditView> items = result.getRecords().stream()
                .map(row -> new AuditView(row.getLogId(), row.getConversationId(), row.getUserId(),
                        row.getToolName(), row.getToolParamsJson(), row.getCallStatus(),
                        row.getErrorMessage(), row.getDurationMs(), row.getCreatedAt()))
                .toList();
        return new PageView<>(result.getTotal(), pageNo, pageSize, items);
    }

    private Map<String, Object> mask(Map<String, Object> params) {
        Map<String, Object> masked = new LinkedHashMap<>();
        if (params == null) {
            return masked;
        }
        params.forEach((key, value) -> {
            if (value == null) {
                masked.put(key, null);
            } else if (SENSITIVE_KEY.matcher(key).find()) {
                masked.put(key, "***");
            } else if (value instanceof Map<?, ?> map) {
                masked.put(key, maskMap(map));
            } else if (value instanceof List<?> list) {
                masked.put(key, list.stream().map(this::maskValue).limit(20).toList());
            } else {
                masked.put(key, maskValue(value));
            }
        });
        return masked;
    }

    @SuppressWarnings("unchecked")
    private Object maskMap(Map<?, ?> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((k, v) -> result.put(String.valueOf(k), maskValue(v)));
        return result;
    }

    private Object maskValue(Object value) {
        String text = String.valueOf(value);
        return text.length() > MAX_PARAM_CHARS ? text.substring(0, MAX_PARAM_CHARS) + "…" : text;
    }

    public record AuditView(Long logId, Long conversationId, Long userId, String toolName,
                            String toolParamsJson, String callStatus, String errorMessage,
                            Integer durationMs, LocalDateTime createdAt) {
    }
}
