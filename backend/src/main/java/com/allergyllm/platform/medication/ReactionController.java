package com.allergyllm.platform.medication;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.medication.dto.ReactionRequest;
import com.allergyllm.platform.medication.dto.ReactionView;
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
@RequestMapping("/api/profiles/{profileId}/reactions")
public class ReactionController {

    private final MedicationService medicationService;

    public ReactionController(MedicationService medicationService) {
        this.medicationService = medicationService;
    }

    @Operation(summary = "查询档案的过敏反应日志")
    @GetMapping
    public ApiResponse<PageView<ReactionView>> list(
            @PathVariable Long profileId,
            @RequestParam(required = false) Long medicationId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(medicationService.listReactions(
                SecurityUtils.currentUser().userId(), profileId, medicationId, page, size));
    }

    @Operation(summary = "新增过敏反应日志")
    @PostMapping
    public ApiResponse<ReactionView> create(@PathVariable Long profileId,
                                            @Valid @RequestBody ReactionRequest request) {
        return ApiResponse.ok(medicationService.createReaction(
                SecurityUtils.currentUser().userId(), profileId, request));
    }

    @Operation(summary = "更新过敏反应日志")
    @PutMapping("/{reactionId}")
    public ApiResponse<ReactionView> update(@PathVariable Long profileId,
                                            @PathVariable Long reactionId,
                                            @Valid @RequestBody ReactionRequest request) {
        return ApiResponse.ok(medicationService.updateReaction(
                SecurityUtils.currentUser().userId(), profileId, reactionId, request));
    }

    @Operation(summary = "删除过敏反应日志")
    @DeleteMapping("/{reactionId}")
    public ApiResponse<Void> delete(@PathVariable Long profileId,
                                    @PathVariable Long reactionId) {
        medicationService.deleteReaction(
                SecurityUtils.currentUser().userId(), profileId, reactionId);
        return ApiResponse.ok();
    }
}
