package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.SourceUpsertRequest;
import com.allergyllm.platform.admin.dto.SourceView;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/sources")
public class AdminSourceController {

    private final AdminKnowledgeService knowledgeService;

    public AdminSourceController(AdminKnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @Operation(summary = "知识来源分页查询")
    @GetMapping
    public ApiResponse<PageView<SourceView>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sourceType,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(knowledgeService.listSources(keyword, sourceType, status, page, size));
    }

    @Operation(summary = "新建知识来源")
    @PostMapping
    public ApiResponse<SourceView> create(@Valid @RequestBody SourceUpsertRequest request) {
        return ApiResponse.ok(knowledgeService.createSource(
                SecurityUtils.currentUser().userId(), request));
    }

    @Operation(summary = "编辑知识来源")
    @PutMapping("/{sourceId}")
    public ApiResponse<SourceView> update(@PathVariable Long sourceId,
                                          @Valid @RequestBody SourceUpsertRequest request) {
        return ApiResponse.ok(knowledgeService.updateSource(
                SecurityUtils.currentUser().userId(), sourceId, request));
    }

    @Operation(summary = "停用知识来源（被规则引用时拒绝）")
    @DeleteMapping("/{sourceId}")
    public ApiResponse<Void> disable(@PathVariable Long sourceId) {
        knowledgeService.disableSource(SecurityUtils.currentUser().userId(), sourceId);
        return ApiResponse.ok();
    }
}
