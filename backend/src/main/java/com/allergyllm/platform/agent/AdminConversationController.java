package com.allergyllm.platform.agent;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端 AI 对话审计与清理（/api/admin/** 已由安全配置限定 ADMIN 角色）。
 */
@RestController
@RequestMapping("/api/admin/ai")
public class AdminConversationController {

    private final AdminConversationService conversationService;
    private final AiAuditCleanupService cleanupService;
    private final AiStatsService statsService;

    public AdminConversationController(AdminConversationService conversationService,
                                       AiAuditCleanupService cleanupService,
                                       AiStatsService statsService) {
        this.conversationService = conversationService;
        this.cleanupService = cleanupService;
        this.statsService = statsService;
    }

    @Operation(summary = "AI 会话审计分页（仅管理员，可按用户名过滤）")
    @GetMapping("/conversations")
    public ApiResponse<PageView<AdminConversationService.ConversationAuditView>> conversations(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(conversationService.list(username, userId, page, size));
    }

    @Operation(summary = "会话消息回读（含证据/工具调用/回答来源，仅管理员）")
    @GetMapping("/conversations/{conversationId}/messages")
    public ApiResponse<PageView<AdminConversationService.MessageAuditView>> messages(
            @PathVariable Long conversationId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "200") int size) {
        return ApiResponse.ok(conversationService.messages(conversationId, page, size));
    }

    @Operation(summary = "会话工具调用审计（含脱敏检索词，仅管理员）")
    @GetMapping("/conversations/{conversationId}/tools")
    public ApiResponse<PageView<ToolAuditService.AuditView>> tools(
            @PathVariable Long conversationId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(conversationService.tools(conversationId, page, size));
    }

    @Operation(summary = "AI 质量统计（工具成功率/完成率/LLM 延迟与成本估算，仅管理员）")
    @GetMapping("/stats")
    public ApiResponse<AiStatsService.StatsView> stats(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(statsService.stats(days));
    }

    @Operation(summary = "审计保留策略（保留天数/自动清理开关）")
    @GetMapping("/audit-policy")
    public ApiResponse<AuditPolicyView> auditPolicy() {
        return ApiResponse.ok(new AuditPolicyView(cleanupService.getRetentionDays(),
                cleanupService.isCleanupEnabled()));
    }

    @Operation(summary = "手动清理超期审计数据（按配置保留天数，仅管理员）")
    @PostMapping("/cleanup")
    public ApiResponse<AiAuditCleanupService.CleanupResult> cleanup() {
        return ApiResponse.ok(cleanupService.cleanup(cleanupService.getRetentionDays()));
    }

    public record AuditPolicyView(int retentionDays, boolean cleanupEnabled) {
    }
}
