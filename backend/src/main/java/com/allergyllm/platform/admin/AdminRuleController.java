package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.AdminRuleView;
import com.allergyllm.platform.admin.dto.RuleCreateRequest;
import com.allergyllm.platform.admin.dto.GovernanceViews;
import com.allergyllm.platform.admin.dto.RuleRevertRequest;
import com.allergyllm.platform.admin.dto.RuleReviewRequest;
import com.allergyllm.platform.admin.dto.RuleEvidenceRequest;
import com.allergyllm.platform.admin.dto.RuleAiPreReviewView;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.security.SecurityUtils;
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

    @Operation(summary = "维护规则证据字段（证据等级/原文摘录/定位）")
    @PutMapping("/{relationId}/evidence")
    public ApiResponse<AdminRuleView> updateEvidence(@PathVariable Long relationId,
                                                     @Valid @RequestBody RuleEvidenceRequest request) {
        return ApiResponse.ok(knowledgeService.updateRuleEvidence(
                SecurityUtils.currentUser().userId(), relationId, request));
    }

    @Operation(summary = "查看规则 AI 预审报告")
    @GetMapping("/{relationId}/ai-pre-review")
    public ApiResponse<RuleAiPreReviewView> aiPreReview(@PathVariable Long relationId) {
        return ApiResponse.ok(knowledgeService.rulePreReview(relationId));
    }

    @Operation(summary = "重试规则 AI 预审")
    @PostMapping("/{relationId}/ai-pre-review/retry")
    public ApiResponse<RuleAiPreReviewView> retryAiPreReview(@PathVariable Long relationId) {
        return ApiResponse.ok(knowledgeService.retryRulePreReview(
                SecurityUtils.currentUser().userId(), relationId));
    }

    @Operation(summary = "批量提交存量规则 AI 预审（只出报告，不改规则状态）")
    @PostMapping("/ai-pre-review/batch")
    public ApiResponse<java.util.Map<String, Object>> batchAiPreReview() {
        int queued = knowledgeService.enqueueAllRulePreReview(SecurityUtils.currentUser().userId());
        return ApiResponse.ok(java.util.Map.of("queued", queued));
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
