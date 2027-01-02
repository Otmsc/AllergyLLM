package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.GovernanceViews;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * 知识治理工作台接口（DEC-083 方案 6）：规则覆盖率、来源核验看板、药品图片完整性、审计日志检索/导出。
 */
@RestController
@RequestMapping("/api/admin/governance")
public class AdminGovernanceController {

    private final AdminGovernanceService governanceService;

    public AdminGovernanceController(AdminGovernanceService governanceService) {
        this.governanceService = governanceService;
    }

    @Operation(summary = "知识治理总览（规则覆盖/来源核验/图片完整性/导入/近期审计）")
    @GetMapping("/overview")
    public ApiResponse<GovernanceViews.OverviewView> overview() {
        return ApiResponse.ok(governanceService.overview());
    }

    @Operation(summary = "未覆盖 APPROVED 规则的成分列表（按关联药品数排序）")
    @GetMapping("/uncovered-ingredients")
    public ApiResponse<List<GovernanceViews.UncoveredIngredientView>> uncovered() {
        return ApiResponse.ok(governanceService.uncoveredIngredients());
    }

    @Operation(summary = "来源核验看板（药品/成分来源关联，按核验状态筛选）")
    @GetMapping("/source-links")
    public ApiResponse<PageView<GovernanceViews.SourceLinkBoardView>> sourceLinks(
            @RequestParam(required = false) String linkType,
            @RequestParam(required = false) String verifiedStatus,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(governanceService.listSourceLinks(linkType, verifiedStatus, page, size));
    }

    @Operation(summary = "药品图片完整性问题列表（缺失/占位图）")
    @GetMapping("/image-issues")
    public ApiResponse<PageView<GovernanceViews.ImageIssueView>> imageIssues(
            @RequestParam(required = false, defaultValue = "ALL") String issueType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(governanceService.listImageIssues(issueType, page, size));
    }

    @Operation(summary = "知识审计日志分页检索（实体/操作/操作人/关键词/日期）")
    @GetMapping("/audit-logs")
    public ApiResponse<PageView<GovernanceViews.AuditLogView>> auditLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(required = false) Long operatorUserId,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(governanceService.listAuditLogs(entityType, entityId, operatorUserId,
                operationType, keyword, from, to, page, size));
    }

    @Operation(summary = "导出知识审计日志 CSV（最多 5000 条）")
    @GetMapping(value = "/audit-logs/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> exportAuditLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(required = false) Long operatorUserId,
            @RequestParam(required = false) String operationType,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        String csv = governanceService.auditLogsCsv(entityType, entityId, operatorUserId,
                operationType, keyword, from, to);
        byte[] body = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"knowledge-audit-logs.csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }
}
