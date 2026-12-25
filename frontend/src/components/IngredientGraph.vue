<template>
  <section class="ing-graph">
    <p v-if="loading" class="ing-graph__hint mono">正在加载成分与过敏原关联…</p>
    <template v-else>
      <div
        v-show="graph.nodes.length > 1"
        ref="chartEl"
        class="ing-graph__chart"
        :style="{ height: chartHeight + 'px' }"
        role="img"
        aria-label="药品成分与过敏原关系图"
      />
      <div v-if="graph.hasAllergens" class="ing-graph__legend mono">
        <span><i class="ing-graph__swatch" style="background:#B32E24"></i>高风险</span>
        <span><i class="ing-graph__swatch" style="background:#A96F16"></i>中风险</span>
        <span><i class="ing-graph__swatch" style="background:#2F4B3F"></i>低风险</span>
        <span><i class="ing-graph__swatch" style="background:#8A8477"></i>未分级</span>
      </div>
      <p v-if="failed" class="ing-graph__empty">过敏原关联加载失败，本次仅展示成分构成。</p>
      <p v-else-if="!graph.hasAllergens" class="ing-graph__empty">
        该药品成分暂未收录已审核的过敏原关联。未查询到关联不等于安全。
      </p>
      <p class="ing-graph__note">
        仅展示已审核的知识图谱关联，供理解成分构成参考，不构成风险结论；正式风险判定请使用平台筛查功能，并以医生、药师意见为准。
      </p>
    </template>
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { GraphChart } from 'echarts/charts'
import { TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { buildIngredientGraph } from '../utils/ingredientGraph'
import { INGREDIENT_ROLE_TEXT, MATCH_TYPE_TEXT, RISK_META } from '../utils/risk'

echarts.use([GraphChart, TooltipComponent, CanvasRenderer])

const props = defineProps({
  drug: { type: Object, default: null },
  // ingredientId -> 已审核关系列表（RelationItem），由父组件从知识图谱接口取得
  relations: { type: Object, default: () => ({}) },
  loading: { type: Boolean, default: false },
  failed: { type: Boolean, default: false }
})

const chartEl = ref(null)
let chart = null

const graph = computed(() => buildIngredientGraph(props.drug, props.relations))

const RISK_COLORS = {
  HIGH: '#B32E24',
  MEDIUM: '#A96F16',
  LOW: '#2F4B3F',
  UNKNOWN: '#8A8477'
}

const maxColumnCount = computed(() => {
  const counts = { drug: 0, ingredient: 0, allergen: 0 }
  for (const node of graph.value.nodes) counts[node.kind] += 1
  return Math.max(counts.drug, counts.ingredient, counts.allergen, 1)
})

// 高度随节点数增长但有上下限，避免动态内容撑爆布局
const chartHeight = computed(() => Math.max(240, Math.min(480, maxColumnCount.value * 36 + 70)))

function nodeColor(node) {
  if (node.kind === 'drug') return '#191E1B'
  if (node.kind === 'ingredient') return '#7B857D'
  return RISK_COLORS[node.riskLevel] || RISK_COLORS.UNKNOWN
}

function layoutNodes() {
  const columns = { drug: [], ingredient: [], allergen: [] }
  for (const node of graph.value.nodes) columns[node.kind].push(node)
  const step = 34
  const span = (maxColumnCount.value - 1) * step
  const xByKind = { drug: 0, ingredient: 150, allergen: 300 }

  const positioned = []
  for (const kind of ['drug', 'ingredient', 'allergen']) {
    const list = columns[kind]
    list.forEach((node, index) => {
      const y = list.length === 1
        ? span / 2
        : (span / (list.length - 1)) * index
      positioned.push({
        id: node.id,
        name: node.name,
        x: xByKind[kind],
        y,
        symbolSize: node.kind === 'drug' ? 30 : node.kind === 'ingredient' ? 20 : 16,
        itemStyle: { color: nodeColor(node), borderColor: '#F2EFE6', borderWidth: 2 },
        label: {
          show: true,
          position: 'bottom',
          distance: 5,
          fontSize: 15,
          color: '#4B554E',
          width: 86,
          overflow: 'truncate'
        },
        _kind: node.kind,
        _role: node.role,
        _risk: node.riskLevel
      })
    })
  }
  return positioned
}

function buildOption() {
  const nameById = new Map(graph.value.nodes.map((n) => [n.id, n.name]))
  const edges = graph.value.edges.map((edge) => ({
    source: edge.source,
    target: edge.target,
    lineStyle: edge.kind === 'relation'
      ? { color: RISK_COLORS[edge.riskLevel] || RISK_COLORS.UNKNOWN, width: 1.6, curveness: 0.12 }
      : { color: '#BCB7A6', width: 1, curveness: 0 },
    _edge: edge
  }))

  return {
    tooltip: {
      trigger: 'item',
      confine: true,
      textStyle: { fontSize: 18 },
      formatter(params) {
        if (params.dataType === 'edge') {
          const edge = params.data._edge
          const from = nameById.get(edge.source) || ''
          const to = nameById.get(edge.target) || ''
          if (edge.kind !== 'relation') return `${from} → ${to}`
          const match = MATCH_TYPE_TEXT[edge.matchType] || edge.matchType || '关联'
          const risk = RISK_META[edge.riskLevel]?.label || '未分级'
          const basis = edge.matchBasis ? `<br/>依据：${edge.matchBasis}` : ''
          return `${from} → ${to}<br/>${match} · ${risk}（已审核）${basis}`
        }
        const node = params.data
        if (node._kind === 'ingredient') {
          const role = INGREDIENT_ROLE_TEXT[node._role] || ''
          return `${node.name}${role ? `（${role}）` : ''}`
        }
        if (node._kind === 'allergen') {
          return `${node.name}（过敏原 · ${RISK_META[node._risk]?.label || '未分级'}）`
        }
        return node.name
      }
    },
    series: [
      {
        type: 'graph',
        layout: 'none',
        roam: false,
        data: layoutNodes(),
        edges,
        emphasis: { focus: 'adjacency', lineStyle: { width: 2.4 } },
        left: 40,
        right: 40,
        top: 16,
        bottom: 30
      }
    ]
  }
}

function render() {
  if (!chartEl.value || props.loading || graph.value.nodes.length <= 1) return
  if (!chart) chart = echarts.init(chartEl.value)
  chart.setOption(buildOption(), true)
  chart.resize()
}

function resize() {
  chart?.resize()
}

onMounted(() => {
  nextTick(render)
  window.addEventListener('resize', resize)
})

watch([() => props.drug, () => props.relations, () => props.loading], () => nextTick(render), { deep: true })

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  chart?.dispose()
  chart = null
})
</script>

<style scoped>
.ing-graph {
  margin-top: 8px;
}

.ing-graph__hint {
  padding: 14px 0;
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
}

.ing-graph__chart {
  width: 100%;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--card);
}

.ing-graph__legend {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin-top: 8px;
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
  letter-spacing: 0.05em;
}

.ing-graph__legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.ing-graph__swatch {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.ing-graph__empty {
  margin: 10px 0 0;
  padding: 10px 12px;
  border-left: 3px solid var(--unknown);
  background: var(--unknown-wash);
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
}

.ing-graph__note {
  margin: 10px 0 0;
  font-size: calc(11px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}
</style>
