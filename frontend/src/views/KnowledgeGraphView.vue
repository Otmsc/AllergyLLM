<template>
  <div class="page kg-page">

    <header class="kg-head">
      <div>
        <h1>一盒药的成分，如何对上你的过敏史</h1>
      </div>
      <form class="kg-search" @submit.prevent="searchDrugs">
        <input
          v-model.trim="drugKeyword"
          class="input"
          type="search"
          placeholder="搜索药品通用名 / 商品名 / 别名"
          aria-label="搜索药品"
        />
        <button class="btn btn--primary btn--sm" type="submit" :disabled="searching">
          {{ searching ? '搜索中…' : '搜索' }}
        </button>
      </form>
    </header>

    <div v-if="drugOptions.length" class="kg-drugs">
      <span class="kg-drugs__cap mono">选择药品</span>
      <button
        v-for="item in drugOptions"
        :key="item.drugId"
        class="kg-drug-chip"
        :class="{ 'is-active': item.drugId === graph.meta?.drugId }"
        type="button"
        @click="selectDrug(item.drugId)"
      >
        {{ item.genericName }}
        <small v-if="item.brandName && item.brandName !== item.genericName">{{ item.brandName }}</small>
      </button>
    </div>

    <div v-if="loading" class="sheet">
      <div class="skeleton">
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
      </div>
    </div>

    <div v-else-if="error" class="state">
      <h2 class="state__title">知识图谱加载失败</h2>
      <p class="state__text">{{ error }}</p>
      <div class="state__actions">
        <button class="btn btn--primary btn--sm" type="button" @click="reloadGraph">重试</button>
        <router-link class="btn btn--ghost btn--sm" to="/search">去查药</router-link>
      </div>
    </div>

    <template v-else-if="graph.nodes.length">
      <div v-if="graph.meta.scope === 'SCREENING'" class="note kg-banner" :class="hitRuleCount ? 'note--high' : 'note--pencil'">
        <template v-if="hitRuleCount">
          来自筛查记录 #{{ graph.meta.screeningId }}：已高亮 {{ hitRuleCount }} 条命中路径（仅 APPROVED 规则参与结论）。
        </template>
        <template v-else>
          筛查记录 #{{ graph.meta.screeningId }} 未命中任何已审核规则；以下按普通药品图谱展示。未命中不代表确认安全。
        </template>
      </div>

      <div class="kg-toolbar">
        <div class="kg-toolbar__left">
          <label class="kg-check">
            <input v-model="showExcipients" type="checkbox" />
            显示辅料
          </label>
          <label class="kg-check">
            <input v-model="onlyHits" type="checkbox" :disabled="!activeHitEdges.size" />
            仅看命中路径
          </label>
          <label v-if="isAdmin" class="kg-check">
            <input v-model="includePending" type="checkbox" />
            显示待审 / 驳回规则（管理员）
          </label>
          <span v-if="!activeHitEdges.size" class="tiny">当前没有可高亮的命中路径</span>
        </div>
        <div class="kg-toolbar__right">
          <span class="kg-fixed-note mono">固定视图</span>
        </div>
      </div>

      <div class="kg-grid">
        <section class="kg-canvas" aria-label="药品成分过敏原知识图谱">
          <svg
            class="kg-svg"
            :viewBox="`0 0 ${layout.width} ${layout.height}`"
            role="img"
            aria-label="药品、成分与过敏原关系图"
          >
            <rect class="kg-bg" x="0" y="0" :width="layout.width" :height="layout.height" />
            <g>
              <g
                v-for="item in layout.edges"
                :key="item.edge.id"
                :class="edgeClasses(item.edge)"
                @click.stop="selectEdge(item.edge)"
              >
                <path class="kg-edge__line" :d="item.d" />
                <path class="kg-edge__hit" :d="item.d" />
                <g
                  v-if="item.edge.type === 'RULE'"
                  class="kg-edge__label"
                  :transform="`translate(${item.lx} ${item.ly})`"
                >
                  <rect
                    :x="-(labelWidth(item.edge) / 2)"
                    y="-23"
                    :width="labelWidth(item.edge)"
                    height="46"
                    rx="3"
                  />
                  <text x="0" y="11" text-anchor="middle">{{ edgeLabel(item.edge) }}</text>
                </g>
                <g
                  v-else-if="item.edge.label === '辅料'"
                  class="kg-edge__label kg-edge__label--soft"
                  :transform="`translate(${item.lx} ${item.ly})`"
                >
                  <rect x="-42" y="-23" width="84" height="46" rx="3" />
                  <text x="0" y="11" text-anchor="middle">辅料</text>
                </g>
              </g>

              <g
                v-for="node in layout.nodes"
                :key="node.id"
                :class="nodeClasses(node)"
                :transform="`translate(${layout.pos[node.id].x} ${layout.pos[node.id].y})`"
                tabindex="0"
                role="button"
                :aria-label="`查看${typeLabel(node)} ${node.label} 详情`"
                @click.stop="selectNode(node)"
                @keydown.enter.stop="selectNode(node)"
              >
                <rect :width="layout.pos[node.id].w" :height="layout.pos[node.id].h" rx="3" />
                <text class="kg-node__type" x="22" y="38">{{ typeLabel(node) }}</text>
                <text class="kg-node__title" x="22" y="88">{{ truncate(node.label, 9) }}</text>
                <text v-if="node.sublabel" class="kg-node__sub" x="22" y="128">
                  {{ truncate(node.sublabel, 12) }}
                </text>
                <circle v-if="activeHitNodes.has(node.id)" class="kg-node__hit" :cx="layout.pos[node.id].w - 24" cy="24" r="7.5" />
              </g>
            </g>
          </svg>

          <div class="kg-legend">
            <span class="kg-legend__item"><i class="swatch swatch--rule"></i>已审核规则</span>
            <span class="kg-legend__item"><i class="swatch swatch--pending"></i>待审/驳回（不参与结论）</span>
            <span class="kg-legend__item"><i class="swatch swatch--hit"></i>命中路径</span>
            <span class="kg-legend__item"><i class="swatch swatch--excipient"></i>辅料关联</span>
            <span class="kg-legend__note">图谱已固定 · 点击节点或连线查看依据</span>
          </div>
        </section>

        <aside class="kg-side">
          <section class="kg-card">
            <p class="kg-card__cap mono">SIMULATION</p>
            <h2>按档案过敏原模拟</h2>
            <p class="tiny">
              勾选过敏原，按图中 <b>APPROVED</b> 规则比对当前药品；仅演示规则命中，不写入筛查记录。
              <template v-if="profileAllergyHint">{{ profileAllergyHint }}。</template>
            </p>
            <div class="kg-chips">
              <button
                v-for="item in allergenChips"
                :key="item.allergenId"
                class="kg-allergen-chip"
                :class="{ 'is-on': activeAllergens.has(item.allergenId) }"
                type="button"
                :aria-pressed="activeAllergens.has(item.allergenId)"
                @click="toggleAllergen(item.allergenId)"
              >
                {{ item.label }}
              </button>
              <span v-if="!allergenChips.length" class="tiny">该药品暂无可模拟的过敏原规则。</span>
            </div>
            <div v-if="simulation.length" class="kg-sim-list">
              <div v-for="item in simulation" :key="item.allergenId" class="kg-sim-row" :class="`is-${item.risk.toLowerCase()}`">
                <span class="kg-sim-row__name">{{ item.name }}</span>
                <span class="kg-sim-row__tag">{{ simResultText(item) }}</span>
                <small v-if="item.risk !== 'NONE'">命中成分：{{ item.ingredients.join('、') }}</small>
                <small v-else>未命中当前药品的已审核规则；未命中不代表安全。</small>
              </div>
            </div>
          </section>

          <section class="kg-card kg-inspector">
            <p class="kg-card__cap mono">INSPECTOR</p>
            <div v-if="!selected" class="kg-empty">
              <h2>证据面板</h2>
              <p class="tiny">点击图中药品、成分、过敏原节点或规则连线，查看审核状态、匹配依据与来源证据。</p>
            </div>
            <div v-else-if="detailLoading" class="tiny">正在读取依据…</div>
            <div v-else-if="detailError" class="kg-empty">
              <p class="tiny">{{ detailError }}</p>
            </div>
            <template v-else-if="detail">
              <template v-if="detail.kind === 'DRUG'">
                <div class="kg-detail__head">
                  <span class="tag tag--safe">药品</span>
                  <h2>{{ detail.data.drug.genericName }}</h2>
                  <p class="tiny">
                    {{ detail.data.drug.brandName || detail.data.drug.englishName || '—' }} ·
                    {{ detail.data.drug.manufacturer || '厂商未填' }}
                  </p>
                </div>
                <dl class="kg-meta">
                  <div><dt>批准文号</dt><dd>{{ detail.data.drug.approvalNo || '—' }}</dd></div>
                  <div><dt>剂型 / 规格</dt><dd>{{ detail.data.drug.dosageForm || '—' }} {{ detail.data.drug.strength || '' }}</dd></div>
                  <div><dt>成分数</dt><dd>{{ detail.data.drug.ingredientCount }}</dd></div>
                  <div><dt>已审核规则</dt><dd>{{ detail.data.drug.approvedRelationCount }} 条</dd></div>
                </dl>
                <div class="kg-detail__sec">
                  <h3>所含成分</h3>
                  <div class="kg-taglist">
                    <span v-for="ing in detail.data.ingredients" :key="ing.ingredientId" class="tag" :class="ing.ingredientType === 'EXCIPIENT' ? 'tag--unknown' : 'tag--mid'">
                      {{ ing.standardName }}{{ ing.ingredientType === 'EXCIPIENT' ? ' · 辅料' : '' }}
                    </span>
                  </div>
                </div>
                <div v-if="detail.data.evidence?.length" class="kg-detail__sec">
                  <h3>来源证据</h3>
                  <div v-for="(ev, idx) in detail.data.evidence.slice(0, 6)" :key="`ev-${idx}`" class="kg-ev">
                    <b>{{ ev.sourceName }}</b>
                    <small>{{ ev.documentTitle || ev.sourceType }}{{ ev.verifiedStatus === 'VERIFIED' ? ' · 已核验' : ' · 待核验' }}</small>
                  </div>
                </div>
                <p class="kg-disclaimer">药品说明书与审核规则仅用于辅助判断，不替代医师或药师意见。</p>
              </template>

              <template v-else-if="detail.kind === 'INGREDIENT'">
                <div class="kg-detail__head">
                  <span class="tag tag--mid">{{ detail.data.ingredient.ingredientType === 'EXCIPIENT' ? '辅料' : '成分' }}</span>
                  <h2>{{ detail.data.ingredient.standardName }}</h2>
                  <p class="tiny">{{ detail.data.ingredient.englishName || '—' }}</p>
                </div>
                <p v-if="detail.data.ingredient.description" class="kg-desc">{{ detail.data.ingredient.description }}</p>
                <dl class="kg-meta">
                  <div><dt>涉及药品</dt><dd>{{ detail.data.ingredient.drugCount }} 种</dd></div>
                  <div><dt>关联规则</dt><dd>{{ detail.data.allergens?.length || 0 }} 条</dd></div>
                </dl>
                <div v-if="detail.data.allergens?.length" class="kg-detail__sec">
                  <h3>成分 → 过敏原规则</h3>
                  <div v-for="rel in detail.data.allergens" :key="rel.relationId" class="kg-rel">
                    <div class="kg-rel__top">
                      <b>{{ rel.allergenName }}</b>
                      <span class="tag" :class="riskTagClass(rel.riskLevel)">{{ riskLabel(rel.riskLevel) }}</span>
                      <span class="tag" :class="reviewTagClass(rel.reviewStatus)">{{ reviewLabel(rel.reviewStatus) }}</span>
                    </div>
                    <p class="tiny">{{ matchTypeLabel(rel.matchType) }} · {{ rel.matchBasis }}</p>
                    <p class="tiny">来源：{{ rel.source?.sourceName || '未关联来源' }}</p>
                  </div>
                </div>
                <div v-if="detail.data.drugs?.length" class="kg-detail__sec">
                  <h3>涉及药品</h3>
                  <p class="tiny">{{ detail.data.drugs.map((d) => d.genericName).join('、') }}</p>
                </div>
              </template>

              <template v-else-if="detail.kind === 'ALLERGEN'">
                <div class="kg-detail__head">
                  <span class="tag tag--unknown">过敏原</span>
                  <h2>{{ detail.data.standardName }}</h2>
                  <p class="tiny">{{ detail.data.categoryCode }} · 已审核关联 {{ detail.data.approvedRelationCount }} 条</p>
                </div>
                <p v-if="detail.data.description" class="kg-desc">{{ detail.data.description }}</p>
                <p v-if="detail.data.riskNote" class="note note--medium">{{ detail.data.riskNote }}</p>
                <div v-if="detail.data.reactions?.length" class="kg-detail__sec">
                  <h3>常见反应</h3>
                  <div v-for="(r, idx) in detail.data.reactions.slice(0, 6)" :key="`r-${idx}`" class="kg-ev">
                    <b>{{ r.reactionName }}</b>
                    <small>{{ r.relationType || '相关' }} · 严重度 {{ r.severityCode }} · {{ reviewLabel(r.reviewStatus) }}</small>
                  </div>
                </div>
              </template>

              <template v-else-if="detail.kind === 'RULE'">
                <div class="kg-detail__head">
                  <span class="tag" :class="reviewTagClass(detail.data.reviewStatus)">{{ reviewLabel(detail.data.reviewStatus) }}</span>
                  <h2>{{ detail.data.ingredientName }} → {{ detail.data.allergenName }}</h2>
                  <p class="tiny">
                    {{ matchTypeLabel(detail.data.matchType) }} · {{ riskLabel(detail.data.riskLevel) }} · 规则 #{{ detail.data.relationId }}
                  </p>
                </div>
                <p class="kg-desc">{{ detail.data.matchBasis }}</p>
                <div class="kg-detail__sec">
                  <h3>匹配方式说明</h3>
                  <p class="tiny">{{ matchTypeHint(detail.data.matchType) }}</p>
                </div>
                <div class="kg-detail__sec">
                  <h3>证据等级与原文</h3>
                  <p class="tiny">
                    证据等级：{{ detail.data.evidenceLevel ? evidenceLevelLabel(detail.data.evidenceLevel) : '未标注' }}
                    <template v-if="detail.data.evidenceLocator"> · 定位：{{ detail.data.evidenceLocator }}</template>
                  </p>
                  <p v-if="detail.data.evidenceQuote" class="kg-desc">“{{ detail.data.evidenceQuote }}”</p>
                  <p v-else class="tiny">该规则尚未补录来源原文摘录。</p>
                  <button class="btn btn--ghost btn--xs" type="button" style="margin-top: 8px"
                          @click="openRelationEvidence">查看证据与分析 →</button>
                </div>
                <div class="kg-detail__sec">
                  <h3>来源证据</h3>
                  <div v-if="detail.data.source" class="kg-ev">
                    <b>{{ detail.data.source.sourceName }}</b>
                    <small>
                      {{ detail.data.source.sourceType }}
                      <template v-if="detail.data.source.documentTitle"> · {{ detail.data.source.documentTitle }}</template>
                      · {{ detail.data.source.formal ? '已核验' : '待核验/未审核' }}
                    </small>
                    <small v-if="detail.data.source.publisher">发布：{{ detail.data.source.publisher }}</small>
                    <a v-if="detail.data.source.sourceUrl" class="link-quiet" :href="detail.data.source.sourceUrl" target="_blank" rel="noopener noreferrer">
                      查看来源原始链接 →
                    </a>
                  </div>
                  <p v-else class="tiny">该规则未关联知识来源，不能作为正式证据。</p>
                </div>
                <p v-if="detail.data.reviewStatus !== 'APPROVED'" class="note note--medium">
                  该规则尚未通过审核，不参与筛查结论；仅管理员可在图谱中查看。
                </p>
                <p v-else class="kg-disclaimer">规则结论仅用于提示风险，需结合医生/药师意见与说明书确认。</p>
              </template>

              <template v-else-if="detail.kind === 'DRUG_INGREDIENT'">
                <div class="kg-detail__head">
                  <span class="tag tag--unknown">药品-成分</span>
                  <h2>{{ nodeLabel(detail.edge.source) }} → {{ nodeLabel(detail.edge.target) }}</h2>
                  <p class="tiny">{{ detail.edge.label }}</p>
                </div>
                <p class="kg-desc">该关联来自药品成分表，用于定位有效成分与辅料；辅料过敏原规则同样需审核通过后才参与筛查。</p>
              </template>
            </template>
          </section>
        </aside>
      </div>

    </template>

    <div v-else class="state">
      <h2 class="state__title">还没有可展示的药品图谱</h2>
      <p class="state__text">搜索一个药品名称，或先用「查药」查找药品后从详情进入图谱。</p>
      <div class="state__actions">
        <router-link class="btn btn--primary btn--sm" to="/search">去查药</router-link>
      </div>
    </div>
    <EvidenceDrawer v-model="evidenceOpen" :bundle="evidenceBundle" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  getKnowledgeAllergen,
  getKnowledgeDrug,
  getKnowledgeGraph,
  getKnowledgeIngredient,
  getKnowledgeRelation,
  listAllergies,
  searchKnowledgeDrugs
} from '../api'
import { auth } from '../stores/auth'
import { consent } from '../stores/consent'
import { session } from '../stores/session'
import { MATCH_TYPE_LABEL } from '../utils/format'
import EvidenceDrawer from '../components/EvidenceDrawer.vue'
import { evidenceLevelText, fromRelationEvidence } from '../utils/evidence'

