package com.allergyllm.platform.agent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 工具入参：键值由服务端意图路由填充，工具内部严格校验类型/长度/枚举。
 * 参数值允许为 null（表示未提供），由工具自行判断是否缺少必要参数。
 */
public record ToolRequest(Map<String, Object> args) {

    public static ToolRequest of(Map<String, Object> args) {
        Map<String, Object> copy = new LinkedHashMap<>();
        if (args != null) {
            copy.putAll(args);
        }
        return new ToolRequest(Collections.unmodifiableMap(copy));
    }

    public String string(String key) {
        Object value = args.get(key);
        return value == null ? null : String.valueOf(value).trim();
    }

    public Long longValue(String key) {
        Object value = args.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
