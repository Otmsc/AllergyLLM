package com.hnucm.allergy.agent;

import com.hnucm.allergy.common.BizException;
import com.hnucm.allergy.common.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具白名单注册表：只有在此注册的工具才能被 Agent 调度层调用；
 * 未注册的工具名一律拒绝，杜绝任意类/方法调用。
 */
@Component
public class ToolRegistry {

    private final Map<String, AgentTool> tools = new LinkedHashMap<>();

    /** 由 Spring 注入全部 AgentTool 实现并注册到白名单。 */
    public ToolRegistry(List<AgentTool> registered) {
        for (AgentTool tool : registered) {
            tools.put(tool.name(), tool);
        }
    }

    public AgentTool get(String name) {
        return tools.get(name);
    }

    /** 白名单内的工具信息（供 /tools 接口展示与审计核对）。 */
    public List<ToolInfo> infos() {
        return tools.values().stream()
                .map(tool -> new ToolInfo(tool.name(), tool.description(), tool.permission()))
                .toList();
    }

    public int size() {
        return tools.size();
    }

    /** 调用层入口：白名单校验 + 独立权限校验。 */
    public ToolResult call(String name, ToolRequest request, AgentTool.ToolContext context) {
        AgentTool tool = tools.get(name);
        if (tool == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "工具未注册或不在白名单内：" + name);
        }
        if (!"ANY".equals(tool.permission())
                && !tool.permission().equals(context.user().roleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权调用工具：" + name);
        }
        return tool.execute(request, context);
    }

    public record ToolInfo(String name, String description, String permission) {
    }
}
