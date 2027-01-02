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
 * 工具白名单注册测试：未注册工具一律拒绝，白名单内工具可正常调用。
 */
class ToolRegistryTest {

    private final AgentTool fake = new AgentTool() {
        @Override
        public String name() {
            return "FAKE_TOOL";
        }

        @Override
        public String description() {
            return "测试工具";
        }

        @Override
        public ToolResult execute(ToolRequest request, ToolContext context) {
            return ToolResult.ok(name(), Map.of("ok", true));
        }
    };

    private final ToolRegistry registry = new ToolRegistry(List.of(fake));

    @Test
    void registeredToolIsCallable() {
        ToolResult result = registry.call("FAKE_TOOL", ToolRequest.of(Map.of()),
                new AgentTool.ToolContext(new AuthUser(1L, "u", "USER"), 1L));
        assertThat(result.success()).isTrue();
        assertThat(result.data().get("ok")).isEqualTo(true);
    }

    @Test
    void unregisteredToolIsRejected() {
        assertThat(registry.get("NOT_REGISTERED")).isNull();
        assertThatThrownBy(() -> registry.call("NOT_REGISTERED", ToolRequest.of(Map.of()),
                new AgentTool.ToolContext(new AuthUser(1L, "u", "USER"), 1L)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("白名单");
    }

    @Test
    void whitelistInfosExposeRegisteredTools() {
        assertThat(registry.infos()).hasSize(1);
        assertThat(registry.infos().get(0).name()).isEqualTo("FAKE_TOOL");
        assertThat(registry.infos().get(0).permission()).isEqualTo("ANY");
    }

    @Test
    void emptyToolNameIsRejected() {
        assertThatThrownBy(() -> registry.call("", ToolRequest.of(Map.of()),
                new AgentTool.ToolContext(new AuthUser(1L, "u", "USER"), 1L)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }
}
