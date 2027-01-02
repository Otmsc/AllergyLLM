package com.allergyllm.platform.rag.query;

import com.allergyllm.platform.knowledge.Drug;
import com.allergyllm.platform.kg.KnowledgeQueryService;
import com.allergyllm.platform.kg.dto.KnowledgeViews;
import com.allergyllm.platform.rag.dto.RagViews;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 调用第二阶段知识图谱查询服务，返回药品/成分/过敏原之间的已审核关系路径与来源。
 * 不在 RAG 层做任何推理补全：未审核关系保留 PENDING/formal=false，未知关系不返回。
 */
@Component
public class RagGraphEnhancer {

    private final KnowledgeQueryService knowledgeQueryService;
    private final KnowledgeDictionary dictionary;

    public RagGraphEnhancer(KnowledgeQueryService knowledgeQueryService,
                            KnowledgeDictionary dictionary) {
        this.knowledgeQueryService = knowledgeQueryService;
        this.dictionary = dictionary;
    }

    public List<RagViews.RelationItem> enhance(List<RagViews.EntityItem> entities,
                                               boolean includeUnreviewed) {
        Map<Long, RagViews.RelationItem> unique = new LinkedHashMap<>();
        for (RagViews.EntityItem entity : entities) {
            List<KnowledgeViews.RelationItem> relations = switch (entity.type()) {
                case "DRUG" -> knowledgeQueryService.listDrugRelations(entity.id(), includeUnreviewed);
                case "INGREDIENT" -> knowledgeQueryService.listIngredientRelations(entity.id(),
                        includeUnreviewed);
                case "ALLERGEN" -> knowledgeQueryService.listAllergenRelations(entity.id(),
                        includeUnreviewed);
                default -> List.of();
            };
            String drugName = null;
            Long drugId = null;
            if ("DRUG".equals(entity.type())) {
                Drug drug = dictionary.drug(entity.id());
                drugName = drug == null ? entity.name() : drug.getGenericName();
                drugId = entity.id();
            }
            for (KnowledgeViews.RelationItem relation : relations) {
                unique.putIfAbsent(relation.relationId(),
                        toView(relation, drugId, drugName));
            }
        }
        return unique.values().stream()
                .sorted(Comparator.comparing((RagViews.RelationItem item) -> !item.formal())
                        .thenComparing(RagViews.RelationItem::relationId))
                .toList();
    }

    private RagViews.RelationItem toView(KnowledgeViews.RelationItem relation, Long drugId,
                                         String drugName) {
        String path = drugName == null
                ? relation.ingredientName() + " → " + relation.allergenName()
                : drugName + " → " + relation.ingredientName() + " → " + relation.allergenName();
        return new RagViews.RelationItem(relation.relationId(), drugId, drugName,
                relation.ingredientId(), relation.ingredientName(),
                relation.allergenId(), relation.allergenName(), relation.matchType(),
                relation.riskLevel(), relation.matchBasis(), path, relation.reviewStatus(),
                relation.formal(), toEvidence(relation.source()));
    }

    private RagViews.EvidenceItem toEvidence(KnowledgeViews.EvidenceItem source) {
        if (source == null) {
            return null;
        }
        return new RagViews.EvidenceItem("KNOWLEDGE_SOURCE", null, null, source.sourceId(),
                source.sourceName(), source.sourceType(), source.publisher(), source.documentTitle(),
                source.documentNo(), source.sourceUrl(), source.revisionDate(), source.licenseNote(),
                source.linkedEntityType(), source.linkedEntityId(), source.verifiedStatus(),
                source.formal());
    }
}
