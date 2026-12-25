<template>
  <div class="page page--wide">

    <div v-if="loading" class="sheet" style="margin-top: 20px">
      <div class="skeleton">
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
      </div>
    </div>

    <div v-else-if="!screening.screeningId" class="state" style="margin-top: 20px">
      <h2 class="state__title">没有找到这条筛查记录</h2>
      <p class="state__text">记录可能已被删除，或当前账号无权查看。</p>
      <div class="state__actions">
        <router-link class="btn btn--ghost btn--sm" to="/records">返回筛查记录</router-link>
      </div>
    </div>

    <template v-else>
      <header class="drughead">
        <div>
          <h1>{{ drugTitle }}</h1>
          <div class="meta">
            <span>规格 <b>{{ specText }}</b></span>
            <span>剂型 <b>{{ drug?.dosageForm || '未记录' }}</b></span>
            <span>厂商 <b>{{ screening.manufacturer || drug?.manufacturer || '未记录' }}</b></span>
            <span>批准文号 <b>{{ drug?.approvalNo || '未收录' }}</b></span>
            <span>说明书版本 <b>{{ screening.labelVersion || drug?.labelVersion || '未记录' }}</b></span>
          </div>
        </div>
        <div class="drughead__id">
          <strong>YA-S-{{ reportId }}</strong>
          <span>筛查时间 {{ formatDate(screening.createdAt) }}</span>
          <span>档案 {{ profileCode }}</span>
        </div>
      </header>

      <div class="result-grid">
        <div class="board-col">
          <div class="sheet-head">
            <h2>成分构成</h2>
            <div class="legend">
              <span><i class="legend__dot legend__dot--pill"></i>有效成分</span>
              <span><i class="legend__dot legend__dot--hit"></i>命中</span>
              <span><i class="legend__dot legend__dot--cross"></i>交叉</span>
              <span><i class="legend__dot legend__dot--unknown"></i>未录入</span>
            </div>
          </div>

          <div class="strip">
            <p class="strip__cap">
              <b>有效成分</b><s>{{ activeCells.length }}</s>
              <em>决定药理作用 · 参与风险判定</em>
            </p>
            <BlisterBoard :cells="activeCells" animate />
          </div>

          <div class="strip">
            <p class="strip__cap">
              <b>辅料</b><s>{{ excipientCount }}</s>
              <em>填充/崩解/包衣 · 不参与等级判定</em>
            </p>
            <BlisterBoard :cells="excipientCells" animate />
          </div>

          <p v-if="ingredientsFallback" class="hint" style="margin-top: 12px">
            {{ ingredientsFallback }}
          </p>
        </div>

        <aside class="verdict-col">
          <div class="verdict">
            <p class="verdict__cap">VERDICT · 筛查结论</p>
            <div class="verdict__body">
              <span class="stamp" :class="stampClass">{{ stampText }}</span>
              <div class="verdict__level">
                <small>{{ verdictCode }}</small>
                <span>{{ verdictShort }}</span>
              </div>
              <p class="verdict__sum">{{ summaryText }}</p>

              <div v-if="verdictHits.length" class="verdict__hits">
                <div v-for="line in verdictHits" :key="line.key" class="hitline">
                  <b>{{ line.left }}</b>
                  <span>{{ line.right }}</span>
                </div>
              </div>

              <p v-if="displayMeta.tone === 'red'" class="verdict__emergency">
                出现呼吸困难、喉头水肿、意识改变，请立即就医或拨打 120。
              </p>

              <p class="verdict__action">{{ actionText }}</p>

              <div class="verdict__acts">
                <router-link class="btn btn--solid" to="/records">记录这次用药</router-link>
                <button class="btn btn--ghost" type="button" @click="scrollToAi">查看 AI 解释 ↓</button>
                <button class="btn btn--quiet" type="button" @click="copyClinic">复制复诊摘要</button>
                <button
                  v-if="canPlayRitual"
                  class="btn btn--quiet"
                  type="button"
                  @click="ritualVisible = !ritualVisible"
                >
                  {{ ritualVisible ? '收起比对过程' : '查看比对过程' }}
                </button>
                <button class="btn btn--quiet" type="button" @click="openEvidence()">查看完整证据链</button>
                <button class="btn btn--quiet" type="button" @click="openSources">说明书来源</button>
                <router-link
                  v-if="screening.drugId"
                  class="btn btn--quiet"
                  :to="{ path: '/knowledge-graph', query: { screeningId: screening.screeningId } }"
                >
                  查看命中图谱 →
                </router-link>
              </div>

              <div v-if="ritualVisible" class="ritual-wrap">
                <ScanRitual :hits="hitDetails" :reduced="false" @done="closeRitual" />
              </div>
            </div>
          </div>
        </aside>
      </div>

      <template v-if="isIncomplete">
        <section id="hit-evidence" class="basis">
          <h3>未完成比对的原因</h3>
          <p class="basis__reason">{{ grayReason }}</p>
          <p class="hint" style="margin-top: 10px">
            <strong>未完成比对 ≠ 安全</strong>　·　请勿据此判断这盒药可以服用
          </p>
        </section>

        <section v-if="screening.candidates && screening.candidates.length" class="basis">
          <h3>请确认具体药品</h3>
          <div v-for="item in screening.candidates" :key="item.drugId" class="candidate-row">
            <div>
              <p class="candidate-row__name">{{ item.genericName }}</p>
              <p class="candidate-row__meta mono">
                {{ item.brandName || '无商品名' }}　·　{{ item.strength || '规格未记录' }}　·　{{ item.manufacturer || '厂商未记录' }}
              </p>
            </div>
            <button class="link-quiet" type="button" @click="rescreen(item)">用这个药品重新筛查 →</button>
          </div>
        </section>
      </template>

      <section id="hit-evidence" class="basis">
        <div class="basis__head">
          <h3>判定依据</h3>
          <button class="link-quiet" type="button" @click="openEvidence()">查看完整证据链 →</button>
        </div>
        <div class="basis__scroll">
          <table>
            <thead>
              <tr>
                <th style="width: 78px">规则</th>
                <th style="width: 150px">命中成分</th>
                <th>依据</th>
                <th style="width: 110px">来源</th>
                <th style="width: 96px">更新</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, index) in basisRows" :key="row.detailId || index">
                <td class="rid">{{ ruleCode(row, index) }}</td>
                <td>{{ row.ingredientName || '—' }}</td>
                <td>{{ row.matchBasis || row.reason || '规则库未提供文字依据' }}</td>
                <td class="src">{{ row.sourceTitle || '来源未记录' }}</td>
                <td class="src">
                  <button v-if="row.relationId || row.detailId" class="link-quiet" type="button"
                          @click="openEvidence(row.relationId, row.detailId)">查看证据</button>
                  <span v-else class="mono">—</span>
                </td>
              </tr>
              <tr v-if="!basisRows.length">
                <td class="rid">—</td>
                <td>成分比对</td>
                <td>本次筛查没有返回可展开的判定明细，结论以上方规则引擎结果为准。</td>
                <td class="src">规则引擎</td>
                <td class="src">
                  <button class="link-quiet" type="button" @click="openEvidence()">查看证据</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section v-if="crossDetails.length && !isIncomplete" class="basis">
        <h3>交叉过敏链路</h3>
        <div class="xa-chain">
          <div class="xa-node">
            <span class="xa-node__cap mono">你的过敏原</span>
            <strong>{{ crossDetails[0].allergenName }}</strong>
            <span class="xa-node__sev">{{ recordText(crossDetails[0].allergyRecord) }}</span>
          </div>
          <div class="xa-link" aria-hidden="true">
            <span class="xa-link__line"></span>
            <span class="xa-link__tag mono">交叉反应</span>
          </div>
          <div class="xa-node xa-node--drug">
            <span class="xa-node__cap mono">本药成分</span>
            <strong>{{ crossDetails[0].ingredientName }}</strong>
            <span class="xa-node__sev">与你的过敏原存在交叉反应</span>
          </div>
        </div>
        <p class="hint" style="margin-top: 12px">
          交叉反应不代表必然发生，也不能当作完全无关。请把这一条带给医师或药师判断。
        </p>
      </section>

      <div id="ai-note" class="ai">
        <div class="ai__cap">
          <b>AI 辅助建议</b>
          <span class="tag tag--unknown">仅解释 · 不判定</span>
        </div>
        <p v-if="adviceLoading" class="ai__note">正在整理 AI 辅助建议…</p>
        <p v-else-if="adviceError" class="ai__note">{{ adviceError }}</p>
        <template v-else-if="advice">
          <div v-for="section in adviceSections" :key="section.key" class="ai__part">
            <h4>{{ section.title }}</h4>
            <p>{{ section.text }}</p>
          </div>
          <p class="ai__note">{{ advice.disclaimer }}</p>
          <div class="ai__acts">
            <button class="btn btn--quiet btn--sm" type="button" @click="openAdviceEvidence">查看AI辅助依据</button>
            <button class="btn btn--quiet btn--sm" type="button" @click="refreshAdvice">重新生成</button>
          </div>
        </template>
      </div>

      <section class="basis">
        <h3>药品信息与来源</h3>
        <div class="drug-photo" v-if="drug?.imageUrl">
          <img :src="resolveAssetUrl(drug.imageUrl)" :alt="(drug?.genericName || screening.drugName || '药品') + ' 外观图片'" />
          <span class="drug-photo__cap mono">{{ drug?.genericName || screening.drugName }} · 图示</span>
        </div>
        <dl class="info-list">
          <div class="info-row">
            <dt>通用名 / 商品名</dt>
            <dd>{{ drug?.genericName || screening.drugName || '未收录' }}　·　{{ drug?.brandName || '未收录' }}</dd>
          </div>
          <div class="info-row">
            <dt>规格 / 剂型</dt>
            <dd>{{ specText }}　·　{{ drug?.dosageForm || '未记录' }}</dd>
          </div>
          <div class="info-row">
            <dt>厂商</dt>
            <dd>{{ screening.manufacturer || drug?.manufacturer || '未记录' }}</dd>
          </div>
          <div class="info-row">
            <dt>批准文号</dt>
            <dd class="mono">{{ drug?.approvalNo || '未收录' }}</dd>
          </div>
          <div class="info-row">
            <dt>成分</dt>
            <dd>{{ ingredientRows.length ? ingredientRows.map((item) => item.name).join('、') : '知识库未收录该药品的成分数据' }}</dd>
          </div>
          <div class="info-row">
            <dt>说明书来源</dt>
            <dd>{{ sourceTitles || '知识库未收录来源信息' }}</dd>
          </div>
        </dl>
        <button class="link-quiet" type="button" style="margin-top: 12px" @click="openSources">
          查看说明书来源
        </button>
      </section>

    </template>

    <el-dialog v-model="sourcesOpen" title="说明书与知识来源" width="560px">
      <div v-if="!drug?.sources?.length" class="state" style="padding: 24px">
        <h3 class="state__title">该药品暂未收录来源文档</h3>
        <p class="state__text">请以药盒内说明书与药师意见为准。</p>
      </div>
      <div v-else class="source-list">
        <div v-for="source in drug.sources" :key="source.sourceId" class="source-item">
          <strong>{{ source.documentTitle || source.sourceName }}</strong>
          <p class="mono">
            {{ source.sourceType || '来源' }}
            <template v-if="source.publisher"> · {{ source.publisher }}</template>
            <template v-if="source.documentNo"> · {{ source.documentNo }}</template>
            <template v-if="source.revisionDate"> · {{ source.revisionDate }}</template>
          </p>
        </div>
      </div>
      <p class="tiny" style="margin-top: 14px">
        知识库只收录来源文档的引用信息，不代替说明书原文；如需逐字原文，请查看药盒内说明书。
      </p>
    </el-dialog>

    <EvidenceDrawer v-model="evidenceOpen" :bundle="evidenceBundle" :focus-relation-id="evidenceFocus" />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import BlisterBoard from '../components/BlisterBoard.vue'
