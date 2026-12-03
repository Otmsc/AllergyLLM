package com.hnucm.allergy.assistant.dto;

import java.util.List;

/**
 * 助手初始化状态：前端据此如实标注「外部模型」或「本地知识库模板」。
 */
public record AssistantStatusView(
        boolean modelConfigured,
        String provider,
        String modelName,
        String disclaimer,
        List<String> suggestions) {
}
