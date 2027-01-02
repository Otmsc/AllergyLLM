package com.allergyllm.platform.agent.tool;

import com.allergyllm.platform.agent.AgentTool;
import com.allergyllm.platform.agent.ToolParamSpec;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 阶段二：七个真实工具必须声明参数 schema（必填/类型/长度/枚举），
 * 枚举取值与 MedicationService / ProfileService 的权威白名单一致。
 * 工具用 null 依赖实例化：本测试只读 schema 声明，不触发 execute。
 */
class ToolParamSchemaDeclarationTest {

    private static ToolParamSpec spec(AgentTool tool, String name) {
        return tool.paramSchema().stream()
                .filter(s -> s.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(tool.name() + " 缺少参数声明：" + name));
    }

    @Test
    void knowledgeSearchRequiresBoundedQuestion() {
        AgentTool tool = new KnowledgeSearchTool(null);
        ToolParamSpec question = spec(tool, "question");
        assertThat(question.type()).isEqualTo(ToolParamSpec.ParamType.STRING);
        assertThat(question.required()).isTrue();
        assertThat(question.maxLength()).isEqualTo(500);
    }

    @Test
    void drugAndIngredientLookupDeclareOptionalIdentifiers() {
        for (AgentTool tool : new AgentTool[]{new DrugLookupTool(null, null), new IngredientLookupTool(null, null)}) {
            assertThat(spec(tool, "drugId").type()).isEqualTo(ToolParamSpec.ParamType.LONG);
            assertThat(spec(tool, "drugId").required()).isFalse();
            assertThat(spec(tool, "drugName").maxLength()).isEqualTo(100);
            assertThat(spec(tool, "question").maxLength()).isEqualTo(500);
        }
    }

    @Test
    void profileAllergyDeclaresOptionalProfileId() {
        AgentTool tool = new ProfileAllergyTool(null, null);
        ToolParamSpec profileId = spec(tool, "profileId");
        assertThat(profileId.type()).isEqualTo(ToolParamSpec.ParamType.LONG);
        assertThat(profileId.required()).isFalse();
    }

    @Test
    void riskScreeningDeclaresProfileAndDrugParams() {
        AgentTool tool = new RiskScreeningTool(null, null);
        assertThat(spec(tool, "profileId").type()).isEqualTo(ToolParamSpec.ParamType.LONG);
        assertThat(spec(tool, "drugId").type()).isEqualTo(ToolParamSpec.ParamType.LONG);
        assertThat(spec(tool, "drugName").maxLength()).isEqualTo(100);
        assertThat(spec(tool, "question").maxLength()).isEqualTo(500);
    }

    @Test
    void medicationDraftRequiresDrugNameAndStatusEnum() {
        AgentTool tool = new MedicationDraftTool(null, null);
        ToolParamSpec drugName = spec(tool, "drugName");
        assertThat(drugName.required()).isTrue();
        assertThat(drugName.maxLength()).isEqualTo(100);
        assertThat(spec(tool, "profileId").type()).isEqualTo(ToolParamSpec.ParamType.LONG);
        assertThat(spec(tool, "drugId").type()).isEqualTo(ToolParamSpec.ParamType.LONG);
        assertThat(spec(tool, "medicationStatus").allowedValues())
                .containsExactly("CURRENT", "COMPLETED", "STOPPED");
        assertThat(spec(tool, "doseDesc").type()).isEqualTo(ToolParamSpec.ParamType.STRING);
        assertThat(spec(tool, "frequencyDesc").type()).isEqualTo(ToolParamSpec.ParamType.STRING);
        assertThat(spec(tool, "startDate").type()).isEqualTo(ToolParamSpec.ParamType.STRING);
        assertThat(spec(tool, "endDate").type()).isEqualTo(ToolParamSpec.ParamType.STRING);
        assertThat(spec(tool, "note").type()).isEqualTo(ToolParamSpec.ParamType.STRING);
    }

    @Test
    void reactionDraftRequiresSymptomAndSeverityEnums() {
        AgentTool tool = new ReactionDraftTool(null, null);
        ToolParamSpec symptom = spec(tool, "symptomDesc");
        assertThat(symptom.required()).isTrue();
        assertThat(symptom.maxLength()).isEqualTo(500);
        assertThat(spec(tool, "profileId").type()).isEqualTo(ToolParamSpec.ParamType.LONG);
        assertThat(spec(tool, "medicationId").type()).isEqualTo(ToolParamSpec.ParamType.LONG);
        assertThat(spec(tool, "severityCode").allowedValues())
                .containsExactly("LOW", "MEDIUM", "HIGH", "UNKNOWN");
        assertThat(spec(tool, "reportSource").allowedValues())
                .containsExactly("SELF_REPORTED", "CLINICAL_RECORD", "OTHER");
        assertThat(spec(tool, "drugName").maxLength()).isEqualTo(100);
        assertThat(spec(tool, "occurredAt").type()).isEqualTo(ToolParamSpec.ParamType.STRING);
        assertThat(spec(tool, "outcomeDesc").type()).isEqualTo(ToolParamSpec.ParamType.STRING);
        assertThat(spec(tool, "note").type()).isEqualTo(ToolParamSpec.ParamType.STRING);
    }
}
