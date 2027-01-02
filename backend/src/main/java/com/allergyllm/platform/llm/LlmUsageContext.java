package com.allergyllm.platform.llm;

/**
 * LLM 用量归属上下文（DEC-069）。调用方在发起请求的线程上 set，
 * LlmService 在调用时捕获；流式回调线程不再依赖 ThreadLocal。
 * 使用方必须 try/finally 清理，避免线程池复用导致归属串线。
 */
public final class LlmUsageContext {

    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();

    private LlmUsageContext() {
    }

    public static void set(Long userId, Long conversationId, String purpose) {
        CURRENT.set(new Context(userId, conversationId, purpose));
    }

    public static Context capture() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }

    public record Context(Long userId, Long conversationId, String purpose) {
    }
}
