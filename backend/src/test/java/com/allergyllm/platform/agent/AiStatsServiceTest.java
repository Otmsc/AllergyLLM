package com.allergyllm.platform.agent;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.allergyllm.platform.conversation.AiConversationMessage;
import com.allergyllm.platform.llm.AiLlmUsage;
import com.allergyllm.platform.llm.LlmProperties;
import com.allergyllm.platform.mapper.AiConversationMessageMapper;
import com.allergyllm.platform.mapper.AiLlmUsageMapper;
import com.allergyllm.platform.mapper.AiToolCallLogMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 阶段四：AI 质量统计。工具成功率分母不含 DENIED；完成率按窗口内
 * 每会话最后一条 ASSISTANT 消息非拒答且该会话无 FAILED 工具判定；
 * LLM 延迟用最近秩法百分位，成本为单价估算（非账单实扣）。
 */
@ExtendWith(MockitoExtension.class)
class AiStatsServiceTest {

    @Mock(lenient = true) private AiToolCallLogMapper toolCallLogMapper;
    @Mock(lenient = true) private AiLlmUsageMapper llmUsageMapper;
    @Mock(lenient = true) private AiConversationMessageMapper messageMapper;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(
                new MybatisConfiguration(), "ai-stats-test");
        TableInfoHelper.initTableInfo(assistant, AiToolCallLog.class);
        TableInfoHelper.initTableInfo(assistant, AiLlmUsage.class);
        TableInfoHelper.initTableInfo(assistant, AiConversationMessage.class);
    }

    private AiStatsService service() {
        return new AiStatsService(toolCallLogMapper, llmUsageMapper, messageMapper, new LlmProperties());
    }

    private void stub(List<AiToolCallLog> logs, List<AiLlmUsage> usages, List<AiConversationMessage> messages) {
        when(toolCallLogMapper.selectList(any())).thenReturn(logs);
        when(llmUsageMapper.selectList(any())).thenReturn(usages);
        when(messageMapper.selectList(any())).thenReturn(messages);
    }

    private AiToolCallLog log(String tool, String status, Integer durationMs, Long conversationId) {
        AiToolCallLog log = new AiToolCallLog();
        log.setToolName(tool);
        log.setCallStatus(status);
        log.setDurationMs(durationMs);
        log.setConversationId(conversationId);
        log.setCreatedAt(LocalDateTime.now());
        return log;
    }

    private AiConversationMessage assistant(long messageId, Long conversationId, String content) {
        AiConversationMessage message = new AiConversationMessage();
        message.setMessageId(messageId);
        message.setConversationId(conversationId);
        message.setRole("ASSISTANT");
        message.setContent(content);
        message.setCreatedAt(LocalDateTime.now());
        return message;
    }

    private AiLlmUsage usage(String purpose, int prompt, int completion, int elapsedMs, Long firstTokenMs) {
        AiLlmUsage usage = new AiLlmUsage();
        usage.setPurpose(purpose);
        usage.setProvider("DEEPSEEK");
        usage.setModel("deepseek-chat");
        usage.setPromptTokens(prompt);
        usage.setCompletionTokens(completion);
        usage.setTotalTokens(prompt + completion);
        usage.setElapsedMs(elapsedMs);
        usage.setFirstTokenMs(firstTokenMs);
        usage.setCreatedAt(LocalDateTime.now());
        return usage;
    }

    @Test
    void toolSuccessRateExcludesDeniedFromDenominator() {
        stub(List.of(
                log("KNOWLEDGE_SEARCH", "SUCCESS", 100, 1L),
                log("KNOWLEDGE_SEARCH", "SUCCESS", 200, 1L),
                log("DRUG_LOOKUP", "SUCCESS", 300, 2L),
                log("DRUG_LOOKUP", "FAILED", 400, 2L),
                log("PROFILE_ALLERGY", "DENIED", 10, 3L),
                log("PROFILE_ALLERGY", "DENIED", 20, 3L)), List.of(), List.of());

        AiStatsService.ToolStats tools = service().stats(7).tools();

        assertThat(tools.total()).isEqualTo(6);
        assertThat(tools.success()).isEqualTo(3);
        assertThat(tools.failed()).isEqualTo(1);
        assertThat(tools.denied()).isEqualTo(2);
        assertThat(tools.successRate()).isCloseTo(0.75, within(1e-9));
        assertThat(tools.avgDurationMs()).isCloseTo(1030.0 / 6, within(1e-9));
    }

    @Test
    void perToolBreakdownIncludesCountsAndAverageDuration() {
        stub(List.of(
                log("KNOWLEDGE_SEARCH", "SUCCESS", 100, 1L),
                log("KNOWLEDGE_SEARCH", "FAILED", 300, 1L),
                log("DRUG_LOOKUP", "SUCCESS", 50, 2L)), List.of(), List.of());

        List<AiStatsService.ToolItem> perTool = service().stats(7).tools().perTool();

        assertThat(perTool).hasSize(2);
        AiStatsService.ToolItem knowledge = perTool.stream()
                .filter(item -> item.toolName().equals("KNOWLEDGE_SEARCH")).findFirst().orElseThrow();
        assertThat(knowledge.total()).isEqualTo(2);
        assertThat(knowledge.success()).isEqualTo(1);
        assertThat(knowledge.failed()).isEqualTo(1);
        assertThat(knowledge.avgDurationMs()).isCloseTo(200.0, within(1e-9));
    }

    @Test
    void completionUsesLastAssistantMessageAndFailedTools() {
        AiConversationMessage userNoise = assistant(99L, 1L, "暂不在我的服务范围内");
        userNoise.setRole("USER");
        stub(List.of(log("DRUG_LOOKUP", "FAILED", 100, 3L)), List.of(), List.of(
                assistant(1L, 1L, "阿莫西林属于青霉素类。"),
                userNoise,
                assistant(2L, 2L, "可以先说说症状。"),
                assistant(3L, 1L, "建议咨询医生。"),
                assistant(4L, 2L, "我专注于过敏与用药安全相关的问题，这个问题暂不在我的服务范围内。"),
                assistant(5L, 3L, "正常回答但工具失败。")));

        AiStatsService.CompletionStats completion = service().stats(7).completion();

        assertThat(completion.conversations()).isEqualTo(3);
        assertThat(completion.completed()).isEqualTo(1);
        assertThat(completion.completionRate()).isCloseTo(1.0 / 3, within(1e-9));
    }

    @Test
    void llmPercentilesTokensAndEstimatedCost() {
        stub(List.of(), List.of(
                usage("AGENT", 200000, 200000, 100, 10L),
                usage("AGENT", 200000, 200000, 200, 20L),
                usage("AGENT", 200000, 200000, 300, 30L),
                usage("CHAT", 200000, 200000, 400, 40L),
                usage("CHAT", 200000, 200000, 1000, null)), List.of());

        AiStatsService.LlmStats llm = service().stats(7).llm();

        assertThat(llm.calls()).isEqualTo(5);
        assertThat(llm.promptTokens()).isEqualTo(1000000);
        assertThat(llm.completionTokens()).isEqualTo(1000000);
        assertThat(llm.totalTokens()).isEqualTo(2000000);
        assertThat(llm.estimatedCostYuan()).isCloseTo(5.0, within(1e-6));
        assertThat(llm.p50ElapsedMs()).isEqualTo(300L);
        assertThat(llm.p95ElapsedMs()).isEqualTo(1000L);
        assertThat(llm.p50FirstTokenMs()).isEqualTo(20L);
        assertThat(llm.p95FirstTokenMs()).isEqualTo(40L);
        assertThat(llm.perPurpose()).hasSize(2);
    }

    @Test
    void daysAreClampedToBounds() {
        stub(List.of(), List.of(), List.of());
        assertThat(service().stats(0).days()).isEqualTo(1);
        assertThat(service().stats(500).days()).isEqualTo(90);
    }

    @Test
    void emptyWindowReturnsZeroRatesAndNullPercentiles() {
        stub(List.of(), List.of(), List.of());

        AiStatsService.StatsView view = service().stats(7);

        assertThat(view.tools().successRate()).isZero();
        assertThat(view.tools().perTool()).isEmpty();
        assertThat(view.completion().conversations()).isZero();
        assertThat(view.completion().completionRate()).isZero();
        assertThat(view.llm().calls()).isZero();
        assertThat(view.llm().p50ElapsedMs()).isNull();
        assertThat(view.llm().p95ElapsedMs()).isNull();
        assertThat(view.llm().p50FirstTokenMs()).isNull();
        assertThat(view.llm().estimatedCostYuan()).isZero();
    }
}
