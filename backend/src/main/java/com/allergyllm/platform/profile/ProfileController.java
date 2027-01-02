package com.allergyllm.platform.profile;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.profile.dto.ProfileRequest;
import com.allergyllm.platform.profile.dto.ProfileView;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/profiles")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @Operation(summary = "查询可访问的档案列表")
    @GetMapping
    public ApiResponse<List<ProfileView>> list() {
        return ApiResponse.ok(profileService.listAccessible(SecurityUtils.currentUser().userId()));
    }

    @Operation(summary = "创建档案")
    @PostMapping
    public ApiResponse<ProfileView> create(@Valid @RequestBody ProfileRequest request) {
        return ApiResponse.ok(profileService.create(SecurityUtils.currentUser().userId(), request));
    }

    @Operation(summary = "获取档案详情")
    @GetMapping("/{profileId}")
    public ApiResponse<ProfileView> get(@PathVariable Long profileId) {
        return ApiResponse.ok(profileService.get(SecurityUtils.currentUser().userId(), profileId));
    }

    @Operation(summary = "更新档案")
    @PutMapping("/{profileId}")
    public ApiResponse<ProfileView> update(@PathVariable Long profileId,
                                           @Valid @RequestBody ProfileRequest request) {
        return ApiResponse.ok(profileService.update(SecurityUtils.currentUser().userId(), profileId, request));
    }

    @Operation(summary = "停用档案")
    @DeleteMapping("/{profileId}")
    public ApiResponse<Void> disable(@PathVariable Long profileId) {
        profileService.disable(SecurityUtils.currentUser().userId(), profileId);
        return ApiResponse.ok();
    }
}
