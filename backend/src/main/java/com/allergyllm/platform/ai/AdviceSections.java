package com.allergyllm.platform.ai;

/**
 * AI 辅助建议的固定四段内容：解释、替代药物方向、就医提醒、应急处理建议。
 */
public record AdviceSections(String explanation, String alternatives, String seeDoctor, String emergency) {
}
