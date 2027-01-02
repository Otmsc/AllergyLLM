package com.allergyllm.platform.user;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.security.SecurityUtils;
import com.allergyllm.platform.user.dto.UserView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final AuthService authService;
    private final UserDataService userDataService;

    public UserController(AuthService authService, UserDataService userDataService) {
        this.authService = authService;
        this.userDataService = userDataService;
    }

    @Operation(summary = "获取当前登录用户")
    @GetMapping("/me")
    public ApiResponse<UserView> me() {
        return ApiResponse.ok(authService.me(SecurityUtils.currentUser().userId()));
    }

    @Operation(summary = "导出本人健康数据与同意记录（数据可携带权，DEC-076）")
    @GetMapping("/me/export")
    public ApiResponse<java.util.Map<String, Object>> export() {
        return ApiResponse.ok(userDataService.export(SecurityUtils.currentUser().userId()));
    }

    @Operation(summary = "注销账号：立即删除健康数据与 AI 数据并匿名化账号（DEC-076）")
    @org.springframework.web.bind.annotation.DeleteMapping("/me")
    public ApiResponse<Void> deleteAccount() {
        userDataService.deleteAccount(SecurityUtils.currentUser().userId());
        return ApiResponse.ok();
    }
}
