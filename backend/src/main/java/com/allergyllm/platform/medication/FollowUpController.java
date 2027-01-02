package com.allergyllm.platform.medication;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.medication.dto.FollowUpSummaryView;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profiles/{profileId}")
public class FollowUpController {

    private final FollowUpSummaryService followUpSummaryService;

    public FollowUpController(FollowUpSummaryService followUpSummaryService) {
        this.followUpSummaryService = followUpSummaryService;
    }

    @Operation(summary = "复诊摘要（过敏史/当前用药/用药计划/近期筛查与反应，供就诊沟通与打印）")
    @GetMapping("/follow-up-summary")
    public ApiResponse<FollowUpSummaryView> summary(@PathVariable Long profileId) {
        return ApiResponse.ok(followUpSummaryService.summary(
                SecurityUtils.currentUser().userId(), profileId));
    }
}
