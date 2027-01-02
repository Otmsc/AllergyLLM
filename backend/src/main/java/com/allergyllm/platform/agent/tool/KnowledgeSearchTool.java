package com.allergyllm.platform.agent.tool;

import com.allergyllm.platform.agent.AgentTool;
import com.allergyllm.platform.agent.ToolParamSpec;
import com.allergyllm.platform.agent.ToolRequest;
import com.allergyllm.platform.agent.ToolResult;
import com.allergyllm.platform.rag.RagSearchService;
import com.allergyllm.platform.rag.dto.RagSearchRequest;
import com.allergyllm.platform.rag.dto.RagViews;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具五：知识库检索。复用混合 RAG 检索服务（仅 APPROVED 文档与关系），
 * 返回相关文档、专业知识片段、来源与审核状态。
 */
@Component
public class KnowledgeSearchTool implements AgentTool {

    public static final String NAME = "KNOWLEDGE_SEARCH";
    private static final int MAX_SNIPPET_CHARS = 200;

    private final RagSearchService ragSearchService;

    public KnowledgeSearchTool(RagSearchService ragSearchService) {
        this.ragSearchService = ragSearchService;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "检索已审核知识库文档与知识图谱关系，返回证据片段、来源与审核状态";
    }

    @Override
    public List<ToolParamSpec> paramSchema() {
        return List.of(ToolParamSpec.requiredString("question", 500));
    }

    @Override
    public ToolResult execute(ToolRequest request, ToolContext context) {
        String question = request.string("question");
        if (question == null || question.isBlank()) {
            return ToolResult.fail(name(), "缺少检索问题");
        }
        RagViews.RagSearchResponse response = ragSearchService.search(context.user(),
                new RagSearchRequest(question, 5, null, null, false, null));
        List<Map<String, Object>> documents = response.documents().stream().map(document -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("title", document.title());
            item.put("sourceName", document.sourceName());
            item.put("sourceType", document.sourceType());
            item.put("reviewStatus", document.reviewStatus());
            item.put("formal", document.formal());
            item.put("snippet", truncate(document.snippet(), MAX_SNIPPET_CHARS));
            return item;
        }).toList();
        List<Map<String, Object>> relations = response.relations().stream().map(relation -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("path", relation.path());
            item.put("matchType", relation.matchType());
            item.put("riskLevel", relation.riskLevel());
            item.put("reviewStatus", relation.reviewStatus());
            item.put("formal", relation.formal());
            return item;
        }).toList();
        Map<String, Object> data = ToolResult.dataMap();
        data.put("documents", documents);
        data.put("relations", relations);
        data.put("confidenceLevel", response.confidence().level());
        data.put("insufficientEvidence", response.insufficientEvidence());
        data.put("conflictNotes", response.confidence().conflictNotes());
        return ToolResult.ok(name(), data);
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max) + "…";
    }
}
