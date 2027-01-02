package com.allergyllm.platform.kg;

import com.allergyllm.platform.common.ApiResponse;
import com.allergyllm.platform.kg.dto.KnowledgeGraphView;
import com.allergyllm.platform.screening.ScreeningService;
import com.allergyllm.platform.common.BizException;
import com.allergyllm.platform.common.ErrorCode;
import com.allergyllm.platform.common.PageView;
import com.allergyllm.platform.kg.dto.KnowledgeViews;
import com.allergyllm.platform.security.AuthUser;
import com.allergyllm.platform.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeGraphController {

    private final KnowledgeQueryService queryService;
    private final ScreeningService screeningService;

    public KnowledgeGraphController(KnowledgeQueryService queryService,
                                    ScreeningService screeningService) {
        this.queryService = queryService;
        this.screeningService = screeningService;
    }

    @Operation(summary = "知识图谱可视化数据（药品→成分→过敏原，可按筛查记录高亮命中路径）")
    @GetMapping("/graph")
    public ApiResponse<KnowledgeGraphView> graph(
            @RequestParam(required = false) Long drugId,
            @RequestParam(required = false) Long screeningId,
            @RequestParam(defaultValue = "false") boolean includePending) {
        AuthUser user = SecurityUtils.currentUser();
        boolean admin = "ADMIN".equals(user.roleCode());
        if (includePending && !admin) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可查看未审核关系");
        }
        if (screeningId != null && !admin) {
            screeningService.get(user.userId(), screeningId);
        }
        return ApiResponse.ok(queryService.graph(drugId, screeningId, includePending && admin));
    }

    @Operation(summary = "按名称/商品名/别名分页查询药品")
    @GetMapping("/drugs")
    public ApiResponse<PageView<KnowledgeViews.DrugSummary>> searchDrugs(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(queryService.searchDrugs(keyword, page, size));
    }

    @Operation(summary = "药品知识详情（成分、说明书段落、证据）")
    @GetMapping("/drugs/{drugId}")
    public ApiResponse<KnowledgeViews.DrugDetail> getDrug(@PathVariable Long drugId) {
        return ApiResponse.ok(queryService.getDrug(drugId));
    }

    @Operation(summary = "查询药品所含成分")
    @GetMapping("/drugs/{drugId}/ingredients")
    public ApiResponse<List<KnowledgeViews.IngredientItem>> listDrugIngredients(@PathVariable Long drugId) {
        return ApiResponse.ok(queryService.listDrugIngredients(drugId));
    }

    @Operation(summary = "成分详情（类别、涉及药品、过敏原关系）")
    @GetMapping("/ingredients/{ingredientId}")
    public ApiResponse<KnowledgeViews.IngredientDetail> getIngredient(@PathVariable Long ingredientId) {
        return ApiResponse.ok(queryService.getIngredient(ingredientId));
    }

    @Operation(summary = "查询成分关联的过敏原（含审核状态）")
    @GetMapping("/ingredients/{ingredientId}/allergens")
    public ApiResponse<PageView<KnowledgeViews.RelationItem>> listIngredientAllergens(
            @PathVariable Long ingredientId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(queryService.listIngredientAllergens(ingredientId, page, size));
    }

    @Operation(summary = "过敏原详情（相关反应与证据）")
    @GetMapping("/allergens/{allergenId}")
    public ApiResponse<KnowledgeViews.AllergenDetail> getAllergen(@PathVariable Long allergenId) {
        return ApiResponse.ok(queryService.getAllergen(allergenId));
    }

    @Operation(summary = "查询过敏原关联的证据来源")
    @GetMapping("/allergens/{allergenId}/evidence")
    public ApiResponse<PageView<KnowledgeViews.EvidenceItem>> listAllergenEvidence(
            @PathVariable Long allergenId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(queryService.listAllergenEvidence(allergenId, page, size));
    }

    @Operation(summary = "查询药品与过敏原之间的已审核关系路径")
    @GetMapping("/drugs/{drugId}/allergens/{allergenId}/path")
    public ApiResponse<KnowledgeViews.PathResult> getPath(
            @PathVariable Long drugId,
            @PathVariable Long allergenId,
            @RequestParam(defaultValue = "false") boolean includeUnreviewed) {
        if (includeUnreviewed && !isAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员可查看未审核关系");
        }
        return ApiResponse.ok(queryService.getDrugAllergenPath(drugId, allergenId, includeUnreviewed));
    }

    @Operation(summary = "查询单条知识关系的来源与审核状态")
    @GetMapping("/relations/{relationId}")
    public ApiResponse<KnowledgeViews.RelationItem> getRelation(@PathVariable Long relationId) {
        return ApiResponse.ok(queryService.getRelation(relationId));
    }

    @Operation(summary = "查询启用的药物类别")
    @GetMapping("/categories")
    public ApiResponse<List<KnowledgeViews.CategoryItem>> listCategories() {
        return ApiResponse.ok(queryService.listCategories());
    }

    private boolean isAdmin() {
        AuthUser user = SecurityUtils.currentUser();
        return "ADMIN".equals(user.roleCode());
    }
}
