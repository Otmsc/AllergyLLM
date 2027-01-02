package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.conversation.AiConversation;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.llm.AiLlmUsage;
import com.allergyllm.platform.mapper.AiConversationMapper;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import com.allergyllm.platform.mapper.AiLlmUsageMapper;
import com.allergyllm.platform.mapper.AiToolCallLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * AI 对话审计数据定期清理：按保留天数删除超期的会话、消息与工具调用日志。
 * 会话按 updated_at 判断（避免误删仍有新消息的旧会话），消息/日志按 created_at。
 * 保留天数与开关通过环境变量配置；管理端可手动触发同一清理逻辑。
 */
@Service
public class AiAuditCleanupService {

    private static final Logger log = LoggerFactory.getLogger(AiAuditCleanupService.class);

    private final AiConversationMapper conversationMapper;
    private final AiConversationMessageMapper messageMapper;
    private final AiToolCallLogMapper toolCallLogMapper;
    private final AiLlmUsageMapper llmUsageMapper;
    private final int retentionDays;
    private final boolean cleanupEnabled;

    public AiAuditCleanupService(AiConversationMapper conversationMapper,
                                 AiConversationMessageMapper messageMapper,
                                 AiToolCallLogMapper toolCallLogMapper,
                                 AiLlmUsageMapper llmUsageMapper,
                                 @Value("${app.audit.retention-days:90}") int retentionDays,
                                 @Value("${app.audit.cleanup-enabled:true}") boolean cleanupEnabled) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.toolCallLogMapper = toolCallLogMapper;
        this.llmUsageMapper = llmUsageMapper;
        this.retentionDays = Math.max(retentionDays, 1);
        this.cleanupEnabled = cleanupEnabled;
    }

    @Scheduled(cron = "${app.audit.cleanup-cron:0 30 3 * * ?}")
    public void scheduledCleanup() {
        if (!cleanupEnabled) {
            log.info("AI 审计自动清理已关闭（AI_AUDIT_CLEANUP_ENABLED=false），跳过");
            return;
        }
        CleanupResult result = cleanup(retentionDays);
        log.info("AI 审计自动清理完成：会话 {} 条、消息 {} 条、工具日志 {} 条、用量记录 {} 条（保留 {} 天，截止 {}）",
                result.conversations(), result.messages(), result.toolLogs(), result.usageRows(),
                result.retentionDays(), result.cutoff());
    }

    /** 手动/定时共用入口；days 至少为 1，防止误传 0 清空全部审计。 */
    public CleanupResult cleanup(int days) {
        int effective = Math.max(days, 1);
        LocalDateTime cutoff = LocalDateTime.now().minusDays(effective);
        int usageRows = llmUsageMapper.delete(Wrappers.<AiLlmUsage>lambdaQuery()
                .lt(AiLlmUsage::getCreatedAt, cutoff));
        int toolLogs = toolCallLogMapper.delete(Wrappers.<AiToolCallLog>lambdaQuery()
                .lt(AiToolCallLog::getCreatedAt, cutoff));
        int messages = messageMapper.delete(Wrappers.<AiConversationMessage>lambdaQuery()
                .lt(AiConversationMessage::getCreatedAt, cutoff));
        int conversations = conversationMapper.delete(Wrappers.<AiConversation>lambdaQuery()
                .lt(AiConversation::getUpdatedAt, cutoff));
        return new CleanupResult(effective, cutoff, conversations, messages, toolLogs, usageRows);
    }

    public int getRetentionDays() {
        return retentionDays;
    }

    public boolean isCleanupEnabled() {
        return cleanupEnabled;
    }

    public record CleanupResult(int retentionDays, LocalDateTime cutoff,
                                int conversations, int messages, int toolLogs, int usageRows) {
    }
}
