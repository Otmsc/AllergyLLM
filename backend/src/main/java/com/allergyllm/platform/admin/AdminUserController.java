package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.AdminUserView;
import com.allergyllm.platform.admin.dto.UserPasswordResetRequest;
import com.allergyllm.platform.admin.dto.UserStatusRequest;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @Operation(summary = "管理端用户分页查询")
    @GetMapping
    public ApiResponse<PageView<AdminUserView>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String roleCode,
            @RequestParam(required = false) Integer accountStatus,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminUserService.list(keyword, roleCode, accountStatus, page, size));
    }

    @Operation(summary = "重置用户密码")
    @PutMapping("/{userId}/password")
    public ApiResponse<AdminUserView> resetPassword(@PathVariable Long userId,
                                                    @Valid @RequestBody UserPasswordResetRequest request) {
        return ApiResponse.ok(adminUserService.resetPassword(
                SecurityUtils.currentUser().userId(), userId, request.password()));
    }

    @Operation(summary = "启用或停用用户账号")
    @PutMapping("/{userId}/status")
    public ApiResponse<AdminUserView> updateStatus(@PathVariable Long userId,
                                                   @Valid @RequestBody UserStatusRequest request) {
        return ApiResponse.ok(adminUserService.updateStatus(
                SecurityUtils.currentUser().userId(), userId, request.accountStatus()));
    }
}
