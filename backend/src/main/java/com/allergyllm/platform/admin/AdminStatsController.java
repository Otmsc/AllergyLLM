package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.AdminStatsView;
import com.allergyllm.platform.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/stats")
public class AdminStatsController {

    private final AdminStatsService statsService;

    public AdminStatsController(AdminStatsService statsService) {
        this.statsService = statsService;
    }

    @Operation(summary = "管理端概览统计")
    @GetMapping
    public ApiResponse<AdminStatsView> stats() {
        return ApiResponse.ok(statsService.stats());
    }
}