import ScanRitual from '../components/ScanRitual.vue'
import EvidenceDrawer from '../components/EvidenceDrawer.vue'
import {
  createScreening,
  generateScreeningAdvice,
  getDrug,
  getScreening,
  getScreeningEvidence,
  getScreeningAdvice
} from '../api'
import { setSpectrum } from '../stores/session'
import { resolveAssetUrl } from '../utils/assets'
import { fromScreeningEvidence } from '../utils/evidence'
import {
  INGREDIENT_ROLE_TEXT,
  RISK_META,
  formatDate,
  isNoKnownMatch,
  riskMeta
} from '../utils/risk'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const screening = ref({})
const drug = ref(null)
const advice = ref(null)
const adviceLoading = ref(false)
const adviceError = ref('')
const sourcesOpen = ref(false)
const ritualVisible = ref(false)
const evidenceOpen = ref(false)
const evidenceBundle = ref(null)
const evidenceFocus = ref(null)
let evidenceCache = null
let evidenceCacheId = null

const baseMeta = computed(() => riskMeta(screening.value))
const isNoHit = computed(() => isNoKnownMatch(screening.value))
const displayMeta = computed(() => {
  if (isNoHit.value) {
    return { ...RISK_META.UNKNOWN, label: '未命中已知规则', stamp: '未命中', spectrum: 'gray' }
  }
  return baseMeta.value
})