const route = useRoute()
const isAdmin = computed(() => auth.user?.roleCode === 'ADMIN')

const RISK_LABEL = { HIGH: '高风险', MEDIUM: '中风险', LOW: '低风险', UNKNOWN: '未知' }
const REVIEW_LABEL = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
const MATCH_SHORT = { DIRECT: '直接匹配', CROSS_REACTIVITY: '交叉反应', RELATED: '相关', UNCERTAIN: '不确定' }
// DEC-105：三列统一 408×148，布局按「实测文本宽度」计算列距与行距，避免字号 ×1.5 后拥挤
const NODE_SIZES = {
  DRUG: { w: 408, h: 148 },
  INGREDIENT: { w: 408, h: 148 },
  ALLERGEN: { w: 408, h: 148 }
}
// 与 CSS 保持一致：节点/连线标签字号 = 基础 px × --fs-scale(1.5)
const KG_FS = { type: 18 * 1.5, title: 28 * 1.5, sub: 20 * 1.5, label: 21 * 1.5 }
const KG_LAYOUT = { padX: 40, padY: 96, rowGap: 76, labelGap: 56, minWidth: 1360, minHeight: 860 }

const loading = ref(false)
const error = ref('')
const searching = ref(false)
const drugKeyword = ref('')
const drugOptions = ref([])
const graph = ref({
  nodes: [],
  edges: [],
  meta: { scope: 'DRUG', drugId: null, screeningId: null, title: '', hitEdgeIds: [], hitNodeIds: [] }
})
const includePending = ref(false)
const showExcipients = ref(true)
const onlyHits = ref(false)
const selected = ref(null)
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const evidenceOpen = ref(false)
const evidenceBundle = ref(null)
const activeAllergens = ref(new Set())
// 当前档案中的过敏原名称，用于图谱过敏原节点不在图中时显示真实名称而非编号
const profileAllergenNames = ref({})
const profileAllergyHint = ref('')

