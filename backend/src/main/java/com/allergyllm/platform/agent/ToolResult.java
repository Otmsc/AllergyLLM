package com.allergyllm.platform.agent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 工具执行结果：success=false 时 data 可为空，errorMessage 说明原因。
 * data 中只放结构化、可展示的业务数据，不放任何密钥或原始 SQL。
 */
public record ToolResult(String toolName, boolean success, Map<String, Object> data,
                         String errorMessage) {

    public static ToolResult ok(String toolName, Map<String, Object> data) {
        return new ToolResult(toolName, true, data == null ? Map.of() : data, null);
    }

    public static ToolResult fail(String toolName, String errorMessage) {
        return new ToolResult(toolName, false, Map.of(), errorMessage);
    }

    public static Map<String, Object> dataMap() {
        return new LinkedHashMap<>();
    }
}
