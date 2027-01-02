package com.allergyllm.platform.llm;

/**
 * 单次大模型调用的 token 用量（DEC-069 阶段四）。
 * 接口未返回 usage 时整体为 null；单个字段缺失时对应分量为 null。
 */
public record LlmUsage(Integer promptTokens, Integer completionTokens, Integer totalTokens) {
}