const screeningHitNodes = computed(() => new Set(graph.value.meta?.hitNodeIds || []))
const screeningHitEdges = computed(() => new Set(graph.value.meta?.hitEdgeIds || []))

const nodeById = computed(() => {
  const map = {}
  for (const node of graph.value.nodes || []) map[node.id] = node
  return map
})

function nodeLabel(id) {
  return nodeById.value[id]?.label || id
}

const simulation = computed(() => {
  if (!activeAllergens.value.size) return []
  const edges = graph.value.edges || []
  const results = []
  for (const allergenId of activeAllergens.value) {
    const node = (graph.value.nodes || []).find((n) => n.type === 'ALLERGEN' && n.refId === allergenId)
    const name = node?.label || profileAllergenNames.value[allergenId] || `过敏原#${allergenId}`
    const rules = edges.filter(
      (e) => e.type === 'RULE' && e.formal && e.target === `allergen:${allergenId}`
    )
    if (!rules.length) {
      results.push({ allergenId, name, risk: 'NONE', matchType: null, edgeIds: [], ingredients: [] })
      continue
    }
    const rank = { UNKNOWN: 0, LOW: 1, MEDIUM: 2, HIGH: 3 }
    let top = rules[0]
    for (const rule of rules) {
      if ((rank[rule.riskLevel] ?? 0) > (rank[top.riskLevel] ?? 0)) top = rule
    }
    results.push({
      allergenId,
      name,
      risk: top.riskLevel,
      matchType: top.matchType,
      edgeIds: rules.map((r) => r.id),
      ingredients: [...new Set(rules.map((r) => nodeLabel(r.source)))]
    })
  }
  return results
})

