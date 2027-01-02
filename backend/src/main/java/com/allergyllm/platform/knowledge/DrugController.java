package com.allergyllm.platform.knowledge;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.knowledge.dto.DrugDetailView;
import com.allergyllm.platform.knowledge.dto.DrugSummaryView;
import com.allergyllm.platform.knowledge.dto.DrugRecognizeView;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/drugs")
public class DrugController {

    private final DrugService drugService;
    private final DrugRecognizeService recognizeService;

    public DrugController(DrugService drugService, DrugRecognizeService recognizeService) {
        this.drugService = drugService;
        this.recognizeService = recognizeService;
    }

    @Operation(summary = "按药品名称或别名搜索药品（仅本地库）")
    @GetMapping
    public ApiResponse<PageView<DrugSummaryView>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(drugService.search(keyword, page, size));
    }

    @Operation(summary = "常见药品列表（仅本地带图药品，中文药品优先）")
    @GetMapping("/registry")
    public ApiResponse<PageView<DrugSummaryView>> registry(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword) {
        if (keyword != null && !keyword.isBlank()) {
            return ApiResponse.ok(drugService.registrySearch(keyword, page, size));
        }
        return ApiResponse.ok(drugService.registry(page, size));
    }

    @Operation(summary = "获取药品详情（含成分与来源）")
    @GetMapping("/{drugId}")
    public ApiResponse<DrugDetailView> detail(@PathVariable Long drugId) {
        return ApiResponse.ok(drugService.detail(drugId));
    }

    @Operation(summary = "拍照识药：上传药品包装图片，返回候选药品（不做风险结论）")
    @PostMapping(value = "/recognize", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<DrugRecognizeView> recognize(@RequestParam("image") MultipartFile image) {
        return ApiResponse.ok(recognizeService.recognize(SecurityUtils.currentUser().userId(), image));
    }

    @Operation(summary = "拍照识药：用户确认候选药品（用于追溯识别药与确认药）")
    @PostMapping("/recognize/{jobId}/confirm")
    public ApiResponse<Void> confirm(@PathVariable Long jobId, @RequestBody RecognizeConfirmRequest request) {
        recognizeService.confirm(SecurityUtils.currentUser().userId(), jobId, request.drugId());
        return ApiResponse.ok(null);
    }

    @Operation(summary = "拍照识药：历史识别记录（最近 N 条有候选药品的作业，供回看与还原）")
    @GetMapping("/recognize/history")
    public ApiResponse<java.util.List<DrugRecognizeView.HistoryItem>> recognizeHistory(
            @RequestParam(defaultValue = "5") int limit) {
        return ApiResponse.ok(recognizeService.history(SecurityUtils.currentUser().userId(), limit));
    }

    public record RecognizeConfirmRequest(Long drugId) {
    }
}
