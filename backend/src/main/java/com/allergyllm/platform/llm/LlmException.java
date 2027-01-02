package com.allergyllm.platform.llm;

/**
 * 大模型调用失败。区分 timeout / unauthorized / http / network，便于服务层给出明确降级原因。
 */
public class LlmException extends RuntimeException {

    private final String kind;

    public LlmException(String kind, String message) {
        super(message);
        this.kind = kind;
    }

    public LlmException(String kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public String kind() {
        return kind;
    }

    public static LlmException timeout(String message) {
        return new LlmException("TIMEOUT", message);
    }

    public static LlmException unauthorized(String message) {
        return new LlmException("UNAUTHORIZED", message);
    }

    public static LlmException http(int status, String message) {
        return new LlmException("HTTP_" + status, message);
    }

    public static LlmException network(String message, Throwable cause) {
        return new LlmException("NETWORK", message, cause);
    }
}
