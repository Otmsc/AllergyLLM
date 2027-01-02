package com.allergyllm.platform.consent;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me/consent")
public class ConsentController {

    private final ConsentService consentService;

    public ConsentController(ConsentService consentService) {
        this.consentService = consentService;
    }

    @Operation(summary = "查询当前敏感个人信息处理同意状态")
    @GetMapping
    public ApiResponse<ConsentService.ConsentView> status() {
        return ApiResponse.ok(consentService.status(SecurityUtils.currentUser().userId()));
    }

    @Operation(summary = "单独同意敏感个人信息处理（服务端落库，版本化）")
    @PostMapping
    public ApiResponse<ConsentService.ConsentView> agree() {
        return ApiResponse.ok(consentService.agree(SecurityUtils.currentUser().userId()));
    }

    @Operation(summary = "撤回同意（撤回后禁止新的健康数据写入与 LLM 档案外发）")
    @PostMapping("/withdraw")
    public ApiResponse<ConsentService.ConsentView> withdraw() {
        return ApiResponse.ok(consentService.withdraw(SecurityUtils.currentUser().userId()));
    }
}