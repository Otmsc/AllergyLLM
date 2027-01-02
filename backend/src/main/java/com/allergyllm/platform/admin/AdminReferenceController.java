package com.allergyllm.platform.admin;

import com.allergyllm.platform.admin.dto.AdminAllergenView;
import com.allergyllm.platform.admin.dto.AdminIngredientView;
import com.allergyllm.platform.admin.dto.AllergenUpsertRequest;
import com.allergyllm.platform.admin.dto.IngredientUpsertRequest;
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

@RestController
@RequestMapping("/api/admin")
public class AdminReferenceController {

    private final AdminKnowledgeService knowledgeService;

    public AdminReferenceController(AdminKnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @Operation(summary = "管理端成分分页查询")
    @GetMapping("/ingredients")
    public ApiResponse<PageView<AdminIngredientView>> ingredients(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(knowledgeService.listIngredients(keyword, page, size));
    }

    @Operation(summary = "管理端过敏原分页查询")
    @GetMapping("/allergens")
    public ApiResponse<PageView<AdminAllergenView>> allergens(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(knowledgeService.listAllergens(keyword, page, size));
    }

    @Operation(summary = "新增成分")
    @PostMapping("/ingredients")
    public ApiResponse<AdminIngredientView> createIngredient(
            @Valid @RequestBody IngredientUpsertRequest request) {
        return ApiResponse.ok(knowledgeService.createIngredient(
                SecurityUtils.currentUser().userId(), request));
    }

    @Operation(summary = "编辑成分")
    @PutMapping("/ingredients/{ingredientId}")
    public ApiResponse<AdminIngredientView> updateIngredient(
            @PathVariable Long ingredientId,
            @Valid @RequestBody IngredientUpsertRequest request) {
        return ApiResponse.ok(knowledgeService.updateIngredient(
                SecurityUtils.currentUser().userId(), ingredientId, request));
    }

    @Operation(summary = "新增过敏原")
    @PostMapping("/allergens")
    public ApiResponse<AdminAllergenView> createAllergen(
            @Valid @RequestBody AllergenUpsertRequest request) {
        return ApiResponse.ok(knowledgeService.createAllergen(
                SecurityUtils.currentUser().userId(), request));
    }

    @Operation(summary = "编辑过敏原")
    @PutMapping("/allergens/{allergenId}")
    public ApiResponse<AdminAllergenView> updateAllergen(
            @PathVariable Long allergenId,
            @Valid @RequestBody AllergenUpsertRequest request) {
        return ApiResponse.ok(knowledgeService.updateAllergen(
                SecurityUtils.currentUser().userId(), allergenId, request));
    }

    @Operation(summary = "查看成分已关联的知识来源")
    @GetMapping("/ingredients/{ingredientId}/sources")
    public ApiResponse<java.util.List<SourceLinkView>> listIngredientSources(@PathVariable Long ingredientId) {
        return ApiResponse.ok(knowledgeService.listIngredientSources(ingredientId));
    }

    @Operation(summary = "为成分关联知识来源")
    @PostMapping("/ingredients/{ingredientId}/sources")
    public ApiResponse<SourceLinkView> addIngredientSource(@PathVariable Long ingredientId,
                                                           @Valid @RequestBody SourceLinkRequest request) {
        return ApiResponse.ok(knowledgeService.addIngredientSource(
                SecurityUtils.currentUser().userId(), ingredientId, request));
    }

    @Operation(summary = "更新成分来源关联（核验状态 / 主要来源 / 条目定位）")
    @PutMapping("/ingredients/{ingredientId}/sources/{linkId}")
    public ApiResponse<SourceLinkView> updateIngredientSource(@PathVariable Long ingredientId,
                                                              @PathVariable Long linkId,
                                                              @Valid @RequestBody SourceLinkRequest request) {
        return ApiResponse.ok(knowledgeService.updateIngredientSource(
                SecurityUtils.currentUser().userId(), ingredientId, linkId, request));
    }

    @Operation(summary = "取消成分来源关联")
    @DeleteMapping("/ingredients/{ingredientId}/sources/{linkId}")
    public ApiResponse<Void> removeIngredientSource(@PathVariable Long ingredientId,
                                                    @PathVariable Long linkId) {
        knowledgeService.removeIngredientSource(SecurityUtils.currentUser().userId(), ingredientId, linkId);
        return ApiResponse.ok();
    }
}
