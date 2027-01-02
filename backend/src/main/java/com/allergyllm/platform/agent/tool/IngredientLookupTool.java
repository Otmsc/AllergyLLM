package com.allergyllm.platform.agent.tool;

import com.allergyllm.platform.agent.AgentSupport;
import com.allergyllm.platform.agent.AgentTool;
import com.allergyllm.platform.agent.ToolParamSpec;
import com.allergyllm.platform.agent.ToolRequest;
import com.allergyllm.platform.agent.ToolResult;
import com.allergyllm.platform.kg.KnowledgeQueryService;
import com.allergyllm.platform.kg.dto.KnowledgeViews;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具三：药物成分查询。输入药品 ID/名称，返回成分列表、成分关联的
 * 已审核过敏原关系（APPROVED 规则）及来源与审核状态。
 */
@Component
public class IngredientLookupTool implements AgentTool {

    public static final String NAME = "INGREDIENT_LOOKUP";

    private final AgentSupport support;
    private final KnowledgeQueryService knowledgeQueryService;

    public IngredientLookupTool(AgentSupport support, KnowledgeQueryService knowledgeQueryService) {
        this.support = support;
        this.knowledgeQueryService = knowledgeQueryService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "查询药品成分列表及成分关联的已审核过敏原关系（含来源与审核状态）";
    }

    @Override
    public List<ToolParamSpec> paramSchema() {
        return List.of(
                ToolParamSpec.optionalLong("drugId"),
                ToolParamSpec.optionalString("drugName", 100),
                ToolParamSpec.optionalString("question", 500));
    }

    @Override
    public ToolResult execute(ToolRequest request, ToolContext context) {
        Long drugId = request.longValue("drugId");
        String drugName = request.string("drugName");
        Long resolved = support.resolveDrugId(drugId, drugName, request.string("question"));
        if (resolved == null) {
            return ToolResult.fail(name(), "知识库中未找到该药品，请核对药品名称或提供药品 ID");
        }
        KnowledgeViews.DrugDetail detail = knowledgeQueryService.getDrug(resolved);
        List<Map<String, Object>> ingredients = detail.ingredients().stream().map(ingredient -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("ingredientId", ingredient.ingredientId());
            item.put("standardName", ingredient.standardName());
            item.put("ingredientType", ingredient.ingredientType());
            item.put("description", ingredient.description());
            item.put("categories", ingredient.categories().stream()
                    .map(KnowledgeViews.CategoryItem::categoryName).toList());
            List<KnowledgeViews.RelationItem> relations =
                    knowledgeQueryService.listIngredientRelations(ingredient.ingredientId(), false);
            item.put("allergenRelations", relations.stream().map(relation -> {
                Map<String, Object> rel = new LinkedHashMap<>();
                rel.put("relationId", relation.relationId());
                rel.put("allergenName", relation.allergenName());
                rel.put("matchType", relation.matchType());
                rel.put("riskLevel", relation.riskLevel());
                rel.put("matchBasis", relation.matchBasis());
                rel.put("reviewStatus", relation.reviewStatus());
                rel.put("sourceName", relation.source() == null ? null : relation.source().sourceName());
                return rel;
            }).toList());
            return item;
        }).toList();
        Map<String, Object> data = ToolResult.dataMap();
        data.put("drugId", detail.drug().drugId());
        data.put("drugName", detail.drug().genericName());
        data.put("ingredients", ingredients);
        data.put("note", "仅列出已审核（APPROVED）的过敏原关系；未审核关系不作为正式结论");
        return ToolResult.ok(name(), data);
    }
}
