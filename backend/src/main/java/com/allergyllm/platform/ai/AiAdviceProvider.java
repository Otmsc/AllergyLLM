package com.allergyllm.platform.ai;

/**
 * AI 建议提供方抽象。外部模型与本地规则模板实现同一接口，便于降级与替换。
 */
public interface AiAdviceProvider {

    /** 提供方标识，写入 ai_advice_record.provider */
    String name();

    /** 模型或模板版本，写入 ai_advice_record.model_name */
    String model();

    /** 当前提供方是否可用于本次调用 */
    boolean available();

    AdviceResult generate(AiAdviceInput input);

    /**
     * 调用结果。rawText 为落库的原始返回，tokens 允许为空。
     */
    record AdviceResult(AdviceSections sections, String rawText, Integer promptTokens, Integer completionTokens) {
    }
}
