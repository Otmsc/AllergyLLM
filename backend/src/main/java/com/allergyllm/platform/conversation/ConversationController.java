package com.allergyllm.platform.conversation;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.conversation.dto.ConversationViews;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @Operation(summary = "新建 AI 会话（也可在首次提问时自动创建）")
    @PostMapping
    public ApiResponse<ConversationViews.ConversationView> create(
            @RequestParam(required = false) String title) {
        return ApiResponse.ok(conversationService.create(SecurityUtils.currentUser().userId(), title));
    }

    @Operation(summary = "查询当前用户会话列表")
    @GetMapping
    public ApiResponse<PageView<ConversationViews.ConversationView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(conversationService.list(SecurityUtils.currentUser().userId(), page, size));
    }

    @Operation(summary = "获取会话历史消息（仅会话所有者）")
    @GetMapping("/{conversationId}/messages")
    public ApiResponse<PageView<ConversationViews.MessageView>> messages(
            @PathVariable Long conversationId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(conversationService.messages(
                SecurityUtils.currentUser().userId(), conversationId, page, size));
    }

    @Operation(summary = "结束/删除会话（软删除，仅会话所有者）")
    @DeleteMapping("/{conversationId}")
    public ApiResponse<Void> end(@PathVariable Long conversationId) {
        conversationService.end(SecurityUtils.currentUser().userId(), conversationId);
        return ApiResponse.ok();
    }
}