const simHits = computed(() => {
  const edges = new Set()
  const nodes = new Set()
  if (!activeAllergens.value.size) return { edges, nodes }
  const drug = (graph.value.nodes || []).find((n) => n.type === 'DRUG')
  for (const item of simulation.value) {
    if (item.risk === 'NONE') continue
    if (drug) nodes.add(drug.id)
    const ruleEdges = (graph.value.edges || []).filter((e) => item.edgeIds.includes(e.id))
    for (const rule of ruleEdges) {
      edges.add(rule.id)
      nodes.add(rule.source)
      nodes.add(rule.target)
      for (const link of graph.value.edges || []) {
        if (link.type === 'DRUG_INGREDIENT' && link.target === rule.source) {
          edges.add(link.id)
          nodes.add(link.source)
          nodes.add(link.target)
        }
      }
    }
  }
  return { edges, nodes }
})

const activeHitNodes = computed(() => {
  const result = new Set(screeningHitNodes.value)
  if (activeAllergens.value.size) {
    for (const id of simHits.value.nodes) result.add(id)
  }
  return result
})

const activeHitEdges = computed(() => {
  const result = new Set(screeningHitEdges.value)
  if (activeAllergens.value.size) {
    for (const id of simHits.value.edges) result.add(id)
  }
  return result
})

const hitRuleCount = computed(
  () => [...screeningHitEdges.value].filter((id) => String(id).startsWith('rule:')).length
)

const allergenChips = computed(() => {
  const nodes = (graph.value.nodes || []).filter((n) => n.type === 'ALLERGEN')
  const list = nodes.map((n) => ({ allergenId: n.refId, label: n.label }))
  const present = new Set(list.map((item) => item.allergenId))
  for (const id of activeAllergens.value) {
    if (!present.has(id)) {
      list.push({
        allergenId: id,
        label: profileAllergenNames.value[id] || `其他过敏原#${id}`
      })
    }
  }
  return list
})

const visibleGraph = computed(() => {
  let nodes = graph.value.nodes || []
  let edges = graph.value.edges || []
  if (!showExcipients.value) {
    const hidden = new Set(
      nodes.filter((n) => n.type === 'INGREDIENT' && n.role === 'EXCIPIENT').map((n) => n.id)
    )
    nodes = nodes.filter((n) => !hidden.has(n.id))
    edges = edges.filter((e) => !hidden.has(e.source) && !hidden.has(e.target))
  }
  if (onlyHits.value && activeHitEdges.value.size) {
    nodes = nodes.filter((n) => activeHitNodes.value.has(n.id))
    edges = edges.filter((e) => activeHitEdges.value.has(e.id))
  }
  return { nodes, edges }
})

