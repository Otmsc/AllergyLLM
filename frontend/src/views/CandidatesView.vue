<template>
  <div class="page">

    <form class="cand-search" @submit.prevent="submitSearch">
      <div class="cand-search__line">
        <AppIcon name="search-sm" :w="15" :h="15" />
        <input v-model.trim="keyword" type="search" autocomplete="off" placeholder="输入药名、商品名或通用名" />
        <button v-if="keyword" class="cand-search__clear" type="button" aria-label="清空关键词" @click="keyword = ''">
          ×
        </button>
      </div>
    </form>

    <div class="cand-head">
      <div>
        <h1>{{ loading ? '正在查询…' : `找到 ${total} 条结果` }}</h1>
        <p class="cand-head__meta mono">
          关键词 {{ activeKeyword || '—' }}　·　覆盖标准名 / 通用名 / 商品名 / 别名
        </p>
      </div>
      <span class="cand-head__sort mono">按相关度排序</span>
    </div>

    <p class="note note--medium">
      <span>同名不同规格的成分含量不同，请按你手里药盒上的规格选择，避免比错药。</span>
    </p>

    <div v-if="loading" class="sheet" style="margin-top: 20px">
      <div class="skeleton">
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
      </div>
    </div>

    <div v-else-if="!items.length" class="state" style="margin-top: 20px">
      <h2 class="state__title">没有找到「{{ activeKeyword }}」</h2>
      <p class="state__text">
        知识库可能尚未收录该药品。请核对药名，或携带药盒咨询药师——查不到不等于安全。
      </p>
      <div class="state__actions">
        <button class="btn btn--ghost btn--sm" type="button" @click="$router.push('/search')">
          返回重新搜索
        </button>
      </div>
    </div>

    <div v-else class="cand-grid">
      <aside class="cand-index">
        <p class="index-cap mono">索引 / 剂型</p>
        <button class="index-opt" :class="{ 'is-active': filterForm === '' }" type="button" @click="filterForm = ''">
          <span>全部</span><small class="mono">{{ items.length }}</small>
        </button>
        <button
          v-for="option in formOptions"
          :key="option.value"
          class="index-opt"
          :class="{ 'is-active': filterForm === option.value }"
          type="button"
          @click="filterForm = option.value"
        >
          <span>{{ option.value }}</span><small class="mono">{{ option.count }}</small>
        </button>

        <p class="index-cap mono" style="margin-top: 18px">索引 / 厂商</p>
        <button
          class="index-opt"
          :class="{ 'is-active': filterManufacturer === '' }"
          type="button"
          @click="filterManufacturer = ''"
        >
          <span>全部</span><small class="mono">{{ items.length }}</small>
        </button>
        <button
          v-for="option in manufacturerOptions"
          :key="option.value"
          class="index-opt"
          :class="{ 'is-active': filterManufacturer === option.value }"
          type="button"
          @click="filterManufacturer = option.value"
        >
          <span>{{ option.value }}</span><small class="mono">{{ option.count }}</small>
        </button>
      </aside>

      <div class="cand-list">
        <div v-if="!filteredItems.length" class="state" style="padding: 24px">
          <h3 class="state__title">当前筛选条件下没有结果</h3>
          <p class="state__text">请放宽筛选，或重新搜索药名。</p>
        </div>

        <button
          v-for="drug in filteredItems"
          :key="drug.drugId"
          class="cand-row"
          type="button"
          @click="pick(drug)"
        >
          <DoseIcon :form="drug.dosageForm" :tone="lastRisk(drug)?.tone === 'red' ? 'orange' : 'brand'" />

          <span class="cand-row__main">
            <span class="cand-row__title">
              <strong>{{ drug.genericName }}</strong>
              <small v-if="drug.brandName" class="mono">商品名 {{ drug.brandName }}</small>
            </span>
            <span class="cand-row__meta mono">
              {{ drug.strength || '规格未记录' }}　·　{{ drug.dosageForm || '剂型未记录' }}　·　{{ drug.manufacturer || '厂商未记录' }}
            </span>
            <span class="cand-row__meta mono">说明书版本 {{ drug.labelVersion || '未记录' }}</span>
          </span>

          <span class="cand-row__side">
            <span v-if="lastRisk(drug)" class="tag" :class="lastRiskTagClass(drug)">
              上次 · {{ lastRisk(drug).text }}
            </span>
            <span class="cand-row__pick" :class="{ 'is-loading': pickingId === drug.drugId }">
              {{ pickingId === drug.drugId ? '筛查中…' : '核对 →' }}
            </span>
          </span>
        </button>

        <p class="section-foot mono">
          选择后会用当前档案逐项比对成分　·　结论由规则引擎生成，可在结果页查看每条依据
        </p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '../components/AppIcon.vue'
