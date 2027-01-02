package com.allergyllm.platform.agent;

import com.allergyllm.platform.agent.dto.AgentViews;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.conversation.ConversationService;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * AI Agent 接口：受控工具调用问答、SSE 流式、白名单工具列表、本人会话审计。
 */
@RestController
@RequestMapping("/api/ai/agent")
public class AgentController {

    private final AgentOrchestrator orchestrator;
    private final ToolRegistry toolRegistry;
    private final ToolAuditService auditService;
    private final ConversationService conversationService;

    public AgentController(AgentOrchestrator orchestrator, ToolRegistry toolRegistry,
                           ToolAuditService auditService, ConversationService conversationService) {
        this.orchestrator = orchestrator;
        this.toolRegistry = toolRegistry;
        this.auditService = auditService;
        this.conversationService = conversationService;
    }

    @Operation(summary = "Agent 问答（单 Agent 受控工具调用，非流式）")
    @PostMapping("/chat")
    public ApiResponse<AgentViews.AgentReplyView> chat(
            @Valid @RequestBody AgentViews.AgentChatRequest request) {
        return ApiResponse.ok(orchestrator.chat(SecurityUtils.currentUser(), request));
    }

    @Operation(summary = "Agent 问答（SSE 流式：meta → delta* → done/error）")
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody AgentViews.AgentChatRequest request,
                             jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader("Connection", "close");
        return orchestrator.streamChat(SecurityUtils.currentUser(), request);
    }

    @Operation(summary = "Agent 工具白名单列表（含用途与权限说明）")
    @GetMapping("/tools")
    public ApiResponse<List<ToolRegistry.ToolInfo>> tools() {
        return ApiResponse.ok(toolRegistry.infos());
    }

    @Operation(summary = "本人会话的工具调用审计记录")
    @GetMapping("/audit")
    public ApiResponse<PageView<ToolAuditService.AuditView>> audit(
            @RequestParam Long conversationId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        conversationService.requireOwned(SecurityUtils.currentUser().userId(), conversationId);
        return ApiResponse.ok(auditService.listByConversation(conversationId, page, size));
    }
}