const layout = computed(() => {
  const g = visibleGraph.value
  const groups = {
    DRUG: g.nodes.filter((n) => n.type === 'DRUG'),
    INGREDIENT: g.nodes.filter((n) => n.type === 'INGREDIENT'),
    ALLERGEN: g.nodes.filter((n) => n.type === 'ALLERGEN')
  }
  // DEC-105：列距不再写死——按连线标签的实际文本宽度留出「标签走廊」，保证标签不压节点
  const labeled = g.edges.filter((e) => e.type === 'RULE' || e.label === '辅料')
  const corridor = Math.max(240, ...labeled.map((e) => labelWidth(e))) + KG_LAYOUT.labelGap
  const nodeW = NODE_SIZES.DRUG.w
  const colX = {
    DRUG: KG_LAYOUT.padX,
    INGREDIENT: KG_LAYOUT.padX + nodeW + corridor,
    ALLERGEN: KG_LAYOUT.padX + (nodeW + corridor) * 2
  }
  const width = Math.max(KG_LAYOUT.minWidth, colX.ALLERGEN + nodeW + KG_LAYOUT.padX)
  const maxCount = Math.max(1, groups.INGREDIENT.length, groups.ALLERGEN.length)
  const rowStep = NODE_SIZES.DRUG.h + KG_LAYOUT.rowGap
  const height = Math.max(KG_LAYOUT.minHeight, maxCount * rowStep + KG_LAYOUT.padY * 2)
  const pos = {}
  for (const type of ['DRUG', 'INGREDIENT', 'ALLERGEN']) {
    const list = groups[type]
    const { w, h } = NODE_SIZES[type]
    const count = list.length
    const step = count <= 1 ? 0 : Math.min(rowStep, (height - KG_LAYOUT.padY * 2 - h) / (count - 1))
    const total = count <= 1 ? h : step * (count - 1) + h
    const startY = (height - total) / 2
    list.forEach((node, index) => {
      const y = startY + index * step
      pos[node.id] = { x: colX[type], y, w, h, cx: colX[type] + w / 2, cy: y + h / 2 }
    })
  }
  const edges = g.edges
    .map((edge) => {
      const source = pos[edge.source]
      const target = pos[edge.target]
      if (!source || !target) return null
      const x1 = source.x + source.w
      const y1 = source.cy
      const x2 = target.x
      const y2 = target.cy
      const dx = Math.max(40, (x2 - x1) * 0.5)
      const d = `M ${x1} ${y1} C ${x1 + dx} ${y1}, ${x2 - dx} ${y2}, ${x2} ${y2}`
      return { edge, d, lx: (x1 + x2) / 2, ly: (y1 + y2) / 2 }
    })
    .filter(Boolean)

  // 连线标签避让：同一列（同一目标节点）的标签纵向过近时，把后一个标签往下移开，避免文字重叠
  const sortedLabels = edges
    .filter((item) => item.edge.type === 'RULE' || item.edge.label === '辅料')
    .slice()
    .sort((a, b) => a.ly - b.ly)
  const placed = []
  for (const item of sortedLabels) {
    let ly = item.ly
    let guard = 0
    while (guard < 12 && placed.some((p) => Math.abs(p.lx - item.lx) < Math.max(110, labelWidth(item.edge) * 0.8)
      && Math.abs(p.ly - ly) < 46)) {
      ly += 52
      guard += 1
    }
    item.ly = ly
    placed.push({ lx: item.lx, ly })
  }
  return { width, height, pos, edges, nodes: g.nodes.filter((n) => pos[n.id]) }
})

const focus = computed(() => {
  if (!selected.value) return null
  const nodes = new Set()
  const edges = new Set()
  const g = graph.value
  if (selected.value.kind === 'edge') {
    const edge = (g.edges || []).find((e) => e.id === selected.value.id)
    if (edge) {
      edges.add(edge.id)
      nodes.add(edge.source)
      nodes.add(edge.target)
    }
  } else {
    nodes.add(selected.value.id)
    for (const edge of g.edges || []) {
      if (edge.source === selected.value.id || edge.target === selected.value.id) {
        edges.add(edge.id)
        nodes.add(edge.source)
        nodes.add(edge.target)
      }
    }
  }
  return { nodes, edges }
})

function nodeClasses(node) {
  const cls = ['kg-node', `kg-node--${node.type.toLowerCase()}`]
  if (selected.value?.kind === 'node' && selected.value.id === node.id) cls.push('is-selected')
  if (activeHitNodes.value.has(node.id)) cls.push('is-hit')
  if (node.type === 'INGREDIENT' && node.role === 'EXCIPIENT') cls.push('is-excipient')
  if (focus.value) {
    cls.push(focus.value.nodes.has(node.id) ? 'is-focus' : 'is-dim')
  } else if (activeAllergens.value.size && simHits.value.nodes.size) {
    cls.push(simHits.value.nodes.has(node.id) ? 'is-sim' : 'is-dim-soft')
  }
  return cls
}

function edgeClasses(edge) {
  const cls = ['kg-edge', `kg-edge--${String(edge.type).toLowerCase()}`, `r--${edge.riskLevel || 'NONE'}`]
  if (edge.type === 'RULE' && edge.reviewStatus && edge.reviewStatus !== 'APPROVED') cls.push('is-unapproved')
  if (edge.type === 'DRUG_INGREDIENT' && edge.label === '辅料') cls.push('is-excipient')
  if (selected.value?.kind === 'edge' && selected.value.id === edge.id) cls.push('is-selected')
  if (activeHitEdges.value.has(edge.id)) cls.push('is-hit')
  if (focus.value) {
    cls.push(focus.value.edges.has(edge.id) ? 'is-focus' : 'is-dim')
  } else if (activeAllergens.value.size && simHits.value.edges.size) {
    cls.push(simHits.value.edges.has(edge.id) ? 'is-sim' : 'is-dim-soft')
  }
  return cls
}

function typeLabel(node) {
  if (node.type === 'DRUG') return '药品'
  if (node.type === 'INGREDIENT') return node.role === 'EXCIPIENT' ? '辅料' : '有效成分'
  return '过敏原'
}

function truncate(text, max) {
  const value = String(text || '')
  return value.length > max ? `${value.slice(0, max - 1)}…` : value
}

function edgeLabel(edge) {
  if (edge.type === 'DRUG_INGREDIENT') return edge.label || '成分'
  const prefix = edge.reviewStatus && edge.reviewStatus !== 'APPROVED' ? '待审 · ' : ''
  return `${prefix}${RISK_LABEL[edge.riskLevel] || '未知'} · ${MATCH_SHORT[edge.matchType] || edge.matchType}`
}

