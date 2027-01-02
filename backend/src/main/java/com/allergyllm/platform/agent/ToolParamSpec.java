package com.allergyllm.platform.agent;

import java.util.List;

/**
 * 阶段二：工具参数声明。ToolRegistry 在权限校验之后、execute 之前
 * 按声明统一校验必填/类型/长度/枚举；空 schema 的工具保持原行为。
 */
public record ToolParamSpec(String name, ParamType type, boolean required,
                            Integer maxLength, List<String> allowedValues) {

    public enum ParamType { STRING, LONG }

    public static ToolParamSpec requiredString(String name, int maxLength) {
        return new ToolParamSpec(name, ParamType.STRING, true, maxLength, List.of());
    }

    public static ToolParamSpec optionalString(String name, int maxLength) {
        return new ToolParamSpec(name, ParamType.STRING, false, maxLength, List.of());
    }

    public static ToolParamSpec optionalLong(String name) {
        return new ToolParamSpec(name, ParamType.LONG, false, null, List.of());
    }

    public static ToolParamSpec optionalEnum(String name, int maxLength, String... allowedValues) {
        return new ToolParamSpec(name, ParamType.STRING, false, maxLength, List.of(allowedValues));
    }
}
