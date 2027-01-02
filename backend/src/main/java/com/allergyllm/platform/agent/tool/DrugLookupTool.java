package com.allergyllm.platform.agent.tool;

import com.allergyllm.platform.agent.AgentSupport;
import com.allergyllm.platform.agent.AgentTool;
import com.allergyllm.platform.agent.ToolParamSpec;
import com.allergyllm.platform.agent.ToolRequest;
import com.allergyllm.platform.agent.ToolResult;
import com.allergyllm.platform.kg.KnowledgeQueryService;
import com.allergyllm.platform.kg.dto.KnowledgeViews;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具一：药品查询。输入药品名称/ID，返回基本信息、通用名及商品名、
 * 成分、说明书与数据来源（全部来自知识图谱只读查询）。
 */
@Component
public class DrugLookupTool implements AgentTool {

    public static final String NAME = "DRUG_LOOKUP";
    private static final int MAX_INSTRUCTION_CHARS = 200;

    private final AgentSupport support;
    private final KnowledgeQueryService knowledgeQueryService;

    public DrugLookupTool(AgentSupport support, KnowledgeQueryService knowledgeQueryService) {
        this.support = support;
        this.knowledgeQueryService = knowledgeQueryService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "查询药品基本信息、通用名/商品名、成分、说明书与数据来源";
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
        Map<String, Object> data = ToolResult.dataMap();
        data.put("drugId", detail.drug().drugId());
        data.put("genericName", detail.drug().genericName());
        data.put("brandName", detail.drug().brandName());
        data.put("dosageForm", detail.drug().dosageForm());
        data.put("strength", detail.drug().strength());
        data.put("manufacturer", detail.drug().manufacturer());
        data.put("approvalNo", detail.drug().approvalNo());
        data.put("labelVersion", detail.drug().labelVersion());
        data.put("ingredients", detail.ingredients().stream().map(ingredient -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("ingredientId", ingredient.ingredientId());
            item.put("standardName", ingredient.standardName());
            item.put("ingredientType", ingredient.ingredientType());
            item.put("description", ingredient.description());
            return item;
        }).toList());
        data.put("instructions", detail.instructions().stream().map(instruction -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("sectionTitle", instruction.sectionTitle());
            item.put("content", truncate(instruction.content(), MAX_INSTRUCTION_CHARS));
            item.put("reviewStatus", instruction.reviewStatus());
            item.put("formal", instruction.formal());
            return item;
        }).toList());
        data.put("sources", detail.evidence().stream().map(evidence -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("sourceName", evidence.sourceName());
            item.put("sourceType", evidence.sourceType());
            item.put("verifiedStatus", evidence.verifiedStatus());
            item.put("formal", evidence.formal());
            return item;
        }).toList());
        return ToolResult.ok(name(), data);
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max) + "…";
    }
}