function textPixelWidth(text, fontSize) {
  let width = 0
  for (const ch of String(text || '')) {
    // 中日韩/全角字符按 1em，空格、·、数字等按 0.45em 估算
    width += /[\u2E80-\u9FFF\uFF00-\uFFEF]/.test(ch) ? fontSize : fontSize * 0.45
  }
  return width
}

function labelWidth(edge) {
  if (edge.label === '辅料') return 84
  return Math.max(110, Math.ceil(textPixelWidth(edgeLabel(edge), KG_FS.label) + 40))
}

function riskLabel(level) {
  return RISK_LABEL[level] || '未知'
}

function riskTagClass(level) {
  if (level === 'HIGH') return 'tag--high'
  if (level === 'MEDIUM' || level === 'LOW') return 'tag--mid'
  return 'tag--unknown'
}

function reviewLabel(status) {
  return REVIEW_LABEL[status] || status || '—'
}

function reviewTagClass(status) {
  if (status === 'APPROVED') return 'tag--safe'
  if (status === 'REJECTED') return 'tag--high'
  return 'tag--mid'
}

function matchTypeLabel(type) {
  return MATCH_TYPE_LABEL[type] || type || '—'
}

function matchTypeHint(type) {
  if (type === 'DIRECT') return '成分与过敏原直接对应（如药物本身属于该过敏原类别）。'
  if (type === 'CROSS_REACTIVITY') return '交叉反应：结构或类别相近可能相关，需进一步核实，不直接升级为确诊。'
  if (type === 'RELATED') return '相关关系：提示关注，需结合临床进一步确认。'
  return '不确定关系：证据不足，仅供提示。'
}

function simResultText(item) {
  if (item.risk === 'NONE') return '未命中已审核规则'
  const cross = item.matchType === 'CROSS_REACTIVITY' || item.matchType === 'RELATED'
  return cross
    ? `${riskLabel(item.risk)} · 交叉反应（需进一步核实）`
    : `${riskLabel(item.risk)} · ${matchTypeLabel(item.matchType)}`
}

function toggleAllergen(allergenId) {
  const next = new Set(activeAllergens.value)
  if (next.has(allergenId)) next.delete(allergenId)
  else next.add(allergenId)
  activeAllergens.value = next
}

async function loadProfileAllergens() {
  profileAllergyHint.value = ''
  if (!consent.agreed || !session.profileId) {
    activeAllergens.value = new Set()
    profileAllergenNames.value = {}
    profileAllergyHint.value = '未选择档案或尚未同意敏感信息处理，可手动勾选下方过敏原模拟'
    return
  }
  try {
    const list = await listAllergies(session.profileId)
    // 已排除（RULED_OUT）的过敏记录不参与筛查与模拟
    const effective = (list || []).filter(
      (item) => item.allergenId && item.recordStatus !== 'RULED_OUT'
    )
    activeAllergens.value = new Set(effective.map((item) => item.allergenId))
    const names = {}
    for (const item of list || []) {
      if (item.allergenId && item.allergenName) names[item.allergenId] = item.allergenName
    }
    profileAllergenNames.value = names
    profileAllergyHint.value = activeAllergens.value.size
      ? `已带入当前档案的 ${activeAllergens.value.size} 项过敏原`
      : '当前档案暂未录入过敏原，可手动勾选下方过敏原模拟'
  } catch {
    activeAllergens.value = new Set()
    profileAllergyHint.value = '当前档案过敏原读取失败，可手动勾选下方过敏原模拟'
  }
}

async function fetchGraph(params) {
  loading.value = true
  error.value = ''
  selected.value = null
  detail.value = null
  detailError.value = ''
  try {
    const data = await getKnowledgeGraph({
      ...params,
      ...(isAdmin.value && includePending.value ? { includePending: true } : {})
    })
    graph.value = {
      nodes: data?.nodes || [],
      edges: data?.edges || [],
      meta: {
        scope: 'DRUG',
        drugId: null,
        screeningId: null,
        title: '',
        hitEdgeIds: [],
        hitNodeIds: [],
        ...(data?.meta || {})
      }
    }
    if (graph.value.meta.drugId && !params.drugId && !params.screeningId) {
      // 管理员切换后保持原查询
    }
    onlyHits.value = false
  } catch (err) {
    error.value = err?.response?.data?.message || '无法读取知识图谱，请稍后重试'
    graph.value = { nodes: [], edges: [], meta: { scope: 'DRUG', hitEdgeIds: [], hitNodeIds: [] } }
  } finally {
    loading.value = false
  }
}

function reloadGraph() {
  const meta = graph.value.meta || {}
  if (meta.screeningId) return fetchGraph({ screeningId: meta.screeningId })
  if (meta.drugId) return fetchGraph({ drugId: meta.drugId })
  return fetchGraph({ drugId: drugOptions.value[0]?.drugId })
}

async function selectDrug(drugId) {
  if (!drugId) return
  await fetchGraph({ drugId })
}

async function searchDrugs() {
  searching.value = true
  try {
    const data = await searchKnowledgeDrugs(drugKeyword.value, 1, 12)
    drugOptions.value = data?.items || []
    if (!drugOptions.value.length) {
      error.value = '未找到匹配的药品，请尝试其他关键词'
      return
    }
    error.value = ''
    await selectDrug(drugOptions.value[0].drugId)
  } catch (err) {
    error.value = err?.response?.data?.message || '搜索药品失败'
  } finally {
    searching.value = false
  }
}

async function selectNode(node) {
  selected.value = { kind: 'node', id: node.id, type: node.type, refId: node.refId }
  await loadDetail()
}

function evidenceLevelLabel(level) {
  return evidenceLevelText(level)
}

function openRelationEvidence() {
  if (!detail.value?.data) return
  evidenceBundle.value = fromRelationEvidence(detail.value.data)
  evidenceOpen.value = true
}

async function selectEdge(edge) {
  selected.value = {
    kind: 'edge',
    id: edge.id,
    type: edge.type,
    refId: edge.relationId || null
  }
  await loadDetail()
}

