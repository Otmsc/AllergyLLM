package com.hnucm.allergy.agent.tool;

import com.hnucm.allergy.agent.AgentSupport;
import com.hnucm.allergy.agent.AgentTool;
import com.hnucm.allergy.agent.ToolParamSpec;
import com.hnucm.allergy.agent.ToolRequest;
import com.hnucm.allergy.agent.ToolResult;
import com.hnucm.allergy.profile.dto.ProfileView;
import com.hnucm.allergy.symptom.SymptomAnalysisService;
import com.hnucm.allergy.symptom.dto.SymptomAnalysisView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：过敏症状分析（DEC-104）。
 * 紧急症状由确定性关键词先短路（不调用 LLM），只给「可能过敏原/就诊建议」，不构成诊断。
 */
@Component
public class SymptomAnalysisTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(SymptomAnalysisTool.class);
    public static final String NAME = "SYMPTOM_ANALYSIS";

    private final AgentSupport support;
    private final SymptomAnalysisService symptomAnalysisService;

    public SymptomAnalysisTool(AgentSupport support, SymptomAnalysisService symptomAnalysisService) {
        this.support = support;
        this.symptomAnalysisService = symptomAnalysisService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "根据用户描述的症状与过敏档案，给出分诊级别、可能相关的过敏原/药物与就诊建议（非诊断）";
    }

    @Override
    public List<ToolParamSpec> paramSchema() {
        return List.of(ToolParamSpec.optionalLong("profileId"),
                ToolParamSpec.optionalString("symptomText", 1000));
    }

    @Override
    public ToolResult execute(ToolRequest request, ToolContext context) {
        Long userId = context.user().userId();
        String symptom = request.string("symptomText");
        if (symptom == null || symptom.isBlank()) {
            return ToolResult.fail(name(), "缺少症状描述，请说明出现了哪些不舒服");
        }
        Long profileId = request.longValue("profileId");
        if (profileId == null) {
            try {
                ProfileView profile = support.resolveProfile(context.user(), null);
                profileId = profile == null ? null : profile.profileId();
            } catch (Exception ex) {
                log.debug("症状工具解析档案失败: {}", ex.getMessage());
            }
        }
        SymptomAnalysisView view = symptomAnalysisService.analyze(userId, profileId, symptom);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("triageLevel", view.triageLevel());
        data.put("triageReason", view.triageReason());
        data.put("suspectedTriggers", view.suspectedTriggers().stream().map(t -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("allergenName", t.allergenName());
            item.put("confidence", t.confidence());
            item.put("basis", t.basis());
            return item;
        }).toList());
        data.put("suspectedDrugs", view.suspectedDrugs().stream().map(d -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("drugName", d.drugName());
            item.put("confidence", d.confidence());
            item.put("basis", d.basis());
            return item;
        }).toList());
        data.put("advice", Map.of(
                "department", view.advice().department(),
                "urgency", view.advice().urgency(),
                "selfCare", view.advice().selfCare(),
                "redFlags", view.advice().redFlags()));
        data.put("missingInfo", view.missingInfo());
        data.put("disclaimer", view.disclaimer());
        data.put("llmUsed", view.llmUsed());
        return ToolResult.ok(name(), data);
    }
}