import DoseIcon from '../components/DoseIcon.vue'
import { createScreening, listScreenings, searchDrugs } from '../api'
import { session, pushSearchHistory } from '../stores/session'
import { riskMeta, riskTagText } from '../utils/risk'
import { debounce } from '../utils/debounce'

const route = useRoute()
const router = useRouter()
const keyword = ref('')
const activeKeyword = ref('')
const items = ref([])
const total = ref(0)
const loading = ref(false)
const pickingId = ref(null)
const lastMap = ref({})
const filterForm = ref('')
const filterManufacturer = ref('')

const formOptions = computed(() => buildOptions('dosageForm'))
const manufacturerOptions = computed(() => buildOptions('manufacturer'))

const filteredItems = computed(() =>
  items.value.filter((drug) => {
    if (filterForm.value && drug.dosageForm !== filterForm.value) return false
    if (filterManufacturer.value && drug.manufacturer !== filterManufacturer.value) return false
    return true
  })
)

function buildOptions(field) {
  const map = new Map()
  for (const drug of items.value) {
    const value = drug[field]
    if (!value) continue
    map.set(value, (map.get(value) || 0) + 1)
  }
  return [...map.entries()].map(([value, count]) => ({ value, count }))
}

function lastRisk(drug) {
  const hit = lastMap.value[drug.drugId]
  if (!hit) return null
  const meta = riskMeta(hit)
  return { tone: meta.tone, text: riskTagText(hit) }
}

function lastRiskTagClass(drug) {
  const meta = lastRisk(drug)
  if (!meta) return 'tag--unknown'
  if (meta.tone === 'red') return 'tag--high'
  if (meta.tone === 'orange' || meta.tone === 'yellow') return 'tag--mid'
  return 'tag--unknown'
}

async function loadLastScreenings() {
  if (!session.profileId) return
  try {
    const page = await listScreenings(session.profileId, 1, 20)
    const map = {}
    for (const item of page?.items || []) {
      if (item.drugId && !map[item.drugId]) map[item.drugId] = item
    }
    lastMap.value = map
  } catch {
    lastMap.value = {}
  }
}

let searchSeq = 0

async function runSearch(value) {
  const seq = ++searchSeq
  const text = String(value || '').trim()
  activeKeyword.value = text
  filterForm.value = ''
  filterManufacturer.value = ''
  if (!text) {
    items.value = []
    total.value = 0
    loading.value = false
    return
  }
  loading.value = true
  try {
    const page = await searchDrugs(text, 1, 20)
    if (seq !== searchSeq) return
    items.value = page?.items || []
    total.value = page?.total || items.value.length
  } catch {
    if (seq !== searchSeq) return
    items.value = []
    total.value = 0
  } finally {
    if (seq === searchSeq) loading.value = false
  }
}

function syncUrl(value) {
  router.replace({ path: '/candidates', query: value ? { keyword: value } : {} })
}

const debouncedLiveSearch = debounce((value) => {
  runSearch(value)
  syncUrl(value)
}, 300)

watch(keyword, (value) => {
  if (value === activeKeyword.value) return
  if (!value) {
    debouncedLiveSearch.cancel()
    runSearch('')
    syncUrl('')
    return
  }
  debouncedLiveSearch(value)
})

function submitSearch() {
  if (!keyword.value.trim()) {
    ElMessage.warning('请输入药品名称')
    return
  }
  debouncedLiveSearch.cancel()
  pushSearchHistory(keyword.value)
  if (keyword.value !== activeKeyword.value) runSearch(keyword.value)
  syncUrl(keyword.value)
}

async function pick(drug) {
  if (!session.profileId) {
    ElMessage.warning('请先建立或选择一份过敏档案')
    router.push('/profile')
    return
  }
  if (pickingId.value) return
  pickingId.value = drug.drugId
  try {
    const screening = await createScreening({
      profileId: session.profileId,
      drugId: drug.drugId
    })
    pushSearchHistory(drug.genericName)
    router.push(`/result/${screening.screeningId}`)
  } finally {
    pickingId.value = null
  }
}

watch(() => route.query.keyword, (next) => {
  const value = String(next || '').trim()
  if (value === keyword.value) return
  debouncedLiveSearch.cancel()
  keyword.value = value
  runSearch(value)
})

