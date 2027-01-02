package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.llm.AiLlmUsage;
import com.allergyllm.platform.llm.LlmProperties;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import com.allergyllm.platform.mapper.AiLlmUsageMapper;
import com.allergyllm.platform.mapper.AiToolCallLogMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 阶段四（DEC-069）：AI 质量统计，只读聚合审计表。
 * 工具成功率分母 = SUCCESS + FAILED（DENIED 单列，不计入失败）；
 * 完成率 = 窗口内每会话最后一条 ASSISTANT 消息非拒答、且该会话无 FAILED 工具；
 * LLM 延迟为最近秩法 P50/P95，成本按配置单价估算，非账单实扣。
 */
@Service
public class AiStatsService {

    /** 与 AgentOrchestrator / ChatService 的确定性拒答文案保持一致。 */
    private static final List<String> REFUSAL_MARKERS = List.of(
            "暂不在我的服务范围内", "无法给出确定回答", "知识库检索暂时未能完成");

    private final AiToolCallLogMapper toolCallLogMapper;
    private final AiLlmUsageMapper llmUsageMapper;
    private final AiConversationMessageMapper messageMapper;
    private final LlmProperties llmProperties;

    public AiStatsService(AiToolCallLogMapper toolCallLogMapper,
                          AiLlmUsageMapper llmUsageMapper,
                          AiConversationMessageMapper messageMapper,
                          LlmProperties llmProperties) {
        this.toolCallLogMapper = toolCallLogMapper;
        this.llmUsageMapper = llmUsageMapper;
        this.messageMapper = messageMapper;
        this.llmProperties = llmProperties;
    }

    public StatsView stats(int days) {
        int window = Math.max(1, Math.min(90, days));
        LocalDateTime from = LocalDateTime.now().minusDays(window);
        List<AiToolCallLog> logs = toolCallLogMapper.selectList(
                Wrappers.<AiToolCallLog>lambdaQuery().ge(AiToolCallLog::getCreatedAt, from));
        List<AiLlmUsage> usages = llmUsageMapper.selectList(
                Wrappers.<AiLlmUsage>lambdaQuery().ge(AiLlmUsage::getCreatedAt, from));
        List<AiConversationMessage> messages = messageMapper.selectList(
                Wrappers.<AiConversationMessage>lambdaQuery()
                        .ge(AiConversationMessage::getCreatedAt, from)
                        .eq(AiConversationMessage::getRole, "ASSISTANT"));
        return new StatsView(window, from, toolStats(logs), completionStats(logs, messages), llmStats(usages));
    }

    private ToolStats toolStats(List<AiToolCallLog> logs) {
        long success = 0;
        long failed = 0;
        long denied = 0;
        long durationSum = 0;
        long durationCount = 0;
        Map<String, long[]> perTool = new LinkedHashMap<>();
        for (AiToolCallLog log : logs) {
            // perTool 计数槽位：0=total 1=success 2=failed 3=denied 4=durationSum 5=durationCount
            long[] slot = perTool.computeIfAbsent(log.getToolName(), key -> new long[6]);
            slot[0]++;
            if ("SUCCESS".equals(log.getCallStatus())) {
                success++;
                slot[1]++;
            } else if ("FAILED".equals(log.getCallStatus())) {
                failed++;
                slot[2]++;
            } else if ("DENIED".equals(log.getCallStatus())) {
                denied++;
                slot[3]++;
            }
            if (log.getDurationMs() != null) {
                durationSum += log.getDurationMs();
                durationCount++;
                slot[4] += log.getDurationMs();
                slot[5]++;
            }
        }
        List<ToolItem> items = perTool.entrySet().stream()
                .map(entry -> new ToolItem(entry.getKey(), entry.getValue()[0], entry.getValue()[1],
                        entry.getValue()[2], entry.getValue()[3],
                        entry.getValue()[5] == 0 ? 0.0 : (double) entry.getValue()[4] / entry.getValue()[5]))
                .toList();
        long denom = success + failed;
        return new ToolStats(logs.size(), success, failed, denied,
                denom == 0 ? 0.0 : (double) success / denom,
                durationCount == 0 ? 0.0 : (double) durationSum / durationCount, items);
    }