const isIncomplete = computed(
  () => displayMeta.value.tone === 'gray' && !isNoHit.value
)

const drugTitle = computed(
  () => drug.value?.genericName || screening.value.drugName || screening.value.inputDrugName || '未知药品'
)
const specText = computed(
  () => screening.value.strength || screening.value.strengthSnapshot || drug.value?.strength || '规格未记录'
)
const reportId = computed(() => String(screening.value.screeningId || 0).padStart(4, '0'))
const profileCode = computed(() =>
  screening.value.profileId ? `YA-P-${String(screening.value.profileId).padStart(4, '0')}` : '未记录'
)

const hitDetails = computed(() =>
  (screening.value.details || []).filter((item) => item.matchStatus === 'HIT')
)
const crossDetails = computed(() =>
  hitDetails.value.filter((item) => item.matchType === 'CROSS_REACTIVITY')
)
const missingDetails = computed(() =>
  (screening.value.details || []).filter(
    (item) => item.matchStatus === 'DATA_MISSING' || item.matchStatus === 'NO_HIT'
  )
)

const grayReason = computed(() => {
  const s = screening.value
  if (missingDetails.value.length) {
    return missingDetails.value.map((item) => item.reason).filter(Boolean).join('；') || '知识库数据不足'
  }
  return s.resultSummary || '数据不足，规则引擎没有给出风险结论'
})