onMounted(() => {
  const initial = String(route.query.keyword || '').trim()
  keyword.value = initial
  runSearch(initial)
  loadLastScreenings()
})
</script>

<style scoped>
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

.cand-search__line {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  max-width: 760px;
  height: 52px;
  padding: 0 14px;
  border: 1.5px solid var(--ink);
  background: var(--card);
  box-shadow: 4px 4px 0 var(--line-2);
  color: var(--ink-3);
}

.cand-search__line input {
  flex: 1;
  min-width: 0;
  height: 100%;
  border: 0;
  background: none;
  color: var(--ink);
  font: inherit;
  font-size: calc(15px * var(--fs-scale));
  outline: none;
}

.cand-search__line input::placeholder {
  font-family: var(--f-mono);
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
}

.cand-search__clear {
  flex: none;
  width: 26px;
  height: 26px;
  border: 0;
  background: none;
  color: var(--ink-3);
  font-size: calc(16px * var(--fs-scale));
  line-height: 1;
  cursor: pointer;
}

.cand-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px 24px;
  margin: 24px 0 14px;
}

.cand-head h1 {
  font-size: var(--t-h1);
}

.cand-head__meta {
  margin-top: 6px;
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.03em;
  color: var(--ink-3);
}

.cand-head__sort {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.cand-grid {
  display: grid;
  grid-template-columns: 200px minmax(0, 1fr);
  gap: 28px;
  margin-top: 18px;
  align-items: start;
}

.cand-index {
  position: sticky;
  top: 92px;
  padding: 12px 10px;
  border: 1px solid var(--line);
  background: var(--card);
}

.index-cap {
  padding: 0 6px 8px;
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.index-opt {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  width: 100%;
  min-height: 34px;
  margin-top: 2px;
  padding: 0 8px;
  border: 1px solid transparent;
  border-radius: 1px;
  background: none;
  color: var(--ink-2);
  font-size: calc(12.5px * var(--fs-scale));
  text-align: left;
  cursor: pointer;
  transition: background 0.14s, color 0.14s;
}

.index-opt:hover {
  background: var(--paper-2);
  color: var(--ink);
}

.index-opt.is-active {
  border-color: var(--line-2);
  background: var(--paper-2);
  color: var(--ink);
  font-weight: 600;
}

.index-opt small {
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.cand-list {
  min-width: 0;
  border-top: 1px solid var(--line);
}

.cand-row {
  display: grid;
  grid-template-columns: 40px minmax(0, 1fr) auto;
  align-items: center;
  gap: 14px;
  width: 100%;
  padding: 13px 6px;
  border: 0;
  border-bottom: 1px solid var(--line);
  background: none;
  text-align: left;
  cursor: pointer;
  transition: background 0.16s, padding 0.16s;
}

.cand-row:hover {
  background: var(--paper-2);
  padding-left: 12px;
}

.cand-row__main {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.cand-row__title {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 10px;
}

.cand-row__title strong {
  font-size: calc(15px * var(--fs-scale));
  font-weight: 600;
  color: var(--ink);
}

.cand-row__title small {
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
}

.cand-row__meta {
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.02em;
  color: var(--ink-3);
  line-height: 1.55;
}

.cand-row__side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  flex: none;
}

.cand-row__pick {
  font-family: var(--f-mono);
  font-size: calc(11px * var(--fs-scale));
  letter-spacing: 0.1em;
  color: var(--ink-3);
  white-space: nowrap;
}

.cand-row__pick.is-loading {
  color: var(--red);
}

.section-foot {
  margin-top: 12px;
  padding: 0 2px;
  font-size: calc(10px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

@media (max-width: 1023px) {
  .cand-grid {
    grid-template-columns: 170px minmax(0, 1fr);
    gap: 22px;
  }
}

@media (max-width: 767px) {
  .cand-grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 14px;
  }

  .cand-index {
    position: static;
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    padding: 10px;
  }

  .index-cap {
    width: 100%;
    padding: 4px 2px 2px;
  }

  .index-opt {
    width: auto;
    min-height: 32px;
    margin: 0;
    padding: 0 10px;
    border: 1px solid var(--line-2);
  }

  .cand-row {
    grid-template-columns: 38px minmax(0, 1fr);
    align-items: start;
    padding: 14px 4px;
    gap: 12px;
  }

  .cand-row__side {
    grid-column: 2 / 3;
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
    width: 100%;
    margin-top: 4px;
  }

  .cand-row__title strong {
    font-size: calc(14.5px * var(--fs-scale));
  }
}
</style>
