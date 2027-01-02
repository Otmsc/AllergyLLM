package com.allergyllm.platform.agent;

import com.allergyllm.platform.security.AuthUser;

import java.util.List;

/**
 * Agent 工具统一接口：所有工具必须经 ToolRegistry 白名单注册后才能被调用。
 * 参数全部由服务端实体识别/意图路由产生，模型不能自行指定工具或参数。
 */
public interface AgentTool {

    /** 工具名（白名单内唯一标识），如 DRUG_LOOKUP。 */
    String name();

    /** 工具用途说明，供 /tools 接口与日志展示。 */
    String description();

    /** 该工具允许的用户角色：ANY / USER / ADMIN（当前全部为 ANY）。 */
    default String permission() {
        return "ANY";
    }

    /** 参数声明（阶段二）：由 ToolRegistry 统一校验；空列表表示不做额外校验。 */
    default List<ToolParamSpec> paramSchema() {
        return List.of();
    }

    /** 只允许服务器日志使用；禁止在工具内访问任何外部网络或直接操作 SQL 文本。 */
    ToolResult execute(ToolRequest request, ToolContext context);

    record ToolContext(AuthUser user, Long conversationId) {
    }
}
