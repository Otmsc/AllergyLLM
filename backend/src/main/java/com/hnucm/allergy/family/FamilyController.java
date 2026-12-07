package com.hnucm.allergy.family;

import com.hnucm.allergy.common.ApiResponse;
import com.hnucm.allergy.family.dto.AcceptInvitationRequest;
import com.hnucm.allergy.family.dto.FamilyMemberView;
import com.hnucm.allergy.family.dto.InvitationRequest;
import com.hnucm.allergy.family.dto.InvitationView;
import com.hnucm.allergy.security.SecurityUtils;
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

import java.util.List;

@RestController
@RequestMapping("/api/family")
public class FamilyController {

    private final FamilyService familyService;

    public FamilyController(FamilyService familyService) {
        this.familyService = familyService;
    }

    @Operation(summary = "生成家属邀请码（档案所有者）")
    @PostMapping("/invite")
    public ApiResponse<InvitationView> invite(@RequestParam Long profileId,
                                              @Valid @RequestBody InvitationRequest request) {
        return ApiResponse.ok(familyService.createInvitation(
                SecurityUtils.currentUser().userId(), profileId, request));
    }

    @Operation(summary = "被邀请人输入邀请码接受共享")
    @PostMapping("/accept")
    public ApiResponse<FamilyMemberView> accept(@Valid @RequestBody AcceptInvitationRequest request) {
        return ApiResponse.ok(familyService.acceptInvitation(
                SecurityUtils.currentUser().userId(), request));
    }

    @Operation(summary = "查看档案已绑定家属成员")
    @GetMapping("/members")
    public ApiResponse<List<FamilyMemberView>> members(@RequestParam Long profileId) {
        return ApiResponse.ok(familyService.listMembers(
                SecurityUtils.currentUser().userId(), profileId));
    }

    @Operation(summary = "撤销家属绑定 / 家属主动退出")
    @DeleteMapping("/members/{accessId}")
    public ApiResponse<Void> revoke(@PathVariable Long accessId) {
        familyService.revoke(SecurityUtils.currentUser().userId(), accessId);
        return ApiResponse.ok();
    }

    @Operation(summary = "升级/降级家属权限（档案所有者）")
    @PutMapping("/members/{accessId}/permission")
    public ApiResponse<FamilyMemberView> updatePermission(@RequestParam Long profileId,
                                                         @PathVariable Long accessId,
                                                         @RequestBody PermissionUpdateRequest request) {
        return ApiResponse.ok(familyService.updatePermission(
                SecurityUtils.currentUser().userId(), profileId, accessId,
                request.permissionCode()));
    }

    public record PermissionUpdateRequest(String permissionCode) {}

    @Operation(summary = "设置/清除家属备注（档案所有者）")
    @PutMapping("/members/{accessId}/remark")
    public ApiResponse<FamilyMemberView> updateRemark(@RequestParam Long profileId,
                                                      @PathVariable Long accessId,
                                                      @RequestBody RemarkUpdateRequest request) {
        return ApiResponse.ok(familyService.updateRemark(
                SecurityUtils.currentUser().userId(), profileId, accessId, request.remark()));
    }

    public record RemarkUpdateRequest(String remark) {}
}
