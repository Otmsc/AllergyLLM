package com.hnucm.allergy.knowledge;

import com.hnucm.allergy.common.ApiResponse;
import com.hnucm.allergy.common.PageView;
import com.hnucm.allergy.knowledge.dto.DrugDetailView;
import com.hnucm.allergy.knowledge.dto.DrugSummaryView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/drugs")
public class DrugController {

    private final DrugService drugService;

    public DrugController(DrugService drugService) {
        this.drugService = drugService;
    }

    @Operation(summary = "按药品名称或别名搜索药品（本地优先 + 外部回填）")
    @GetMapping
    public ApiResponse<PageView<DrugSummaryView>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(drugService.search(keyword, page, size));
    }

    @Operation(summary = "常见药品列表（仅本地，不触发外部拉取）")
    @GetMapping("/registry")
    public ApiResponse<PageView<DrugSummaryView>> registry(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword) {
        if (keyword != null && !keyword.isBlank()) {
            return ApiResponse.ok(drugService.localSearch(keyword, page, size));
        }
        return ApiResponse.ok(drugService.registry(page, size));
    }

    @Operation(summary = "获取药品详情（含成分与来源）")
    @GetMapping("/{drugId}")
    public ApiResponse<DrugDetailView> detail(@PathVariable Long drugId) {
        return ApiResponse.ok(drugService.detail(drugId));
    }
}
