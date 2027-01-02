package com.allergyllm.platform.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 本地规则模板提供方：不调用外部模型，直接根据规则引擎结果生成固定结构的信息性文本。
 * 用于未配置外部模型或外部调用失败时的降级，保证结果页始终有真实、可追溯的说明。
 */
@Component
public class TemplateAdviceProvider implements AiAdviceProvider {

    public static final String NAME = "TEMPLATE";
    public static final String MODEL = "rule-template-v1";

    private final ObjectMapper objectMapper;

    public TemplateAdviceProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String model() {
        return MODEL;
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public AdviceResult generate(AiAdviceInput input) {
        AdviceSections sections = sectionsOf(input);
        String raw;
        try {
            raw = objectMapper.writeValueAsString(sections);
        } catch (Exception ex) {
            raw = "{\"explanation\":\"" + sections.explanation() + "\"}";
        }
        return new AdviceResult(sections, raw, null, null);
    }

    public AdviceSections sectionsOf(AiAdviceInput input) {
        String status = input.matchStatus() == null ? "" : input.matchStatus();
        String risk = input.riskLevel() == null ? "UNKNOWN" : input.riskLevel();
        String drug = input.drugName() == null || input.drugName().isBlank() ? "该药品" : input.drugName();

        String explanation = switch (status) {
            case "NOT_FOUND" -> "知识库中未找到「" + drug + "」的药品记录，规则引擎无法进行成分级比对，本次没有产生风险结论。";
            case "AMBIGUOUS" -> "「" + drug + "」对应多个可能药品，规则引擎无法确定唯一对象，本次没有产生风险结论。";
            case "INCOMPLETE" -> "「" + drug + "」缺少成分数据，规则引擎无法完成比对；这不代表该药可以放心服用。";
            default -> explanationOfMatched(drug, input);
        };

        String alternatives = "这里不推荐具体替代药品或剂量。请携带本次筛查结果与过敏史，由医生或药师结合病情、"
                + "合并用药和既往过敏严重程度，判断是否需要更换药物或调整方案。";

        String seeDoctor = switch (risk) {
            case "HIGH" -> "规则结果显示存在高风险关联。请勿自行服用" + drug + "，尽快向医生或药师确认；"
                    + "若近期已服用并出现不适，请携带药品包装就诊。";
            case "MEDIUM" -> "规则结果显示存在中风险关联。建议在用药前咨询医生或药师，说明既往过敏史，确认是否适合使用。";
            case "LOW" -> "规则结果显示为低风险关联。可按说明书使用并观察，但低风险不代表确认安全；出现皮疹、瘙痒或呼吸不适请及时就医。";
            default -> "在获得明确的成分与过敏信息前，建议先咨询医生或药师，不要仅凭本次结果决定是否用药。";
        };

        String emergency = "如出现呼吸困难、面唇或喉头肿胀、全身风团、头晕晕厥、心悸等严重过敏表现，"
                + "请立即停止用药并拨打 120 或前往急诊，不要等待观察。";

        return new AdviceSections(explanation, alternatives, seeDoctor, emergency);
    }

    private String explanationOfMatched(String drug, AiAdviceInput input) {
        List<AiAdviceInput.Hit> hits = input.hits() == null ? List.of() : input.hits();
        if (hits.isEmpty()) {
            return "「" + drug + "」的成分与档案中的已审核规则均未命中。未命中不等于安全："
                    + "知识库未收录的过敏规则不会出现在这次比对中，请仍以说明书和药师意见为准。";
        }
        String detail = hits.stream()
                .limit(3)
                .map(hit -> hit.ingredientName() + "与过敏原「" + hit.allergenName() + "」"
                        + matchTypeText(hit.matchType()))
                .collect(Collectors.joining("；"));
        String riskText = switch (input.riskLevel() == null ? "UNKNOWN" : input.riskLevel()) {
            case "HIGH" -> "最高风险等级为高风险";
            case "MEDIUM" -> "最高风险等级为中风险";
            case "LOW" -> "最高风险等级为低风险";
            default -> "风险等级未能确定";
        };
        return "规则引擎在「" + drug + "」中命中 " + hits.size() + " 条已审核规则：" + detail + "；" + riskText + "。";
    }

    private String matchTypeText(String matchType) {
        if (matchType == null) {
            return "存在关联";
        }
        return switch (matchType) {
            case "DIRECT" -> "存在直接对应关系";
            case "CROSS_REACTIVITY" -> "存在交叉反应关系";
            case "RELATED" -> "存在同类相关关系";
            case "UNCERTAIN" -> "存在尚不确定的关联";
            default -> "存在关联";
        };
    }
}
