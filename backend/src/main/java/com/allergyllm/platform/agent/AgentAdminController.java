package com.allergyllm.platform.agent;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端 Agent 工具调用审计（/api/admin/** 已由安全配置限定 ADMIN 角色）。
 */
@RestController
@RequestMapping("/api/admin/agent")
public class AgentAdminController {

    private final ToolAuditService auditService;

    public AgentAdminController(ToolAuditService auditService) {
        this.auditService = auditService;
    }

    @Operation(summary = "全量工具调用审计（仅管理员）")
    @GetMapping("/audit")
    public ApiResponse<PageView<ToolAuditService.AuditView>> audit(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(auditService.listAll(page, size));
    }
}
