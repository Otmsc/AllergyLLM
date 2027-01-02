package com.allergyllm.platform.agent;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.security.AuthUser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 阶段二：工具参数统一校验。ToolRegistry 在权限校验之后、execute 之前
 * 按 paramSchema 校验必填/类型/长度/枚举；无 schema 的工具行为不变。
 */
class ToolRegistryParamValidationTest {

    private static final AgentTool.ToolContext USER_CTX =
            new AgentTool.ToolContext(new AuthUser(1L, "u", "USER"), 1L);

    private AgentTool fake(List<ToolParamSpec> schema, String permission) {
        return new AgentTool() {
            @Override
            public String name() {
                return "SCHEMA_TOOL";
            }

            @Override
            public String description() {
                return "参数校验测试工具";
            }

            @Override
            public String permission() {
                return permission;
            }

            @Override
            public List<ToolParamSpec> paramSchema() {
                return schema;
            }

            @Override
            public ToolResult execute(ToolRequest request, ToolContext context) {
                return ToolResult.ok(name(), Map.of("executed", true));
            }
        };
    }

    private ToolRegistry registryOf(AgentTool tool) {
        return new ToolRegistry(List.of(tool));
    }

    private void expectValidation(ToolRegistry registry, Map<String, Object> args, String keyword) {
        assertThatThrownBy(() -> registry.call("SCHEMA_TOOL", ToolRequest.of(args), USER_CTX))
                .isInstanceOf(BizException.class)
                .hasMessageContaining(keyword)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION);
    }

    @Test
    void missingRequiredStringIsRejected() {
        ToolRegistry registry = registryOf(fake(
                List.of(ToolParamSpec.requiredString("question", 500)), "ANY"));
        expectValidation(registry, Map.of(), "question");
    }

    @Test
    void blankRequiredStringIsRejected() {
        ToolRegistry registry = registryOf(fake(
                List.of(ToolParamSpec.requiredString("question", 500)), "ANY"));
        expectValidation(registry, Map.of("question", "   "), "question");
    }

    @Test
    void longTypeMismatchIsRejected() {
        ToolRegistry registry = registryOf(fake(
                List.of(ToolParamSpec.optionalLong("drugId")), "ANY"));
        expectValidation(registry, Map.of("drugId", "abc"), "drugId");
    }

    @Test
    void oversizedStringIsRejected() {
        ToolRegistry registry = registryOf(fake(
                List.of(ToolParamSpec.requiredString("question", 5)), "ANY"));
        expectValidation(registry, Map.of("question", "123456"), "question");
    }

    @Test
    void enumViolationIsRejected() {
        ToolRegistry registry = registryOf(fake(
                List.of(ToolParamSpec.optionalEnum("severityCode", 20,
                        "LOW", "MEDIUM", "HIGH", "UNKNOWN")), "ANY"));
        expectValidation(registry, Map.of("severityCode", "EXTREME"), "severityCode");
    }

    @Test
    void validParamsReachExecute() {
        ToolRegistry registry = registryOf(fake(List.of(
                ToolParamSpec.requiredString("question", 500),
                ToolParamSpec.optionalLong("drugId"),
                ToolParamSpec.optionalEnum("severityCode", 20, "LOW", "MEDIUM", "HIGH", "UNKNOWN")), "ANY"));
        ToolResult result = registry.call("SCHEMA_TOOL",
                ToolRequest.of(Map.of("question", "青霉素过敏能吃阿莫西林吗", "drugId", "12", "severityCode", "HIGH")),
                USER_CTX);
        assertThat(result.success()).isTrue();
        assertThat(result.data().get("executed")).isEqualTo(true);
    }

    @Test
    void optionalAbsentParamsAreAccepted() {
        ToolRegistry registry = registryOf(fake(List.of(
                ToolParamSpec.optionalLong("profileId"),
                ToolParamSpec.optionalString("drugName", 100)), "ANY"));
        ToolResult result = registry.call("SCHEMA_TOOL", ToolRequest.of(Map.of()), USER_CTX);
        assertThat(result.success()).isTrue();
    }

    @Test
    void toolWithoutSchemaIsUnaffected() {
        AgentTool noSchema = new AgentTool() {
            @Override
            public String name() {
                return "SCHEMA_TOOL";
            }

            @Override
            public String description() {
                return "无 schema 工具";
            }

            @Override
            public ToolResult execute(ToolRequest request, ToolContext context) {
                return ToolResult.ok(name(), Map.of("executed", true));
            }
        };
        ToolResult result = registryOf(noSchema).call("SCHEMA_TOOL",
                ToolRequest.of(Map.of("anything", "goes")), USER_CTX);
        assertThat(result.success()).isTrue();
    }

    @Test
    void permissionIsCheckedBeforeParamValidation() {
        ToolRegistry registry = registryOf(fake(
                List.of(ToolParamSpec.requiredString("question", 500)), "ADMIN"));
        assertThatThrownBy(() -> registry.call("SCHEMA_TOOL", ToolRequest.of(Map.of()), USER_CTX))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }
}