    private CompletionStats completionStats(List<AiToolCallLog> logs, List<AiConversationMessage> messages) {
        Set<Long> failedConversations = new HashSet<>();
        for (AiToolCallLog log : logs) {
            if ("FAILED".equals(log.getCallStatus()) && log.getConversationId() != null) {
                failedConversations.add(log.getConversationId());
            }
        }
        Map<Long, AiConversationMessage> lastByConversation = new LinkedHashMap<>();
        for (AiConversationMessage message : messages) {
            if (!"ASSISTANT".equals(message.getRole()) || message.getConversationId() == null) {
                continue;
            }
            AiConversationMessage current = lastByConversation.get(message.getConversationId());
            if (current == null || messageId(message) >= messageId(current)) {
                lastByConversation.put(message.getConversationId(), message);
            }
        }
        long completed = 0;
        for (Map.Entry<Long, AiConversationMessage> entry : lastByConversation.entrySet()) {
            String content = entry.getValue().getContent();
            boolean refusal = content == null
                    || REFUSAL_MARKERS.stream().anyMatch(content::contains);
            if (!refusal && !failedConversations.contains(entry.getKey())) {
                completed++;
            }
        }
        long conversations = lastByConversation.size();
        return new CompletionStats(conversations, completed,
                conversations == 0 ? 0.0 : (double) completed / conversations);
    }

    private LlmStats llmStats(List<AiLlmUsage> usages) {
        long promptTokens = 0;
        long completionTokens = 0;
        long totalTokens = 0;
        List<Long> elapsed = new ArrayList<>();
        List<Long> firstTokens = new ArrayList<>();
        Map<String, List<AiLlmUsage>> perPurpose = new LinkedHashMap<>();
        for (AiLlmUsage usage : usages) {
            promptTokens += nullToZero(usage.getPromptTokens());
            completionTokens += nullToZero(usage.getCompletionTokens());
            totalTokens += nullToZero(usage.getTotalTokens());
            if (usage.getElapsedMs() != null) {
                elapsed.add(usage.getElapsedMs().longValue());
            }
            if (usage.getFirstTokenMs() != null) {
                firstTokens.add(usage.getFirstTokenMs());
            }
            perPurpose.computeIfAbsent(usage.getPurpose() == null ? "UNKNOWN" : usage.getPurpose(),
                    key -> new ArrayList<>()).add(usage);
        }
        double cost = promptTokens / 1_000_000.0 * llmProperties.getPricePromptPerM()
                + completionTokens / 1_000_000.0 * llmProperties.getPriceCompletionPerM();
        List<PurposeItem> items = perPurpose.entrySet().stream().map(entry -> {
            List<Long> purposeElapsed = entry.getValue().stream()
                    .map(AiLlmUsage::getElapsedMs).filter(java.util.Objects::nonNull)
                    .map(Integer::longValue).toList();
            long purposeTokens = entry.getValue().stream()
                    .mapToLong(usage -> nullToZero(usage.getTotalTokens())).sum();
            return new PurposeItem(entry.getKey(), entry.getValue().size(), purposeTokens,
                    percentile(purposeElapsed, 0.95));
        }).toList();
        return new LlmStats(usages.size(), promptTokens, completionTokens, totalTokens,
                Math.round(cost * 10000) / 10000.0,
                percentile(elapsed, 0.50), percentile(elapsed, 0.95),
                percentile(firstTokens, 0.50), percentile(firstTokens, 0.95), items);
    }

    /** 最近秩法百分位：ceil(p*n) 位（1 起），空样本返回 null。 */
    private static Long percentile(List<Long> values, double p) {
        if (values.isEmpty()) {
            return null;
        }
        List<Long> sorted = values.stream().sorted(Comparator.naturalOrder()).toList();
        int rank = (int) Math.ceil(p * sorted.size());
        int index = Math.max(0, Math.min(sorted.size() - 1, rank - 1));
        return sorted.get(index);
    }

    private static long nullToZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static long messageId(AiConversationMessage message) {
        return message.getMessageId() == null ? 0 : message.getMessageId();
    }

    public record StatsView(int days, LocalDateTime from,
                            ToolStats tools, CompletionStats completion, LlmStats llm) {
    }

    public record ToolStats(long total, long success, long failed, long denied,
                            double successRate, double avgDurationMs, List<ToolItem> perTool) {
    }

    public record ToolItem(String toolName, long total, long success, long failed, long denied,
                           double avgDurationMs) {
    }

    public record CompletionStats(long conversations, long completed, double completionRate) {
    }

    public record LlmStats(long calls, long promptTokens, long completionTokens, long totalTokens,
                           double estimatedCostYuan, Long p50ElapsedMs, Long p95ElapsedMs,
                           Long p50FirstTokenMs, Long p95FirstTokenMs, List<PurposeItem> perPurpose) {
    }

    public record PurposeItem(String purpose, long calls, long totalTokens, Long p95ElapsedMs) {
    }
}
