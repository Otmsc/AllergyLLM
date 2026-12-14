/* 「药品 → 成分 → 过敏原」关系图数据构建。
   只把已审核（APPROVED）的知识图谱关系作为权威边；
   未审核关系不进图，未命中不等于安全（正式风险以筛查为准）。 */

export const MAX_INGREDIENTS = 10
export const MAX_ALLERGENS_PER_INGREDIENT = 6

function roleRank(role) {
  return role === 'ACTIVE' ? 0 : 1
}

export function buildIngredientGraph(drug, relationsByIngredient = {}) {
  const nodes = []
  const edges = []
  const seen = new Set()

  const drugName = drug?.genericName || drug?.fullName || '药品'
  const drugNodeId = `drug-${drug?.drugId ?? 'x'}`
  nodes.push({ id: drugNodeId, name: drugName, kind: 'drug' })
  seen.add(drugNodeId)

  const ingredients = [...(drug?.ingredients || [])]
    .filter((item) => item && item.ingredientId != null && item.name)
    .sort((a, b) => roleRank(a.role) - roleRank(b.role))
    .slice(0, MAX_INGREDIENTS)

  let approvedCount = 0

  for (const ing of ingredients) {
    const ingNodeId = `ing-${ing.ingredientId}`
    if (!seen.has(ingNodeId)) {
      nodes.push({ id: ingNodeId, name: ing.name, kind: 'ingredient', role: ing.role || '' })
      seen.add(ingNodeId)
    }
    edges.push({ source: drugNodeId, target: ingNodeId, kind: 'contains' })

    const relations = relationsByIngredient[ing.ingredientId] || relationsByIngredient[String(ing.ingredientId)] || []
    const approved = relations
      .filter((rel) => rel && rel.reviewStatus === 'APPROVED' && rel.allergenId != null && rel.allergenName)
      .slice(0, MAX_ALLERGENS_PER_INGREDIENT)

    for (const rel of approved) {
      const allergenNodeId = `alg-${rel.allergenId}`
      if (!seen.has(allergenNodeId)) {
        nodes.push({
          id: allergenNodeId,
          name: rel.allergenName,
          kind: 'allergen',
          riskLevel: rel.riskLevel || 'UNKNOWN'
        })
        seen.add(allergenNodeId)
      }
      edges.push({
        source: ingNodeId,
        target: allergenNodeId,
        kind: 'relation',
        matchType: rel.matchType || '',
        riskLevel: rel.riskLevel || 'UNKNOWN',
        matchBasis: rel.matchBasis || ''
      })
      approvedCount += 1
    }
  }

  return {
    nodes,
    edges,
    ingredientCount: ingredients.length,
    approvedCount,
    hasAllergens: approvedCount > 0
  }
}