async function loadDetail() {
  const sel = selected.value
  if (!sel) {
    detail.value = null
    return
  }
  if (sel.kind === 'edge' && sel.type !== 'RULE') {
    const edge = (graph.value.edges || []).find((item) => item.id === sel.id)
    detail.value = edge ? { kind: 'DRUG_INGREDIENT', edge } : null
    detailError.value = ''
    return
  }
  detailLoading.value = true
  detailError.value = ''
  try {
    if (sel.kind === 'node') {
      if (sel.type === 'DRUG') {
        detail.value = { kind: 'DRUG', data: await getKnowledgeDrug(sel.refId) }
      } else if (sel.type === 'INGREDIENT') {
        detail.value = { kind: 'INGREDIENT', data: await getKnowledgeIngredient(sel.refId) }
      } else {
        detail.value = { kind: 'ALLERGEN', data: await getKnowledgeAllergen(sel.refId) }
      }
    } else {
      detail.value = { kind: 'RULE', data: await getKnowledgeRelation(sel.refId) }
    }
  } catch (err) {
    detailError.value = err?.response?.data?.message || '依据加载失败'
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

watch(includePending, (value) => {
  if (!isAdmin.value) return
  if (value || graph.value.nodes.length) reloadGraph()
})

async function init() {
  await loadProfileAllergens()
  if (route.query.screeningId) {
    await fetchGraph({ screeningId: Number(route.query.screeningId) })
    return
  }
  if (route.query.drugId) {
    drugOptions.value = []
    await fetchGraph({ drugId: Number(route.query.drugId) })
    return
  }
  searching.value = true
  try {
    // 首次进入优先展示常见的阿莫西林示例，避免落到无成分的最近导入记录；无结果时回退到默认列表
    let data = await searchKnowledgeDrugs('阿莫西林', 1, 12)
    if (!data?.items?.length) {
      data = await searchKnowledgeDrugs('', 1, 12)
    }
    drugOptions.value = data?.items || []
  } catch {
    drugOptions.value = []
  } finally {
    searching.value = false
  }
  if (drugOptions.value.length) {
    await fetchGraph({ drugId: drugOptions.value[0].drugId })
  }
}

onMounted(init)
</script>

<style scoped>
.kg-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}

.kg-head h1 {
  margin: 0 0 6px;
  font-family: var(--f-display);
  font-size: var(--t-h1);
  font-weight: 600;
}

.kg-search {
  display: flex;
  gap: 8px;
  min-width: min(360px, 100%);
}

.kg-search .input {
  height: 36px;
}

.kg-drugs {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 14px;
}

.kg-drugs__cap {
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
  margin-right: 4px;
}

.kg-drug-chip {
  padding: 4px 10px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(12px * var(--fs-scale));
  cursor: pointer;
}

.kg-drug-chip small {
  color: var(--ink-3);
  margin-left: 4px;
}

.kg-drug-chip:hover {
  border-color: var(--ink-3);
}

.kg-drug-chip.is-active {
  border-color: var(--ink);
  background: var(--ink);
  color: var(--paper);
}

.kg-drug-chip.is-active small {
  color: var(--paper);
  opacity: 0.75;
}

.kg-banner {
  margin-bottom: 12px;
}

.kg-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
}

.kg-toolbar__left {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
}

.kg-toolbar__right {
  display: flex;
  align-items: center;
  gap: 6px;
}

.kg-check {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink-2);
  cursor: pointer;
}

.kg-check input {
  accent-color: var(--ink);
}

.kg-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.kg-canvas {
  border: 1px solid var(--line-2);
  border-radius: 3px;
  background: var(--card);
  overflow-x: auto;
  overflow-y: hidden;
}

.kg-svg {
  display: block;
  width: 100%;
  max-width: none;
  height: auto;
  touch-action: none;
  user-select: none;
}

.kg-bg {
  fill: transparent;
}

.kg-fixed-note {
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
  letter-spacing: 0.08em;
}

.kg-edge__line {
  fill: none;
  stroke: var(--line-2);
  stroke-width: 1.6;
  transition: opacity var(--dur-fast) var(--ease), stroke var(--dur-fast) var(--ease);
}

.kg-edge__hit {
  fill: none;
  stroke: transparent;
  stroke-width: 14;
  cursor: pointer;
}

.kg-edge {
  cursor: pointer;
  transition: opacity var(--dur-fast) var(--ease);
}

.kg-edge--rule .kg-edge__line {
  stroke-width: 2.2;
}

.kg-edge.r--HIGH .kg-edge__line {
  stroke: var(--red);
}

.kg-edge.r--MEDIUM .kg-edge__line,
.kg-edge.r--LOW .kg-edge__line {
  stroke: var(--amber);
}

.kg-edge.r--UNKNOWN .kg-edge__line,
.kg-edge.r--NONE .kg-edge__line {
  stroke: var(--unknown);
}

.kg-edge.is-excipient .kg-edge__line,
.kg-edge.is-unapproved .kg-edge__line {
  stroke-dasharray: 5 4;
}

.kg-edge.is-unapproved .kg-edge__line {
  stroke: var(--amber);
  opacity: 0.85;
}

.kg-edge.is-hit .kg-edge__line,
.kg-edge.is-sim .kg-edge__line {
  stroke-width: 3.4;
  filter: drop-shadow(0 0 2px rgba(179, 46, 36, 0.35));
}

.kg-edge.is-focus .kg-edge__line {
  stroke-width: 3;
}

.kg-edge.is-selected .kg-edge__line {
  stroke-width: 3.4;
  stroke: var(--ink);
}

.kg-edge.is-dim,
.kg-node.is-dim {
  opacity: 0.45;
}

.kg-edge.is-dim-soft,
.kg-node.is-dim-soft {
  opacity: 0.62;
}

.kg-edge__label {
  pointer-events: none;
}

.kg-edge__label rect {
  fill: var(--card);
  stroke: var(--line-2);
  stroke-width: 1;
}

.kg-edge__label text {
  font-family: var(--f-sans);
  font-size: calc(21px * var(--fs-scale));
  fill: var(--ink-2);
}

