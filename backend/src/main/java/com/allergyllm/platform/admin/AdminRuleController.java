package com.hnucm.allergy.admin;

import com.hnucm.allergy.admin.dto.AdminRuleView;
import com.hnucm.allergy.admin.dto.RuleCreateRequest;
import com.hnucm.allergy.admin.dto.GovernanceViews;
import com.hnucm.allergy.admin.dto.RuleRevertRequest;
import com.hnucm.allergy.admin.dto.RuleReviewRequest;
import com.hnucm.allergy.common.ApiResponse;
import com.hnucm.allergy.common.PageView;
import com.hnucm.allergy.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/rules")
public class AdminRuleController {

    private final AdminKnowledgeService knowledgeService;
    private final AdminGovernanceService governanceService;

    public AdminRuleController(AdminKnowledgeService knowledgeService,
                               AdminGovernanceService governanceService) {
        this.knowledgeService = knowledgeService;
        this.governanceService = governanceService;
    }

    @Operation(summary = "成分-过敏原规则分页查询（可按审核状态与关键词筛选）")
    @GetMapping
    public ApiResponse<PageView<AdminRuleView>> list(
            @RequestParam(required = false) String reviewStatus,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sourceStatus,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(knowledgeService.listRules(reviewStatus, keyword, sourceStatus, page, size));
    }

    @Operation(summary = "新建成分-过敏原规则（默认待审核）")
    @PostMapping
    public ApiResponse<AdminRuleView> create(@Valid @RequestBody RuleCreateRequest request) {
        return ApiResponse.ok(knowledgeService.createRule(SecurityUtils.currentUser().userId(), request));
    }

    @Operation(summary = "审核规则：PENDING → APPROVED / REJECTED")
    @PutMapping("/{relationId}/review")
    public ApiResponse<AdminRuleView> review(@PathVariable Long relationId,
                                             @Valid @RequestBody RuleReviewRequest request) {
        return ApiResponse.ok(knowledgeService.reviewRule(
                SecurityUtils.currentUser().userId(), relationId, request));
    }

    @Operation(summary = "规则审核历史（基于知识审计日志，含变更前后快照）")
    @GetMapping("/{relationId}/history")
    public ApiResponse<java.util.List<GovernanceViews.AuditLogView>> history(@PathVariable Long relationId) {
        return ApiResponse.ok(governanceService.ruleHistory(relationId));
    }

    @Operation(summary = "回滚规则到历史版本（恢复后重置为待审核，不直接生效）")
    @PostMapping("/{relationId}/revert")
    public ApiResponse<AdminRuleView> revert(@PathVariable Long relationId,
                                             @Valid @RequestBody RuleRevertRequest request) {
        return ApiResponse.ok(knowledgeService.revertRule(
                SecurityUtils.currentUser().userId(), relationId, request));
    }
}