const ingredientRows = computed(() => {
  const hitNames = new Set(hitDetails.value.map((item) => item.ingredientName))
  const detailIngredients = (drug.value?.ingredients || []).map((item) => ({
    name: item.name,
    role: item.role || item.ingredientType,
    hit: hitNames.has(item.name)
  }))
  if (detailIngredients.length) return detailIngredients

  const names = new Set()
  for (const item of screening.value.details || []) {
    if (item.ingredientName) names.add(item.ingredientName)
  }
  return [...names].map((name) => ({
    name,
    role: null,
    hit: hitNames.has(name)
  }))
})

const detailMap = computed(() => {
  const map = new Map()
  for (const detail of screening.value.details || []) {
    if (!detail.ingredientName) continue
    const previous = map.get(detail.ingredientName)
    if (!previous || (previous.matchStatus !== 'HIT' && detail.matchStatus === 'HIT')) {
      map.set(detail.ingredientName, detail)
    }
  }
  return map
})

function cellState(detail) {
  if (!detail) return 'miss'
  if (detail.matchStatus === 'HIT') {
    if (detail.matchType === 'CROSS_REACTIVITY' || detail.matchType === 'RELATED') return 'cross'
    return 'hit'
  }
  if (detail.matchStatus === 'DATA_MISSING') return 'unknown'
  if (detail.matchStatus === 'UNCERTAIN') return 'cross'
  return 'miss'
}

const blisterCells = computed(() => {
  const ingredients = drug.value?.ingredients || []
  if (ingredients.length) {
    return ingredients.map((item) => ({
      name: item.name,
      kind: (item.role || item.ingredientType) === 'ACTIVE' ? 'active' : 'excip',
      state: cellState(detailMap.value.get(item.name))
    }))
  }
  const names = new Set()
  for (const detail of screening.value.details || []) {
    if (detail.ingredientName) names.add(detail.ingredientName)
  }
  return [...names].map((name) => ({
    name,
    kind: 'active',
    state: cellState(detailMap.value.get(name))
  }))
})

const activeCells = computed(() => {
  const rows = blisterCells.value.filter((cell) => cell.kind === 'active')
  if (rows.length) return rows
  return [{ name: '成分清单', kind: 'active', state: 'unknown' }]
})

const excipientCells = computed(() => {
  const rows = blisterCells.value.filter((cell) => cell.kind !== 'active')
  if (rows.length) return rows
  return [{ name: '辅料清单', kind: 'excip', state: 'unknown' }]
})

const excipientCount = computed(() => {
  const rows = blisterCells.value.filter((cell) => cell.kind !== 'active')
  return rows.length || '—'
})

const ingredientsFallback = computed(() =>
  (drug.value?.ingredients || []).length ? '' : '成分表未收录，仅列出参与比对的项目。'
)

const sourceTitles = computed(() =>
  (drug.value?.sources || [])
    .map((item) => item.documentTitle || item.sourceName)
    .filter(Boolean)
    .join('、')
)

const summaryText = computed(() => {
  const s = screening.value
  if (isNoHit.value) {
    return `本药 ${ingredientRows.value.length} 项成分均未命中档案中的已审核规则；知识库没有收录的规则不会出现在这次比对中。`
  }
  if (displayMeta.value.tone === 'gray') {
    return s.resultSummary || grayReason.value
  }
  const parts = hitDetails.value.map(
    (item) =>
      `${item.ingredientName}（${INGREDIENT_ROLE_TEXT[item.ingredientRole] || '成分'}）与你的过敏原「${item.allergenName}」相关`
  )
  const base = `发现 ${hitDetails.value.length} 项与你的档案相关：${parts.join('；')}。`
  if (crossDetails.value.length) {
    return `${base} 其中包含交叉反应，说明该药与你的过敏史不能当作完全无关。`
  }
  return base
})

const stampText = computed(() => {
  if (isNoHit.value) return '未命中'
  return { red: '高风险', orange: '交叉风险', yellow: '低风险', gray: '不可判定' }[
    displayMeta.value.tone
  ] || '不可判定'
})

const stampClass = computed(() => {
  if (isNoHit.value) return 'stamp--safe'
  return {
    red: 'stamp--high',
    orange: 'stamp--mid',
    yellow: 'stamp--mid',
    gray: 'stamp--unknown'
  }[displayMeta.value.tone] || 'stamp--unknown'
})

const verdictShort = computed(() => {
  if (isNoHit.value) return '未命中档案'
  return {
    red: '建议停药核对',
    orange: '需医生确认后再用',
    yellow: '留意观察',
    gray: '成分待补全'
  }[displayMeta.value.tone] || '成分待补全'
})