.kg-edge.r--HIGH .kg-edge__label rect {
  stroke: var(--red);
}

.kg-edge.r--HIGH .kg-edge__label text {
  fill: var(--red-deep);
}

.kg-edge.r--MEDIUM .kg-edge__label rect,
.kg-edge.r--LOW .kg-edge__label rect {
  stroke: var(--amber);
}

.kg-edge.r--MEDIUM .kg-edge__label text,
.kg-edge.r--LOW .kg-edge__label text {
  fill: #7c4e0c;
}

.kg-edge__label--soft rect {
  fill: var(--paper);
  stroke: var(--line);
}

.kg-edge__label--soft text {
  fill: var(--ink-3);
  font-size: calc(20px * var(--fs-scale));
}

.kg-node {
  cursor: pointer;
  transition: opacity var(--dur-fast) var(--ease);
  outline: none;
}

.kg-node rect {
  fill: var(--card);
  stroke: var(--line-2);
  stroke-width: 1.2;
  transition: stroke var(--dur-fast) var(--ease), stroke-width var(--dur-fast) var(--ease);
}

.kg-node--ingredient rect {
  fill: var(--paper);
}

.kg-node.is-excipient rect {
  stroke-dasharray: 4 3;
}

.kg-node:hover rect,
.kg-node:focus rect {
  stroke: var(--ink);
}

.kg-node.is-focus rect {
  stroke: var(--ink);
  stroke-width: 1.8;
}

.kg-node.is-selected rect {
  stroke: var(--ink);
  stroke-width: 2.4;
}

.kg-node.is-hit rect,
.kg-node.is-sim rect {
  stroke: var(--red);
  stroke-width: 2.2;
}

.kg-node__type {
  font-family: var(--f-mono);
  font-size: calc(18px * var(--fs-scale));
  letter-spacing: 0.1em;
  fill: var(--ink-3);
}

.kg-node__title {
  font-family: var(--f-sans);
  font-size: calc(28px * var(--fs-scale));
  font-weight: 600;
  fill: var(--ink);
}

.kg-node__sub {
  font-family: var(--f-sans);
  font-size: calc(20px * var(--fs-scale));
  fill: var(--ink-3);
}

.kg-node__hit {
  fill: var(--red);
}

.kg-legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 14px;
  padding: 9px 12px;
  border-top: 1px solid var(--line);
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-3);
}

.kg-legend__item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.kg-legend__note {
  margin-left: auto;
}

.swatch {
  display: inline-block;
  width: 14px;
  height: 3px;
  border-radius: 1px;
}

.swatch--rule {
  background: var(--red);
}

.swatch--pending {
  background: repeating-linear-gradient(90deg, var(--amber) 0 4px, transparent 4px 7px);
}

.swatch--hit {
  background: var(--red);
  height: 5px;
}

.swatch--excipient {
  background: var(--line-2);
}

.kg-side {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  align-items: start;
}

.kg-card {
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--card);
  padding: 14px 16px;
}

.kg-card__cap {
  margin: 0 0 6px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.16em;
  color: var(--ink-3);
}

.kg-card h2 {
  margin: 0 0 6px;
  font-family: var(--f-display);
  font-size: calc(1.08rem * var(--fs-scale));
}

.kg-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 10px 0;
}

.kg-allergen-chip {
  padding: 4px 10px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(12px * var(--fs-scale));
  cursor: pointer;
}

.kg-allergen-chip.is-on {
  border-color: var(--ink);
  background: var(--ink);
  color: var(--paper);
}

.kg-sim-list {
  display: grid;
  gap: 8px;
  margin-top: 8px;
}

.kg-sim-row {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 6px 8px;
  padding: 8px 10px;
  border: 1px solid var(--line);
  border-left: 3px solid var(--line-2);
  border-radius: 2px;
  background: var(--paper);
}

.kg-sim-row.is-high {
  border-left-color: var(--red);
  background: var(--red-wash);
}

.kg-sim-row.is-medium,
.kg-sim-row.is-low {
  border-left-color: var(--amber);
  background: var(--amber-wash);
}

.kg-sim-row__name {
  font-weight: 600;
  color: var(--ink);
}

.kg-sim-row__tag {
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-2);
}

.kg-sim-row small {
  flex-basis: 100%;
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-3);
}

.kg-empty {
  padding: 6px 0;
}

.kg-detail__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.kg-detail__head h2 {
  flex-basis: 100%;
  margin: 0;
  font-size: calc(1.12rem * var(--fs-scale));
}

.kg-meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 10px;
  margin: 10px 0;
}

.kg-meta div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.kg-meta dt {
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.04em;
  color: var(--ink-3);
}

.kg-meta dd {
  margin: 0;
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink);
  overflow-wrap: anywhere;
}

.kg-detail__sec {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
}

.kg-detail__sec h3 {
  margin: 0 0 6px;
  font-size: calc(12px * var(--fs-scale));
  font-weight: 600;
  color: var(--ink-2);
}

.kg-desc {
  margin: 8px 0;
  font-size: calc(13px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink);
}

.kg-taglist {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.kg-ev {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 6px 0;
  border-bottom: 1px dashed var(--line);
  font-size: calc(12.5px * var(--fs-scale));
}

.kg-ev:last-child {
  border-bottom: 0;
}

.kg-ev small {
  color: var(--ink-3);
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.kg-rel {
  padding: 7px 0;
  border-bottom: 1px dashed var(--line);
}

.kg-rel:last-child {
  border-bottom: 0;
}

.kg-rel__top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 3px;
}

.kg-rel p {
  margin: 2px 0;
}

.kg-disclaimer {
  margin: 12px 0 0;
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.65;
  color: var(--ink-3);
}

@media (max-width: 960px) {
  .kg-grid {
    grid-template-columns: 1fr;
  }

  .kg-side {
    grid-template-columns: 1fr;
  }

  /* 窄屏不压缩图谱：在画布内横向滚动，保持字号可读 */
  .kg-svg {
    min-width: 1080px;
  }

  .kg-legend__note {
    margin-left: 0;
    flex-basis: 100%;
  }
}
</style>
