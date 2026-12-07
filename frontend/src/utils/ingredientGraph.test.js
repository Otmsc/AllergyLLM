import { describe, expect, it } from 'vitest'
import { buildIngredientGraph, MAX_INGREDIENTS } from './ingredientGraph'

const drug = {
  drugId: 1,
  genericName: '阿莫西林胶囊',
  ingredients: [
    { ingredientId: 11, name: '明胶', role: 'EXCIPIENT' },
    { ingredientId: 10, name: '阿莫西林', role: 'ACTIVE' }
  ]
}

describe('ingredientGraph', () => {
  it('只保留 APPROVED 关系，PENDING/REJECTED 不进图', () => {
    const graph = buildIngredientGraph(drug, {
      10: [
        { relationId: 1, allergenId: 20, allergenName: '青霉素类', reviewStatus: 'APPROVED', riskLevel: 'HIGH', matchType: 'DIRECT' },
        { relationId: 2, allergenId: 21, allergenName: '待审过敏原', reviewStatus: 'PENDING', riskLevel: 'HIGH' },
        { relationId: 3, allergenId: 22, allergenName: '被驳回过敏原', reviewStatus: 'REJECTED' }
      ]
    })
    expect(graph.approvedCount).toBe(1)
    expect(graph.hasAllergens).toBe(true)
    expect(graph.nodes.some((n) => n.name === '青霉素类')).toBe(true)
    expect(graph.nodes.some((n) => n.name === '待审过敏原')).toBe(false)
    expect(graph.nodes.some((n) => n.name === '被驳回过敏原')).toBe(false)
  })

  it('有效成分排在辅料前，药品节点唯一', () => {
    const graph = buildIngredientGraph(drug, {})
    const kinds = graph.nodes.map((n) => n.kind)
    expect(kinds[0]).toBe('drug')
    expect(graph.nodes[1].name).toBe('阿莫西林')
    expect(graph.nodes[2].name).toBe('明胶')
    expect(graph.nodes.filter((n) => n.kind === 'drug')).toHaveLength(1)
    expect(graph.ingredientCount).toBe(2)
  })

  it('同一过敏原被多个成分命中时节点去重、边保留', () => {
    const multi = {
      drugId: 2,
      genericName: '复方药',
      ingredients: [
        { ingredientId: 10, name: '成分A', role: 'ACTIVE' },
        { ingredientId: 12, name: '成分B', role: 'ACTIVE' }
      ]
    }
    const rel = { allergenId: 20, allergenName: '青霉素类', reviewStatus: 'APPROVED', riskLevel: 'HIGH' }
    const graph = buildIngredientGraph(multi, { 10: [rel], 12: [{ ...rel, relationId: 9 }] })
    expect(graph.nodes.filter((n) => n.kind === 'allergen')).toHaveLength(1)
    expect(graph.edges.filter((e) => e.kind === 'relation')).toHaveLength(2)
    expect(graph.approvedCount).toBe(2)
  })

  it('无已审核关系时 hasAllergens=false，成分数超上限被截断', () => {
    const many = {
      drugId: 3,
      genericName: '多成分药',
      ingredients: Array.from({ length: 15 }, (_, i) => ({
        ingredientId: 100 + i, name: `成分${i}`, role: 'ACTIVE'
      }))
    }
    const graph = buildIngredientGraph(many, {})
    expect(graph.hasAllergens).toBe(false)
    expect(graph.ingredientCount).toBe(MAX_INGREDIENTS)
    expect(graph.nodes.filter((n) => n.kind === 'ingredient')).toHaveLength(MAX_INGREDIENTS)
  })
})
