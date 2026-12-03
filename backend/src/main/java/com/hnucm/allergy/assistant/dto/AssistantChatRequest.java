package com.hnucm.allergy.assistant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * AI 助手对话请求。history 仅保留最近几轮，避免上下文无限增长。
 */
public record AssistantChatRequest(
        @NotBlank(message = "请输入问题")
        @Size(max = 500, message = "问题不能超过 500 字")
        String message,

        Long profileId,

        @Valid
        @Size(max = 8, message = "历史消息不能超过 8 条")
        List<Message> history) {

    public record Message(
            @Pattern(regexp = "user|assistant", message = "role 只能是 user 或 assistant")
            String role,

            @Size(max = 500, message = "单条历史消息不能超过 500 字")
            String content) {
    }
}
