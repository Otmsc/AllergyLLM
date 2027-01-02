package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.AdminDrugView;
import com.allergyllm.platform.admin.dto.DrugIngredientAddRequest;
import com.allergyllm.platform.admin.dto.DrugIngredientLinkView;
import com.allergyllm.platform.admin.dto.DrugUpsertRequest;
import com.allergyllm.platform.admin.dto.SourceLinkRequest;
import com.allergyllm.platform.admin.dto.SourceLinkView;
import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.common.PageView;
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

import java.util.List;

@RestController
@RequestMapping("/api/admin/drugs")
public class AdminDrugController {

    private final AdminKnowledgeService knowledgeService;

    public AdminDrugController(AdminKnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @Operation(summary = "管理端药品分页查询")
    @GetMapping
    public ApiResponse<PageView<AdminDrugView>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(knowledgeService.listDrugs(keyword, scope, page, size));
    }

    @Operation(summary = "新增药品")
    @PostMapping
    public ApiResponse<AdminDrugView> create(@Valid @RequestBody DrugUpsertRequest request) {
        return ApiResponse.ok(knowledgeService.createDrug(SecurityUtils.currentUser().userId(), request));
    }

    @Operation(summary = "编辑药品")
    @PutMapping("/{drugId}")
    public ApiResponse<AdminDrugView> update(@PathVariable Long drugId,
                                             @Valid @RequestBody DrugUpsertRequest request) {
        return ApiResponse.ok(knowledgeService.updateDrug(
                SecurityUtils.currentUser().userId(), drugId, request));
    }

    @Operation(summary = "查看药品已关联成分")
    @GetMapping("/{drugId}/ingredients")
    public ApiResponse<List<DrugIngredientLinkView>> listIngredients(@PathVariable Long drugId) {
        return ApiResponse.ok(knowledgeService.listDrugIngredients(drugId));
    }

    @Operation(summary = "为药品关联成分")
    @PostMapping("/{drugId}/ingredients")
    public ApiResponse<DrugIngredientLinkView> addIngredient(@PathVariable Long drugId,
                                                             @Valid @RequestBody DrugIngredientAddRequest request) {
        return ApiResponse.ok(knowledgeService.addDrugIngredient(
                SecurityUtils.currentUser().userId(), drugId, request));
    }

    @Operation(summary = "取消药品与成分的关联")
    @DeleteMapping("/{drugId}/ingredients/{linkId}")
    public ApiResponse<Void> removeIngredient(@PathVariable Long drugId, @PathVariable Long linkId) {
        knowledgeService.removeDrugIngredient(SecurityUtils.currentUser().userId(), drugId, linkId);
        return ApiResponse.ok();
    }

    @Operation(summary = "查看药品已关联的知识来源")
    @GetMapping("/{drugId}/sources")
    public ApiResponse<List<SourceLinkView>> listSources(@PathVariable Long drugId) {
        return ApiResponse.ok(knowledgeService.listDrugSources(drugId));
    }

    @Operation(summary = "为药品关联知识来源")
    @PostMapping("/{drugId}/sources")
    public ApiResponse<SourceLinkView> addSource(@PathVariable Long drugId,
                                                 @Valid @RequestBody SourceLinkRequest request) {
        return ApiResponse.ok(knowledgeService.addDrugSource(
                SecurityUtils.currentUser().userId(), drugId, request));
    }

    @Operation(summary = "更新药品来源关联（核验状态 / 主要来源 / 条目定位）")
    @PutMapping("/{drugId}/sources/{linkId}")
    public ApiResponse<SourceLinkView> updateSource(@PathVariable Long drugId, @PathVariable Long linkId,
                                                    @Valid @RequestBody SourceLinkRequest request) {
        return ApiResponse.ok(knowledgeService.updateDrugSource(
                SecurityUtils.currentUser().userId(), drugId, linkId, request));
    }

    @Operation(summary = "取消药品来源关联")
    @DeleteMapping("/{drugId}/sources/{linkId}")
    public ApiResponse<Void> removeSource(@PathVariable Long drugId, @PathVariable Long linkId) {
        knowledgeService.removeDrugSource(SecurityUtils.currentUser().userId(), drugId, linkId);
        return ApiResponse.ok();
    }
}
