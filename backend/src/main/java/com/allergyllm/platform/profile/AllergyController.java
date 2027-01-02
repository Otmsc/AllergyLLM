package com.allergyllm.platform.profile;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.profile.dto.AllergyRequest;
import com.allergyllm.platform.profile.dto.AllergyView;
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
@RequestMapping("/api/profiles/{profileId}/allergies")
public class AllergyController {

    private final ProfileService profileService;

    public AllergyController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @Operation(summary = "查询档案的过敏记录")
    @GetMapping
    public ApiResponse<List<AllergyView>> list(@PathVariable Long profileId) {
        return ApiResponse.ok(profileService.listAllergies(
                SecurityUtils.currentUser().userId(), profileId));
    }

    @Operation(summary = "新增过敏记录")
    @PostMapping
    public ApiResponse<AllergyView> add(@PathVariable Long profileId,
                                        @Valid @RequestBody AllergyRequest request) {
        return ApiResponse.ok(profileService.addAllergy(
                SecurityUtils.currentUser().userId(), profileId, request));
    }

    @Operation(summary = "更新过敏记录")
    @PutMapping("/{allergyId}")
    public ApiResponse<AllergyView> update(@PathVariable Long profileId, @PathVariable Long allergyId,
                                           @Valid @RequestBody AllergyRequest request) {
        return ApiResponse.ok(profileService.updateAllergy(
                SecurityUtils.currentUser().userId(), profileId, allergyId, request));
    }

    @Operation(summary = "删除过敏记录")
    @DeleteMapping("/{allergyId}")
    public ApiResponse<Void> delete(@PathVariable Long profileId, @PathVariable Long allergyId) {
        profileService.deleteAllergy(SecurityUtils.currentUser().userId(), profileId, allergyId);
        return ApiResponse.ok();
    }
}
