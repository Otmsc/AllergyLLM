package com.allergyllm.platform.screening;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.screening.dto.ScreeningEvidenceView;
import com.allergyllm.platform.screening.dto.ScreeningRequest;
import com.allergyllm.platform.screening.dto.ScreeningView;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/screenings")
public class ScreeningController {

    private final ScreeningService screeningService;
    private final ScreeningEvidenceService evidenceService;

    public ScreeningController(ScreeningService screeningService, ScreeningEvidenceService evidenceService) {
        this.screeningService = screeningService;
        this.evidenceService = evidenceService;
    }

    @Operation(summary = "发起药物过敏风险筛查")
    @PostMapping
    public ApiResponse<ScreeningView> create(@Valid @RequestBody ScreeningRequest request) {
        return ApiResponse.ok(screeningService.create(SecurityUtils.currentUser().userId(), request));
    }

    @Operation(summary = "查询档案的筛查历史")
    @GetMapping
    public ApiResponse<PageView<ScreeningView>> list(
            @RequestParam Long profileId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(screeningService.list(SecurityUtils.currentUser().userId(), profileId, page, size));
    }

    @Operation(summary = "获取筛查结果与明细")
    @GetMapping("/{screeningId}")
    public ApiResponse<ScreeningView> get(@PathVariable Long screeningId) {
        return ApiResponse.ok(screeningService.get(SecurityUtils.currentUser().userId(), screeningId));
    }

    @Operation(summary = "获取筛查统一证据包（结论/规则链/来源原文/缺口）")
    @GetMapping("/{screeningId}/evidence")
    public ApiResponse<ScreeningEvidenceView> evidence(@PathVariable Long screeningId) {
        return ApiResponse.ok(evidenceService.get(SecurityUtils.currentUser().userId(), screeningId));
    }
}
