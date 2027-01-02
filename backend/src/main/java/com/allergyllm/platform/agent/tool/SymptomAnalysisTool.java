package com.allergyllm.platform.agent.tool;

import com.allergyllm.platform.agent.AgentPendingClarify;
import com.allergyllm.platform.agent.AgentSupport;
import com.allergyllm.platform.agent.AgentTool;
import com.allergyllm.platform.agent.ToolParamSpec;
import com.allergyllm.platform.agent.ToolRequest;
import com.allergyllm.platform.agent.ToolResult;
import com.allergyllm.platform.profile.dto.ProfileView;
import com.allergyllm.platform.symptom.SymptomAnalysisService;
import com.allergyllm.platform.symptom.SymptomClarifyService;
import com.allergyllm.platform.symptom.dto.SymptomAnalysisView;
import com.allergyllm.platform.symptom.dto.SymptomClarifyView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具：用药后过敏症状分析（DEC-104 起，DEC-106 增加「模型按需追问」）。
 *
 * 流程（每次调用只走其中一支）：
 * 1) 若有待回答追问且本轮带回了该 clarifyId 的回答/跳过 → 合并「原症状 + 药品 + 既往问答」继续；
 *    否则视为新的症状描述，丢弃旧追问从第 1 轮开始；
 * 2) 调 {@link SymptomAnalysisService#analyzeOrClarify}：紧急先短路；模型可返回追问卡片（至多 2 轮、每轮至多 3 题）
 *    或直接分析；信息不足且无法补充时分析结果里会带 limitations（缺少什么 → 无法判断什么 → 下次怎么做）；
 * 3) 返回 data：clarify 非空 → 编排层据此直接回卡片（不调总结 LLM）；analysis 非空 → 由编排层生成总结回答。
 */
@Component
public class SymptomAnalysisTool implements AgentTool {

    private static final Logger log = LoggerFactory.getLogger(SymptomAnalysisTool.class);
    public static final String NAME = "SYMPTOM_ANALYSIS";

    private final AgentSupport support;
    private final SymptomAnalysisService symptomAnalysisService;
    private final SymptomClarifyService clarifyService;

    public SymptomAnalysisTool(AgentSupport support, SymptomAnalysisService symptomAnalysisService,
                               SymptomClarifyService clarifyService) {
        this.support = support;
        this.symptomAnalysisService = symptomAnalysisService;
        this.clarifyService = clarifyService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "根据用户刚服用的药品（可来自拍照识别）与症状描述，按需追问后给出分诊级别、可能过敏原/药物与就诊建议（非诊断）";
    }

    @Override
    public List<ToolParamSpec> paramSchema() {
        return List.of(ToolParamSpec.optionalLong("profileId"),
                ToolParamSpec.optionalString("symptomText", 1000),
                ToolParamSpec.optionalLong("drugId"),
                ToolParamSpec.optionalString("drugName", 150),
                ToolParamSpec.optionalString("clarifyJson", 2000));
    }

