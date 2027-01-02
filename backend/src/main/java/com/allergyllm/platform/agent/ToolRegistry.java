package com.allergyllm.platform.agent;

import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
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
        validateParams(tool, request);
        return tool.execute(request, context);
    }

    /** 阶段二：统一参数校验（必填/类型/长度/枚举），在权限校验之后、execute 之前。 */
    private void validateParams(AgentTool tool, ToolRequest request) {
        for (ToolParamSpec spec : tool.paramSchema()) {
            if (spec.type() == ToolParamSpec.ParamType.LONG) {
                Object raw = request.args().get(spec.name());
                if (raw == null) {
                    if (spec.required()) {
                        throw new BizException(ErrorCode.VALIDATION, "缺少必填参数：" + spec.name());
                    }
                    continue;
                }
                if (request.longValue(spec.name()) == null) {
                    throw new BizException(ErrorCode.VALIDATION,
                            "工具参数类型错误：" + spec.name() + " 需要整数");
                }
                continue;
            }
            String value = request.string(spec.name());
            if (value == null || value.isBlank()) {
                if (spec.required()) {
                    throw new BizException(ErrorCode.VALIDATION, "缺少必填参数：" + spec.name());
                }
                continue;
            }
            if (spec.maxLength() != null && value.length() > spec.maxLength()) {
                throw new BizException(ErrorCode.VALIDATION,
                        "工具参数超长：" + spec.name() + " 最长 " + spec.maxLength() + " 字符");
            }
            if (spec.allowedValues() != null && !spec.allowedValues().isEmpty()
                    && !spec.allowedValues().contains(value)) {
                throw new BizException(ErrorCode.VALIDATION,
                        "工具参数取值不在允许范围：" + spec.name());
            }
        }
    }

    public record ToolInfo(String name, String description, String permission) {
    }
}
