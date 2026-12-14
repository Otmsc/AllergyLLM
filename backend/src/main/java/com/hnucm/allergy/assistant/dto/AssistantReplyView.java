package com.hnucm.allergy.assistant.dto;

import java.util.List;

/**
 * AI 助手回答。risk 结论只出现在 references（来自规则引擎），answer 仅做信息整理。
 */
public record AssistantReplyView(
        String answer,
        String provider,
        String modelName,
        boolean fallbackUsed,
        Integer latencyMs,
        boolean grounded,
        List<Reference> references,
        List<String> suggestions,
        String disclaimer,
        boolean modelConfigured) {

    public record Reference(String type, String title, String detail, String link, String tag) {
    }
}
