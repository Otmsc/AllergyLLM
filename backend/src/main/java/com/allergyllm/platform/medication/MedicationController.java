package com.allergyllm.platform.medication;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.medication.dto.MedicationRequest;
import com.allergyllm.platform.medication.dto.MedicationView;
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
@RequestMapping("/api/profiles/{profileId}/medications")
public class MedicationController {

    private final MedicationService medicationService;

    public MedicationController(MedicationService medicationService) {
        this.medicationService = medicationService;
    }

    @Operation(summary = "查询档案的用药记录")
    @GetMapping
    public ApiResponse<PageView<MedicationView>> list(
            @PathVariable Long profileId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(medicationService.listMedications(
                SecurityUtils.currentUser().userId(), profileId, page, size));
    }

    @Operation(summary = "新增用药记录")
    @PostMapping
    public ApiResponse<MedicationView> create(@PathVariable Long profileId,
                                              @Valid @RequestBody MedicationRequest request) {
        return ApiResponse.ok(medicationService.createMedication(
                SecurityUtils.currentUser().userId(), profileId, request));
    }

    @Operation(summary = "更新用药记录")
    @PutMapping("/{medicationId}")
    public ApiResponse<MedicationView> update(@PathVariable Long profileId,
                                              @PathVariable Long medicationId,
                                              @Valid @RequestBody MedicationRequest request) {
        return ApiResponse.ok(medicationService.updateMedication(
                SecurityUtils.currentUser().userId(), profileId, medicationId, request));
    }

    @Operation(summary = "删除用药记录")
    @DeleteMapping("/{medicationId}")
    public ApiResponse<Void> delete(@PathVariable Long profileId,
                                    @PathVariable Long medicationId) {
        medicationService.deleteMedication(
                SecurityUtils.currentUser().userId(), profileId, medicationId);
        return ApiResponse.ok();
    }
}