const verdictCode = computed(() => {
  if (isNoHit.value) return 'NO HIT · 0 RULE'
  if (displayMeta.value.tone === 'gray') {
    return `INCOMPLETE · ${Math.max(missingDetails.value.length, 1)} GAP`
  }
  if (crossDetails.value.length) {
    return `CROSS RULE · ${crossDetails.value.length} OF ${hitDetails.value.length}`
  }
  return `RULE HIT · ${hitDetails.value.length} OF ${Math.max(ingredientRows.value.length, hitDetails.value.length)}`
})

const verdictHits = computed(() => {
  if (isNoHit.value) return []
  if (isIncomplete.value) {
    const rows = missingDetails.value.slice(0, 3).map((item, index) => ({
      key: `m-${index}`,
      left: item.ingredientName || '成分数据',
      right: '数据缺失'
    }))
    return rows
  }
  return hitDetails.value.map((item, index) => ({
    key: item.detailId || index,
    left: `${item.ingredientName} → ${item.allergenName}`,
    right: `${shortAllergy(item.allergyRecord)}${item.matchType === 'CROSS_REACTIVITY' ? ' · 同类' : ''}`
  }))
})

const actionText = computed(() => {
  if (isNoHit.value) {
    return '未命中不等于安全：知识库未收录的规则不会出现在这次比对里，请仍以说明书与药师意见为准。'
  }
  switch (displayMeta.value.tone) {
    case 'red':
      return '请勿自行服用，先携带本页提示咨询医师或药师。'
    case 'orange':
      return '中风险不等于禁止。请先向医师 / 药师确认，再决定是否服用，不要自行加量或连续多日服用。'
    case 'yellow':
      return '低风险不等于可以随意服用。请按说明书剂量使用，并留意是否出现皮疹、瘙痒或呼吸不适。'
    default:
      return '未完成比对 ≠ 安全。请勿据此判断这盒药可以服用。'
  }
})

const basisRows = computed(() => {
  const rows = (screening.value.details || []).filter(
    (item) => item.matchStatus === 'HIT' || item.matchStatus === 'DATA_MISSING'
  )
  if (rows.length) return rows
  if (isNoHit.value) {
    return ingredientRows.value.map((item) => ({
      ingredientName: item.name,
      matchBasis: '未命中档案中的已审核规则；知识库未收录与该成分对应的过敏规则',
      sourceTitle: '规则引擎'
    }))
  }
  return hitDetails.value
})

const canPlayRitual = computed(() => !isIncomplete.value)

const adviceSections = computed(() => {
  if (!advice.value) return []
  return [
    { key: 'explanation', title: '结果解释', text: advice.value.explanation },
    { key: 'alternatives', title: '替代药物方向（信息性）', text: advice.value.alternatives },
    { key: 'seeDoctor', title: '就医提醒', text: advice.value.seeDoctor },
    { key: 'emergency', title: '应急处理建议', text: advice.value.emergency }
  ].filter((item) => item.text)
})

function ruleCode(row, index) {
  if (row.detailId) return `D-${String(row.detailId).padStart(3, '0')}`
  return `R-${String(index + 1).padStart(3, '0')}`
}

function recordText(text) {
  if (!text) return '记录未标注'
  return String(text)
    .replace('HIGH', '重度')
    .replace('MEDIUM', '中度')
    .replace('LOW', '轻度')
    .replace('UNKNOWN', '程度未填')
    .replace('CONFIRMED', '医生已确认')
    .replace('SUSPECTED', '未确认')
    .replace('RULED_OUT', '已排除')
}

function shortAllergy(text) {
  const value = String(text || '')
  if (value.includes('休克')) return '曾致休克'
  if (value.includes('重度') || value.includes('HIGH')) return '重度'
  if (value.includes('中度') || value.includes('MEDIUM')) return '中度'
  if (value.includes('轻度') || value.includes('LOW')) return '轻度'
  return '已记录'
}

function scrollToAi() {
  const element = document.getElementById('ai-note')
  if (element) {
    element.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
}

function openSources() {
  sourcesOpen.value = true
}

function closeRitual() {
  ritualVisible.value = false
  if (screening.value.screeningId) {
    sessionStorage.setItem(`allergy.ritual.${screening.value.screeningId}`, '1')
  }
}

async function copyText(text, tip) {
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success(tip)
  } catch {
    const area = document.createElement('textarea')
    area.value = text
    document.body.appendChild(area)
    area.select()
    document.execCommand('copy')
    document.body.removeChild(area)
    ElMessage.success(tip)
  }
}

function copyClinic() {
  const lines = [
    '复诊摘要',
    `筛查药品：${drugTitle.value}`,
    `筛查时间：${formatDate(screening.value.createdAt)}`,
    `筛查结论：${stampText.value}`,
    `命中项：${hitDetails.value.map((item) => `${item.ingredientName} → ${item.allergenName}`).join('；') || '无'}`,
    `规则依据：${hitDetails.value.map((item) => item.matchBasis).filter(Boolean).join('；') || '见筛查记录'}`,
    '请结合纸质过敏史与说明书，由医师判断用药方案。'
  ]
  copyText(lines.join('\n'), '复诊摘要已复制')
}

