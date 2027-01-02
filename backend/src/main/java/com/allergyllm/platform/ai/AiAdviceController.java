package com.allergyllm.platform.ai;

import com.allergyllm.platform.ai.dto.AiAdviceView;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/screenings/{screeningId}/advice")
public class AiAdviceController {

    private final AiAdviceService aiAdviceService;

    public AiAdviceController(AiAdviceService aiAdviceService) {
        this.aiAdviceService = aiAdviceService;
    }

    @Operation(summary = "读取筛查的 AI 辅助建议（无记录返回空）")
    @GetMapping
    public ApiResponse<AiAdviceView> latest(@PathVariable Long screeningId) {
        return ApiResponse.ok(aiAdviceService.latest(SecurityUtils.currentUser().userId(), screeningId));
    }

    @Operation(summary = "生成筛查的 AI 辅助建议")
    @PostMapping
    public ApiResponse<AiAdviceView> generate(@PathVariable Long screeningId) {
        return ApiResponse.ok(aiAdviceService.generate(SecurityUtils.currentUser().userId(), screeningId));
    }
}
