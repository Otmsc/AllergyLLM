package com.allergyllm.platform.rag;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.rag.dto.RagSearchRequest;
import com.allergyllm.platform.rag.dto.RagViews;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rag")
public class RagSearchController {

    private final RagSearchService searchService;
    private final RagStatusService statusService;

    public RagSearchController(RagSearchService searchService, RagStatusService statusService) {
        this.searchService = searchService;
        this.statusService = statusService;
    }

    @Operation(summary = "混合 RAG 检索（BM25 + 向量 + 知识图谱增强）")
    @PostMapping("/search")
    public ApiResponse<RagViews.RagSearchResponse> search(@Valid @RequestBody RagSearchRequest request) {
        return ApiResponse.ok(searchService.search(SecurityUtils.currentUser(), request));
    }

    @Operation(summary = "RAG 运行状态、文档统计、向量模型与阈值")
    @GetMapping("/status")
    public ApiResponse<RagViews.RagStatusView> status() {
        return ApiResponse.ok(statusService.status());
    }
}