    @Override
    public ToolResult execute(ToolRequest request, ToolContext context) {
        Long userId = context.user().userId();
        Long conversationId = context.conversationId();
        String text = request.string("symptomText");
        if (text == null || text.isBlank()) {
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
        Long drugId = request.longValue("drugId");
        String drugName = request.string("drugName");

        String baseText = text;
        List<SymptomAnalysisService.PriorQa> priorQa = new ArrayList<>();
        boolean skipped = false;
        boolean forceAnalyze = false;
        int nextRound = 1;

        AgentPendingClarify pending = clarifyService.findActive(userId, conversationId);
        if (pending != null) {
            SymptomClarifyService.PendingPayload payload = clarifyService.payload(pending);
            SymptomClarifyService.ClarifyAnswer answer =
                    clarifyService.parseAnswer(request.string("clarifyJson"));
            if (payload != null && answer != null && pending.getClarifyId().equals(answer.clarifyId())) {
                // 本轮用户在回答上一轮追问（或点「跳过，直接分析」）
                if (payload.symptomText() != null && !payload.symptomText().isBlank()) {
                    baseText = payload.symptomText();
                }
                if (payload.drugId() != null) drugId = payload.drugId();
                if (payload.drugName() != null && !payload.drugName().isBlank()) drugName = payload.drugName();
                if (payload.profileId() != null) profileId = payload.profileId();
                priorQa.addAll(SymptomClarifyService.toServiceQa(payload.priorQa()));
                List<SymptomClarifyService.PriorQaJson> mapped =
                        clarifyService.mapAnswers(payload.questions(), answer.answers());
                skipped = mapped.isEmpty();
                for (SymptomClarifyService.PriorQaJson item : mapped) {
                    priorQa.add(new SymptomAnalysisService.PriorQa(item.question(), item.answer()));
                }
                nextRound = payload.round() + 1;
                forceAnalyze = skipped || payload.round() >= SymptomAnalysisService.MAX_CLARIFY_ROUNDS;
                clarifyService.clear(userId, conversationId);
            } else {
                // 用户没点选项卡而是直接发了新的内容 → 丢弃旧追问，按新描述从第 1 轮开始
                clarifyService.clear(userId, conversationId);
            }
        }

        SymptomAnalysisService.FlowOutcome out = symptomAnalysisService.analyzeOrClarify(
                userId, profileId, drugId, drugName, baseText, priorQa,
                nextRound, SymptomAnalysisService.MAX_CLARIFY_ROUNDS, forceAnalyze);

        Map<String, Object> data = new LinkedHashMap<>();
        if (out.clarify() != null) {
            // 追问卡片：存 pending（30 分钟），把 clarifyId 一并返回给前端
            List<SymptomClarifyService.PriorQaJson> stored = priorQa.stream()
                    .map(item -> new SymptomClarifyService.PriorQaJson(item.question(), item.answer()))
                    .toList();
            Long clarifyId = null;
            try {
                clarifyId = clarifyService.save(userId, conversationId,
                        new SymptomClarifyService.PendingPayload(baseText, drugId, drugName, profileId,
                                nextRound, stored, out.clarify().questions()));
            } catch (Exception ex) {
                log.warn("保存待回答追问失败，将不追问直接分析：{}", ex.getMessage());
            }
            if (clarifyId != null) {
                SymptomClarifyView view = out.clarify().withClarifyId(clarifyId);
                data.put("clarify", view);
                data.put("intro", view.intro());
                data.put("clarifyNeeded", true);
                return ToolResult.ok(name(), data);
            }
            // 无法持久化追问状态 → 退回直接分析（不再追问）
            out = symptomAnalysisService.analyzeOrClarify(userId, profileId, drugId, drugName, baseText,
                    priorQa, nextRound, SymptomAnalysisService.MAX_CLARIFY_ROUNDS, true);
        }

        SymptomAnalysisView view = out.analysis();
        data.put("analysis", view);
        data.put("analysisId", view.analysisId());
        data.put("triageLevel", view.triageLevel());
        data.put("triageReason", view.triageReason());
        data.put("suspectedTriggers", view.suspectedTriggers().stream().map(t -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("allergenName", t.allergenName());
            item.put("likelihood", t.likelihood());
            item.put("basis", t.basis());
            return item;
        }).toList());
        data.put("suspectedDrugs", view.suspectedDrugs().stream().map(d -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("drugName", d.drugName());
            item.put("likelihood", d.likelihood());
            item.put("basis", d.basis());
            return item;
        }).toList());
        data.put("advice", Map.of(
                "department", view.advice().department(),
                "urgency", view.advice().urgency(),
                "selfCare", view.advice().selfCare(),
                "redFlags", view.advice().redFlags()));
        data.put("missingInfo", view.missingInfo());
        data.put("limitations", view.limitations().stream().map(l -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("missing", l.missing());
            item.put("impact", l.impact());
            item.put("suggestion", l.suggestion());
            return item;
        }).toList());
        data.put("disclaimer", view.disclaimer());
        data.put("llmUsed", view.llmUsed());
        return ToolResult.ok(name(), data);
    }
}
