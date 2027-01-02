package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.AdminMedicationView;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/medications")
public class AdminMedicationController {

    private final AdminMedicationService adminMedicationService;

    public AdminMedicationController(AdminMedicationService adminMedicationService) {
        this.adminMedicationService = adminMedicationService;
    }

    @Operation(summary = "管理端用药记录分页查询")
    @GetMapping
    public ApiResponse<PageView<AdminMedicationView>> list(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String drugName,
            @RequestParam(required = false) String reactionType,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminMedicationService.list(
                fromDate, toDate, drugName, reactionType, userId, page, size));
    }
}