async function rescreen(candidate) {
  if (!screening.value.profileId) return
  const created = await createScreening({
    profileId: screening.value.profileId,
    drugId: candidate.drugId
  })
  router.push(`/result/${created.screeningId}`)
}

async function load() {
  const id = Number(route.params.id)
  if (!id) return
  loading.value = true
  try {
    screening.value = await getScreening(id)
    if (screening.value.drugId) {
      try {
        drug.value = await getDrug(screening.value.drugId)
      } catch {
        drug.value = null
      }
    }
    setSpectrum(
      displayMeta.value.spectrum,
      drugTitle.value,
      isNoHit.value
        ? '未命中'
        : displayMeta.value.tone === 'gray'
          ? '未完成筛查'
          : displayMeta.value.label
    )
    if (displayMeta.value.tone !== 'gray') {
      const played = sessionStorage.getItem(`allergy.ritual.${id}`)
      ritualVisible.value = !played
    }
    loadAdvice(id)
  } finally {
    loading.value = false
  }
}

async function openEvidence(relationId = null, detailId = null) {
  const id = Number(route.params.id)
  if (!id) return
  evidenceFocus.value = relationId
  if (evidenceCache && evidenceCacheId === id) {
    evidenceBundle.value = evidenceCache
    evidenceOpen.value = true
    return
  }
  evidenceOpen.value = true
  evidenceBundle.value = null
  try {
    const data = await getScreeningEvidence(id)
    const bundle = fromScreeningEvidence(data)
    if (detailId) {
      const item = bundle.items.find((it) => String(it.detailId) === String(detailId))
      if (item && !relationId) evidenceFocus.value = item.relationId
    }
    evidenceCache = bundle
    evidenceCacheId = id
    evidenceBundle.value = bundle
  } catch (e) {
    evidenceOpen.value = false
    ElMessage.error(e?.response?.data?.message || '证据加载失败，请稍后重试')
  }
}

async function openAdviceEvidence() {
  await openEvidence()
  if (!evidenceBundle.value) return
  const src = advice.value
  evidenceBundle.value = {
    ...evidenceBundle.value,
    title: '筛查结论 + AI 辅助建议依据',
    ai: {
      answerSource: src?.fallbackUsed ? '本地模板（降级回答）' : 'AI 辅助生成（仅转述规则结果，不参与判定）',
      toolCalls: [],
      evidence: [],
      nextStep: 'AI 辅助建议仅对上方规则引擎结果做通俗解释，不能改变风险等级；如与规则结论不一致，以规则引擎为准。',
      note: src?.disclaimer || ''
    }
  }
}

async function loadAdvice(id) {
  adviceLoading.value = true
  adviceError.value = ''
  try {
    let data = await getScreeningAdvice(id)
    if (!data) {
      data = await generateScreeningAdvice(id)
    }
    advice.value = data
  } catch {
    adviceError.value = 'AI 辅助建议暂不可用，不影响上方规则筛查结论。'
  } finally {
    adviceLoading.value = false
  }
}

async function refreshAdvice() {
  const id = Number(route.params.id)
  if (!id || adviceLoading.value) return
  adviceLoading.value = true
  adviceError.value = ''
  try {
    advice.value = await generateScreeningAdvice(id)
  } catch {
    adviceError.value = 'AI 辅助建议重新生成失败，不影响上方规则筛查结论。'
  } finally {
    adviceLoading.value = false
  }
}

onMounted(() => {
  load()
})
</script>

<style scoped>
.basis__head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px 16px;
}

.basis__head h3 {
  margin: 0 0 10px;
}

.ai__acts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

.eyebrow {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 18px;
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.18em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.eyebrow::after {
  content: "";
  flex: 1;
  height: 1px;
  background: var(--line);
}

/* ---------- 药品页头 ---------- */
.drughead {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 24px;
  align-items: end;
  padding-bottom: 16px;
  border-bottom: 2px solid var(--ink);
}

.drughead h1 {
  font-size: var(--t-h1);
  overflow-wrap: anywhere;
}

.drughead .meta {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  gap: 0 18px;
  font-family: var(--f-mono);
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
  letter-spacing: 0.03em;
}

.drughead .meta b {
  color: var(--ink-2);
  font-weight: 500;
}

.drughead__id {
  display: flex;
  flex-direction: column;
  gap: 2px;
  text-align: right;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
  line-height: 1.7;
}

.drughead__id strong {
  display: block;
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink);
  letter-spacing: 0.1em;
}

/* ---------- 两栏 ---------- */
.result-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(280px, 0.55fr);
  gap: clamp(24px, 4vw, 52px);
  margin-top: 32px;
  align-items: start;
}

.board-col {
  min-width: 0;
}

.sheet-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.sheet-head h2 {
  font-size: var(--t-h2);
}

