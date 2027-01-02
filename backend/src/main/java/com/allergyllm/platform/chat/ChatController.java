package com.allergyllm.platform.chat;

import com.allergyllm.platform.chat.dto.ChatViews;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/ai")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @Operation(summary = "AI 问答运行状态（模型配置、地址、降级策略）")
    @GetMapping("/status")
    public ApiResponse<ChatViews.AiStatusView> status() {
        return ApiResponse.ok(chatService.status());
    }

    @Operation(summary = "AI 基础问答（RAG 证据 + 大模型，非流式）")
    @PostMapping("/chat")
    public ApiResponse<ChatViews.ChatReplyView> chat(@Valid @RequestBody ChatViews.ChatRequest request) {
        return ApiResponse.ok(chatService.chat(SecurityUtils.currentUser(), request));
    }

    @Operation(summary = "AI 基础问答（SSE 流式：meta → delta* → done/error）")
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ChatViews.ChatRequest request,
                             jakarta.servlet.http.HttpServletResponse response) {
        // 流式响应完成后立即关闭连接，避免 keep-alive 复用导致终止分块缺失
        response.setHeader("Connection", "close");
        return chatService.streamChat(SecurityUtils.currentUser(), request);
    }
}
