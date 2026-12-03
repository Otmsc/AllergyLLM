package com.hnucm.allergy.assistant;

import com.hnucm.allergy.assistant.dto.AssistantChatRequest;
import com.hnucm.allergy.assistant.dto.AssistantReplyView;
import com.hnucm.allergy.assistant.dto.AssistantStatusView;
import com.hnucm.allergy.common.ApiResponse;
import com.hnucm.allergy.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @Operation(summary = "获取 AI 助手配置状态与建议问题")
    @GetMapping("/status")
    public ApiResponse<AssistantStatusView> status() {
        return ApiResponse.ok(assistantService.status());
    }

    @Operation(summary = "与 AI 助手对话（本地知识库检索 + 规则结果，模型失败自动降级）")
    @PostMapping("/chat")
    public ApiResponse<AssistantReplyView> chat(@Valid @RequestBody AssistantChatRequest request) {
        return ApiResponse.ok(assistantService.chat(SecurityUtils.currentUser().userId(), request));
    }
}