.legend {
  display: flex;
  gap: 14px;
  flex-wrap: wrap;
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.legend__dot {
  display: inline-block;
  width: 9px;
  height: 9px;
  margin-right: 5px;
  border-radius: 50%;
  vertical-align: -1px;
}

.legend__dot--pill {
  background: radial-gradient(circle at 34% 28%, #fff, #D8DED6 60%, #AFB7AE);
}

.legend__dot--hit {
  background: radial-gradient(circle at 38% 30%, #E98A78, #9C2B21);
}

.legend__dot--cross {
  background: radial-gradient(circle at 34% 28%, #fff, #E3C99B 62%, #B99354);
}

.legend__dot--unknown {
  background: repeating-linear-gradient(45deg, #EAE7DD 0 3px, #C9C4B5 3px 6px);
}

.strip {
  margin-bottom: 24px;
}

.strip__cap {
  display: flex;
  align-items: baseline;
  gap: 9px;
  margin: 0 0 8px;
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
}

.strip__cap b {
  font-family: var(--f-sans);
  font-size: calc(12.5px * var(--fs-scale));
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--ink);
}

.strip__cap s {
  text-decoration: none;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
  letter-spacing: 0.06em;
}

.strip__cap em {
  margin-left: auto;
  font-style: normal;
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
  letter-spacing: 0.02em;
}

/* ---------- 结论栏 ---------- */
.verdict-col {
  min-width: 0;
}

.verdict {
  position: sticky;
  top: 88px;
  border-top: 2px solid var(--ink);
  padding-top: 16px;
}

.verdict__cap {
  margin-bottom: 16px;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.18em;
  color: var(--ink-3);
}

.verdict__body {
  position: relative;
  padding: 16px 16px 20px;
  background: var(--card);
  border: 1px solid var(--line-2);
}

.stamp {
  position: absolute;
  right: -10px;
  top: -16px;
  z-index: 2;
  padding: 5px 12px 6px;
  border: 2.5px double currentColor;
  border-radius: 3px;
  font-family: var(--f-display);
  font-size: calc(19px * var(--fs-scale));
  letter-spacing: 0.16em;
  transform: rotate(-7deg);
  opacity: 0.93;
  mix-blend-mode: multiply;
  background: rgba(251, 249, 243, 0.4);
  animation: stampIn 0.5s var(--ease) both;
  animation-delay: 0.55s;
}

.stamp::after {
  content: "";
  position: absolute;
  inset: 0;
  pointer-events: none;
  background: repeating-linear-gradient(45deg, rgba(0, 0, 0, 0.05) 0 1px, transparent 1px 3px);
}

@keyframes stampIn {
  0% {
    opacity: 0;
    transform: rotate(-7deg) scale(1.5);
  }
  60% {
    opacity: 0.9;
    transform: rotate(-7deg) scale(0.97);
  }
  100% {
    opacity: 0.86;
    transform: rotate(-7deg) scale(1);
  }
}

.stamp--high {
  color: var(--red);
}

.stamp--mid {
  color: #8A5A10;
}

.stamp--unknown {
  color: #6E6A5E;
}

.stamp--safe {
  color: var(--safe);
}

.verdict__level {
  margin-bottom: 8px;
  font-family: var(--f-display);
  font-size: calc(20px * var(--fs-scale));
  line-height: 1.3;
  letter-spacing: 0.02em;
}

.verdict__level small {
  display: block;
  margin-bottom: 6px;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
}

.verdict__sum {
  font-size: calc(13.5px * var(--fs-scale));
  color: var(--ink-2);
  line-height: 1.75;
}

.verdict__hits {
  margin-top: 16px;
  border-top: 1px solid var(--line);
  padding-top: 12px;
}

.hitline {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  padding: 5px 0;
  font-size: calc(12.5px * var(--fs-scale));
}

.hitline b {
  font-weight: 600;
}

.hitline span {
  align-self: center;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.verdict__emergency {
  margin-top: 12px;
  padding: 8px 10px;
  border-left: 3px solid var(--red);
  background: var(--red-wash);
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.7;
  color: var(--red-deep);
}

.verdict__action {
  margin-top: 14px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
}

.verdict__acts {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 16px;
}

.verdict__acts .btn--quiet {
  justify-content: flex-start;
  text-align: left;
}

.btn--solid {
  background: var(--ink);
  border-color: var(--ink);
  color: var(--paper);
}

.btn--solid:hover {
  background: var(--red-deep);
  border-color: var(--red-deep);
  color: var(--paper);
}

.ritual-wrap {
  margin-top: 16px;
  border-top: 1px solid var(--line);
  padding-top: 12px;
}

/* ---------- 依据表 ---------- */
.basis {
  margin-top: 48px;
  border-top: 2px solid var(--ink);
  padding-top: 16px;
}

.basis h3 {
  margin-bottom: 12px;
  font-family: var(--f-display);
  font-size: calc(1.05rem * var(--fs-scale));
}

.basis__scroll {
  overflow-x: auto;
}

.basis table {
  width: 100%;
  border-collapse: collapse;
  font-size: calc(12.5px * var(--fs-scale));
}

.basis th {
  padding: 0 10px 8px 0;
  border-bottom: 1px solid var(--line-2);
  text-align: left;
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  font-weight: 400;
  letter-spacing: 0.1em;
  color: var(--ink-3);
  text-transform: uppercase;
  white-space: nowrap;
}

.basis td {
  padding: 10px 10px 10px 0;
  border-bottom: 1px solid var(--line);
  vertical-align: top;
  line-height: 1.6;
}

.basis tr:hover td {
  background: rgba(233, 229, 217, 0.45);
}

.basis .rid {
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
  white-space: nowrap;
}

.basis .src {
  color: var(--ink-3);
  font-size: calc(11.5px * var(--fs-scale));
}

.basis__reason {
  max-width: 68ch;
  font-size: calc(13px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-2);
}

.candidate-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 0;
  border-bottom: 1px solid var(--line);
}

.candidate-row__name {
  font-size: calc(14px * var(--fs-scale));
  font-weight: 500;
}

.candidate-row__meta {
  margin-top: 2px;
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
}

/* ---------- 交叉链 ---------- */
.xa-chain {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 92px minmax(0, 1fr);
  align-items: center;
  gap: 8px;
  padding: 16px;
  border: 1px solid var(--line);
  background: var(--card);
}

.xa-node {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.xa-node__cap {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.1em;
  color: var(--ink-3);
}

.xa-node strong {
  font-size: calc(14px * var(--fs-scale));
}

.xa-node__sev {
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-3);
}

.xa-node--drug {
  text-align: right;
}

.xa-link {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
}

.xa-link__line {
  width: 100%;
  height: 1px;
  background: var(--amber);
}

.xa-link__tag {
  position: absolute;
  padding: 1px 5px;
  background: var(--amber-wash);
  border: 1px solid rgba(169, 111, 22, 0.4);
  color: var(--amber);
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.08em;
  white-space: nowrap;
}

/* ---------- AI ---------- */
.ai {
  margin-top: 32px;
  padding: 20px;
  border: 1px solid var(--line-2);
  border-left: 3px solid var(--ink);
  background: var(--card);
}

.ai__cap {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.ai__cap b {
  font-size: calc(13px * var(--fs-scale));
  letter-spacing: 0.04em;
}

.ai p {
  font-size: calc(13.5px * var(--fs-scale));
  line-height: 1.85;
  color: var(--ink-2);
}

.ai p + p {
  margin-top: 10px;
}

.ai__note {
  margin-top: 12px;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
  line-height: 1.7;
}

.ai__part + .ai__part {
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px dashed var(--line);
}

.ai__part h4 {
  margin-bottom: 4px;
  font-size: calc(12px * var(--fs-scale));
  font-weight: 600;
  letter-spacing: 0.06em;
  color: var(--ink);
}

.ai__part p {
  font-size: calc(13.5px * var(--fs-scale));
  line-height: 1.85;
  color: var(--ink-2);
}

/* ---------- 药品信息 ---------- */
.drug-photo {
  margin: 12px 0 18px;
  border: 1px solid var(--line);
  border-radius: 2px;
  overflow: hidden;
  background: var(--paper);
  display: inline-block;
}
.drug-photo img {
  display: block;
  width: 100%;
  max-width: 360px;
  height: auto;
}
.drug-photo__cap {
  display: block;
  padding: 5px 10px;
  background: var(--ink);
  color: var(--paper);
  font-size: calc(11px * var(--fs-scale));
  letter-spacing: .03em;
}
.info-list {
  margin: 8px 0 0;
}

.info-row {
  display: grid;
  grid-template-columns: 132px minmax(0, 1fr);
  gap: 16px;
  padding: 9px 0;
  border-bottom: 1px solid var(--line);
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
}

.info-row dt {
  color: var(--ink-3);
}

.info-row dd {
  margin: 0;
  color: var(--ink-2);
}

.source-item {
  padding: 10px 0;
  border-bottom: 1px solid var(--line);
}

.source-item strong {
  font-size: calc(13px * var(--fs-scale));
}

.source-item p {
  margin-top: 2px;
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
}

/* ---------- 响应式 ---------- */
@media (max-width: 980px) {
  .result-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .verdict {
    position: static;
    margin-top: 8px;
  }
}

@media (max-width: 560px) {
  .drughead {
    grid-template-columns: minmax(0, 1fr);
  }

  .drughead__id {
    text-align: left;
    margin-top: 8px;
  }

  .legend {
    display: none;
  }

  .strip__cap em {
    display: none;
  }

  .basis table {
    min-width: 520px;
  }

  .xa-chain {
    grid-template-columns: minmax(0, 1fr);
  }

  .xa-node--drug {
    text-align: left;
  }

  .xa-link {
    height: 40px;
    flex-direction: column;
  }

  .xa-link__line {
    width: 1px;
    height: 100%;
  }

  .info-row {
    grid-template-columns: 96px minmax(0, 1fr);
    gap: 10px;
  }
}
</style>
