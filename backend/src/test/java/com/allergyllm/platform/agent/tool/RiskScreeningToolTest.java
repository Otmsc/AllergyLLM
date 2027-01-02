package com.allergyllm.platform.agent.tool;

import com.allergyllm.platform.agent.AgentSupport;
import com.allergyllm.platform.agent.AgentTool;
import com.allergyllm.platform.agent.ToolRequest;
import com.allergyllm.platform.agent.ToolResult;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.ScreeningService;
import com.allergyllm.platform.screening.dto.ScreeningDetailView;
import com.allergyllm.platform.screening.dto.ScreeningView;
import com.allergyllm.platform.security.AuthUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

/**
 * 风险筛查工具测试：规则引擎四态映射与「未命中不等于安全」强制提示。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RiskScreeningToolTest {

    @Mock
    private AgentSupport support;
    @Mock
    private ScreeningService screeningService;

    private RiskScreeningTool tool;
    private final AuthUser user = new AuthUser(2L, "user", "USER");
    private final AgentTool.ToolContext context = new AgentTool.ToolContext(user, 1L);

    @BeforeEach
    void setUp() {
        tool = new RiskScreeningTool(support, screeningService);
        when(support.resolveProfile(any(), any())).thenReturn(
                new ProfileView(7L, 2L, "本人", "SELF", null, 1, 1, "OWNER"));
        when(support.resolveDrugId(any(), any(), any())).thenReturn(1L);
    }

    private ScreeningView screening(String matchStatus, String riskLevel, String summary,
                                    List<ScreeningDetailView> details) {
        return new ScreeningView(null, 7L, "本人", 2L, 1L, "阿莫西林胶囊", "阿莫西林胶囊",
                null, null, null, matchStatus, riskLevel, details.size(), summary, null,
                details, List.of(), "tester", "OWNER");
    }

    private ScreeningDetailView hit(String matchType) {
        return new ScreeningDetailView(1L, "阿莫西林", "主要成分", "青霉素类",
                "既往皮疹", "结构同源", "药典规则", "HIT", matchType, "成分与过敏原在已审核规则中匹配",
                "SEVERE", "CONFIRMED", null, null, null);
    }

    @Test
    void directMatchMapsToConfirmedMatch() {
        when(screeningService.evaluate(eq(2L), eq(7L), eq(1L), isNull()))
                .thenReturn(screening("MATCHED", "HIGH", "命中青霉素类过敏规则",
                        List.of(hit("DIRECT"))));

        ToolResult result = tool.execute(ToolRequest.of(Map.of("drugId", 1L)), context);

        assertThat(result.success()).isTrue();
        assertThat(result.data().get("riskState")).isEqualTo(RiskScreeningTool.CONFIRMED_MATCH);
        assertThat(result.data().get("riskStateText")).hasToString("已发现明确匹配，存在过敏风险");
        assertThat(result.data().get("riskLevel")).isEqualTo("HIGH");
    }

    @Test
    void crossReactivityOnlyMapsToNeedsVerification() {
        when(screeningService.evaluate(eq(2L), eq(7L), eq(1L), isNull()))
                .thenReturn(screening("MATCHED", "MEDIUM", "存在交叉反应关联",
                        List.of(hit("CROSS_REACTIVITY"))));

        ToolResult result = tool.execute(ToolRequest.of(Map.of("drugId", 1L)), context);

        assertThat(result.success()).isTrue();
        assertThat(result.data().get("riskState")).isEqualTo(RiskScreeningTool.NEEDS_VERIFICATION);
        assertThat(result.data().get("riskStateText")).hasToString(
                "存在需要进一步核实的关联（交叉反应），建议咨询医生或药师确认");
    }

    @Test
    void notFoundForcesNotSafeNotice() {
        when(screeningService.evaluate(eq(2L), eq(7L), eq(1L), isNull()))
                .thenReturn(screening("NOT_FOUND", "UNKNOWN", "未命中已知规则", List.of()));

        ToolResult result = tool.execute(ToolRequest.of(Map.of("drugId", 1L)), context);

        assertThat(result.success()).isTrue();
        assertThat(result.data().get("riskState")).isEqualTo(RiskScreeningTool.NO_KNOWN_MATCH);
        assertThat(result.data().get("riskStateText")).hasToString(
                "当前资料未发现已知匹配（未命中不等于安全，不代表该药品绝对安全）");
    }

    @Test
    void matchedWithZeroHitsMustNotClaimConfirmedMatch() {
        // DEC-076 契约回归（F-03 根因）：引擎 MATCHED+UNKNOWN+0 命中 ⇒ NO_KNOWN_MATCH，
        // 禁止输出「已发现明确匹配」；与 ScreeningServiceTest 的无规则预期构成 Service→Tool 契约闭环
        when(screeningService.evaluate(eq(2L), eq(7L), eq(1L), isNull()))
                .thenReturn(screening("MATCHED", "UNKNOWN", "未命中已知规则，不代表确认安全", List.of()));

        ToolResult result = tool.execute(ToolRequest.of(Map.of("drugId", 1L)), context);

        assertThat(result.success()).isTrue();
        assertThat(result.data().get("riskState")).isEqualTo(RiskScreeningTool.NO_KNOWN_MATCH);
        assertThat(result.data().get("riskStateText")).hasToString(
                "当前资料未发现已知匹配（未命中不等于安全，不代表该药品绝对安全）");
        assertThat((String) result.data().get("riskStateText")).doesNotContain("明确匹配");
    }

    @Test
    void toolPayloadMustNotLeakReactionFreeText() {
        // DEC-076 LLM 外发最小化：hits 仅结构化字段，不含过敏记录原文
        when(screeningService.evaluate(eq(2L), eq(7L), eq(1L), isNull()))
                .thenReturn(screening("MATCHED", "HIGH", "命中青霉素类过敏规则",
                        List.of(hit("DIRECT"))));

        ToolResult result = tool.execute(ToolRequest.of(Map.of("drugId", 1L)), context);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> hits = (List<Map<String, Object>>) result.data().get("hits");
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0)).doesNotContainKey("allergyRecord");
        assertThat(hits.get(0).get("allergySeverity")).isEqualTo("SEVERE");
        assertThat(hits.get(0).get("allergyRecordStatus")).isEqualTo("CONFIRMED");
    }

    @Test
    void ambiguousMapsToInsufficientInfo() {
        when(screeningService.evaluate(eq(2L), eq(7L), eq(1L), isNull()))
                .thenReturn(screening("AMBIGUOUS", "UNKNOWN", "找到多个可能的药品", List.of()));

        ToolResult result = tool.execute(ToolRequest.of(Map.of("drugId", 1L)), context);

        assertThat(result.success()).isTrue();
        assertThat(result.data().get("riskState")).isEqualTo(RiskScreeningTool.INSUFFICIENT_INFO);
    }

    @Test
    void missingProfileIsClarificationFailure() {
        when(support.resolveProfile(any(), any())).thenReturn(null);

        ToolResult result = tool.execute(ToolRequest.of(Map.of("drugId", 1L)), context);

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("档案");
    }

    @Test
    void missingDrugIsClarificationFailure() {
        when(support.resolveDrugId(any(), any(), any())).thenReturn(null);

        ToolResult result = tool.execute(ToolRequest.of(Map.of("drugName", "不存在药")), context);

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("药品");
    }
}
