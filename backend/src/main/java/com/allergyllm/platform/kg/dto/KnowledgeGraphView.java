package com.allergyllm.platform.kg.dto;

import java.util.List;

/**
 * 知识图谱可视化返回结构（DEC-083）。
 * 节点分药品 / 成分 / 过敏原三层，边分“药品-成分（含辅料）”与“成分-过敏原规则”；
 * 规则边携带审核状态与 formal 标记，只有 APPROVED 规则进入正式结论。
 */
public record KnowledgeGraphView(
        List<GraphNode> nodes,
        List<GraphEdge> edges,
        GraphMeta meta) {

    public record GraphNode(
            String id,
            String type,
            Long refId,
            String label,
            String sublabel,
            String role) {
    }

    public record GraphEdge(
            String id,
            String type,
            String source,
            String target,
            Long relationId,
            String matchType,
            String riskLevel,
            String reviewStatus,
            boolean formal,
            String label) {
    }

    public record GraphMeta(
            String scope,
            Long drugId,
            Long screeningId,
            String title,
            boolean includesPending,
            int drugCount,
            int ingredientCount,
            int allergenCount,
            int ruleCount,
            int pendingRuleCount,
            List<String> hitEdgeIds,
            List<String> hitNodeIds) {
    }
}
