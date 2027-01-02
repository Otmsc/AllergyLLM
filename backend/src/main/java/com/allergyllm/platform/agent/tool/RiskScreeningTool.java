package com.allergyllm.platform.agent.tool;

import com.allergyllm.platform.agent.AgentSupport;
import com.allergyllm.platform.agent.AgentTool;
import com.allergyllm.platform.agent.ToolParamSpec;
import com.allergyllm.platform.agent.ToolRequest;
import com.allergyllm.platform.agent.ToolResult;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.screening.ScreeningService;
import com.allergyllm.platform.screening.dto.ScreeningDetailView;
import com.allergyllm.platform.screening.dto.ScreeningView;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具四：过敏风险筛查。执行确定性规则引擎（ScreeningService.evaluate，只读），
 * 模型只能解释结果、不能改写。四态映射：
 * 已发现明确匹配 / 存在需要进一步核实的关联 / 当前资料未发现已知匹配（≠安全）/ 信息不足。
 */
@Component
public class RiskScreeningTool implements AgentTool {

    public static final String NAME = "RISK_SCREENING";

    public static final String CONFIRMED_MATCH = "CONFIRMED_MATCH";
    public static final String NEEDS_VERIFICATION = "NEEDS_VERIFICATION";
    public static final String NO_KNOWN_MATCH = "NO_KNOWN_MATCH";
    public static final String INSUFFICIENT_INFO = "INSUFFICIENT_INFO";

    private final AgentSupport support;
    private final ScreeningService screeningService;

    public RiskScreeningTool(AgentSupport support, ScreeningService screeningService) {
        this.support = support;
        this.screeningService = screeningService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "调用确定性规则引擎筛查药品与个人过敏档案的匹配风险（只读，不落库）";
    }

    @Override
    public List<ToolParamSpec> paramSchema() {
        return List.of(
                ToolParamSpec.optionalLong("profileId"),
                ToolParamSpec.optionalLong("drugId"),
                ToolParamSpec.optionalString("drugName", 100),
                ToolParamSpec.optionalString("question", 500));
    }

    @Override
    public ToolResult execute(ToolRequest request, ToolContext context) {
        ProfileView profile = support.resolveProfile(context.user(), request.longValue("profileId"));
        if (profile == null) {
            return ToolResult.fail(name(), "当前用户没有可用的过敏档案，请先创建档案");
        }
        Long drugId = request.longValue("drugId");
        String drugName = request.string("drugName");
        Long resolved = support.resolveDrugId(drugId, drugName, request.string("question"));
        if (resolved == null) {
            return ToolResult.fail(name(), "知识库中未找到该药品，请核对药品名称或提供药品 ID");
        }
        ScreeningView result = screeningService.evaluate(
                context.user().userId(), profile.profileId(), resolved, null);

        List<ScreeningDetailView> hits = result.details() == null ? List.of()
                : result.details().stream()
                        .filter(detail -> "HIT".equals(detail.matchStatus()))
                        .toList();
        boolean allCrossReactivity = !hits.isEmpty()
                && hits.stream().allMatch(detail -> "CROSS_REACTIVITY".equals(detail.matchType()));

        String state;
        String stateText;
        if ("MATCHED".equals(result.matchStatus()) && !hits.isEmpty()) {
            // DEC-076：CONFIRMED_MATCH 必须有真实 HIT 明细；MATCHED+0 命中（无已审核规则）
            // 不得输出「已发现明确匹配」（F-03 根因修复）
            if (allCrossReactivity) {
                state = NEEDS_VERIFICATION;
                stateText = "存在需要进一步核实的关联（交叉反应），建议咨询医生或药师确认";
            } else {
                state = CONFIRMED_MATCH;
                stateText = "已发现明确匹配，存在过敏风险";
            }
        } else if ("NO_KNOWN_MATCH".equals(result.matchStatus())
                || "NOT_FOUND".equals(result.matchStatus())
                || ("MATCHED".equals(result.matchStatus()) && hits.isEmpty())) {
            // NO_KNOWN_MATCH 为规则引擎零命中的正式状态；后两项兼容历史数据与不存在药品
            state = NO_KNOWN_MATCH;
            stateText = "当前资料未发现已知匹配（未命中不等于安全，不代表该药品绝对安全）";
        } else {
            state = INSUFFICIENT_INFO;
            stateText = "信息不足，无法可靠判断，请咨询医生或药师";
        }

        Map<String, Object> data = ToolResult.dataMap();
        data.put("profileId", profile.profileId());
        data.put("profileName", profile.profileName());
        data.put("drugId", result.drugId());
        data.put("drugName", result.drugName());
        data.put("engineMatchStatus", result.matchStatus());
        data.put("riskLevel", result.riskLevel());
        data.put("matchedCount", result.matchedCount());
        data.put("resultSummary", result.resultSummary());
        data.put("riskState", state);
        data.put("riskStateText", stateText);
        data.put("hits", hits.stream().map(detail -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("ingredientName", detail.ingredientName());
            item.put("allergenName", detail.allergenName());
            // DEC-076 LLM 外发最小化：不发送过敏反应描述/备注原文，仅结构化严重度与确认状态
            item.put("allergySeverity", detail.severityCode());
            item.put("allergyRecordStatus", detail.recordStatus());
            item.put("matchType", detail.matchType());
            item.put("matchBasis", detail.matchBasis());
            item.put("sourceTitle", detail.sourceTitle());
            item.put("reason", detail.reason());
            return item;
        }).toList());
        data.put("unknownInfo", hits.isEmpty() ? "未命中已审核规则；缺少的成分/过敏原数据无法判断"
                : "未列出的成分/过敏原关系不在已审核规则内");
        data.put("nextStep", switch (state) {
            case CONFIRMED_MATCH, NEEDS_VERIFICATION -> "建议暂停用药并咨询医生或药师；出现呼吸困难等急症立即就医";
            case NO_KNOWN_MATCH -> "可按医嘱使用，但出现任何过敏症状应立即停药就医";
            default -> "补充药品或过敏档案信息后重新筛查，或咨询医生或药师";
        });
        data.put("engineOnly", "风险结论由规则引擎产生，AI 解释不得改写");
        return ToolResult.ok(name(), data);
    }
}
