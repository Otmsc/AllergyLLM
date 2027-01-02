package com.allergyllm.platform.llm;

public record LlmReply(String content, String finishReason, String model, LlmUsage usage) {

    /** 兼容旧三参构造：未提供用量信息。 */
    public LlmReply(String content, String finishReason, String model) {
        this(content, finishReason, model, null);
    }
}
