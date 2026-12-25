<template>
  <div class="page">
    <PageTabs v-model="activeTab" :items="tabs" label="药品信息" />
    <template v-if="activeTab === 'search'">

    <div class="search-grid">
      <div>
        <h1 class="lede">这一盒药，<br />有没有<em>你的过敏原</em>？</h1>

        <div class="rxwrap">
          <form class="rxbar" @submit.prevent="goSearch">
            <span class="rxbar__mark" aria-hidden="true">Rx</span>
            <input
              id="drugKeyword"
              v-model.trim="keyword"
              type="search"
              placeholder="例如：阿莫西林克拉维酸钾片 / 布洛芬"
              aria-label="输入药品名称"
              autocomplete="off"
              @keydown.esc="closeSuggestions"
              @blur="closeSuggestions"
            />
            <button class="rxbar__go" type="submit" :disabled="!keyword.trim()">核对</button>
          </form>
          <div class="scan-entry">
            <router-link class="scan-entry__link" to="/scan">
              <span aria-hidden="true">📷</span> 拍下药盒识药
            </router-link>
            <router-link class="scan-entry__link" :to="{ path: '/scan', query: { tab: 'symptom' } }">
              <span aria-hidden="true">🩺</span> 出现过敏症状？
            </router-link>
          </div>
          <div v-if="suggestOpen && (suggestLoading || suggestions.length)" class="rx-suggest">
            <p v-if="suggestLoading && !suggestions.length" class="rx-suggest__hint mono">正在检索本地药库…</p>
            <button
              v-for="item in suggestions"
              :key="item.drugId"
              class="rx-suggest__row"
              type="button"
              @mousedown.prevent
              @click="pickSuggestion(item)"
            >
              <span class="rx-suggest__name">{{ item.genericName }}</span>
              <span class="rx-suggest__meta mono">
                {{ item.dosageForm || '剂型未记录' }} · {{ item.strength || '规格未记录' }}
              </span>
            </button>
          </div>
        </div>

        <div v-if="session.searchHistory.length" class="recentq">
          <p class="recentq__cap mono">RECENT KEYWORDS · 最近查过</p>
          <button
            v-for="item in session.searchHistory"
            :key="item"
            class="recentq__row"
            type="button"
            @click="useKeyword(item)"
          >
            <span class="recentq__kw">{{ item }}</span>
            <span class="mono">→</span>
          </button>
          <button class="link-quiet" type="button" style="margin-top: 10px" @click="clearSearchHistory">
            清空关键词
          </button>
        </div>
      </div>

      <aside>
        <div class="dossier">
          <div class="dossier__cap">
            <b>你的过敏原</b>
            <span>{{ allergyCount }} 项 · 已核验</span>
          </div>

          <div v-if="!allergies.length" class="dossier__empty">
            还没有过敏记录。没有记录时，系统无法判断药品是否与你冲突。
            <router-link to="/profile">去建立档案 →</router-link>
          </div>
          <div v-else class="alg">
            <div v-for="(item, index) in allergies" :key="item.profileAllergyId" class="alg__row">
              <span class="alg__no">A-{{ String(index + 1).padStart(2, '0') }}</span>
              <span class="alg__nm">{{ item.allergenName }}</span>
              <span class="alg__lv">
                <i class="dot" :class="severityDot(item.severityCode)"></i>{{ severityShort(item.severityCode) }}
              </span>
            </div>
          </div>

          <div class="dossier__stat">
            <div><b>{{ stats.month }}</b><span>本月核对</span></div>
            <div><b class="is-bad">{{ stats.hit }}</b><span>命中</span></div>
            <div><b>{{ stats.unknown }}</b><span>不可判定</span></div>
          </div>

          <div class="dossier__act">
            <router-link class="btn btn--ghost btn--block" to="/profile">管理过敏档案</router-link>
          </div>
        </div>
      </aside>
    </div>

    <div class="recent">
      <p class="recent__cap">RECENT · 最近查过</p>
      <p v-if="loadingRecent" class="tiny">正在读取筛查记录…</p>
      <p v-else-if="!recent.length" class="tiny">
        还没有筛查记录。完成一次筛查后，这里会保留最近查过的药。
      </p>
      <div v-else class="recent__list">
        <button
          v-for="item in recent.slice(0, 3)"
          :key="item.screeningId"
          class="recent__row"
          type="button"
          @click="$router.push(`/result/${item.screeningId}`)"
        >
          <span class="recent__d mono">{{ shortDate(item.createdAt) }}</span>
          <span class="recent__n">{{ item.drugName || item.inputDrugName }}</span>
          <span class="recent__v">
            <span class="tag" :class="tagClass(item)">{{ tagText(item) }}</span>
          </span>
        </button>
      </div>
      <router-link v-if="recent.length" class="link-quiet" to="/records">查看全部筛查记录 →</router-link>
    </div>
    </template>
    <CommonDrugsView v-else embedded />
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listAllergies, listScreenings, searchDrugs } from '../api'
import { session, pushSearchHistory, clearSearchHistory } from '../stores/session'
import { isNoKnownMatch, riskMeta, shortDate } from '../utils/risk'
import { debounce } from '../utils/debounce'
import PageTabs from '../components/PageTabs.vue'
import CommonDrugsView from './CommonDrugsView.vue'

const route = useRoute()
const router = useRouter()
const activeTab = computed({
  get: () => (route.query.tab === 'common' ? 'common' : 'search'),
  set: (tab) => router.replace({ path: '/search', query: tab === 'common' ? { tab: 'common' } : {} })
})
const tabs = [
  { key: 'search', label: '药品查询' },
  { key: 'common', label: '常见药品' }
]

const keyword = ref('')
const recent = ref([])
const allRecords = ref([])
const allergies = ref([])
const loadingRecent = ref(false)
const suggestions = ref([])
const suggestOpen = ref(false)
const suggestLoading = ref(false)
let suggestSeq = 0

async function loadSuggestions(value) {
  const seq = ++suggestSeq
  suggestLoading.value = true
  try {
    const page = await searchDrugs(value, 1, 6)
    if (seq !== suggestSeq) return
    suggestions.value = page?.items || []
    suggestOpen.value = true
  } catch {
    if (seq !== suggestSeq) return
    suggestions.value = []
    suggestOpen.value = false
  } finally {
    if (seq === suggestSeq) suggestLoading.value = false
  }
}

const debouncedSuggest = debounce(loadSuggestions, 300)

watch(keyword, (value) => {
  if (!value || !value.trim()) {
    debouncedSuggest.cancel()
    suggestSeq += 1
    suggestions.value = []
    suggestOpen.value = false
    suggestLoading.value = false
    return
  }
  suggestLoading.value = true
  debouncedSuggest(value)
})

function closeSuggestions() {
  suggestOpen.value = false
}

function pickSuggestion(item) {
  useKeyword(item.genericName)
}

const allergyCount = computed(() => allergies.value.length)

const stats = computed(() => {
  const now = new Date()
  const monthStart = new Date(now.getFullYear(), now.getMonth(), 1).getTime()
  let month = 0
  let hit = 0
  let unknown = 0
  for (const item of allRecords.value) {
    const time = new Date(String(item.createdAt || '').replace(' ', 'T')).getTime()
    if (Number.isFinite(time) && time >= monthStart) month += 1
    const tone = riskMeta(item).tone
    if (tone === 'red') hit += 1
    if (tone === 'gray' && !isNoHit(item)) unknown += 1
  }
  return {
    month: allRecords.value.length ? month : '—',
    hit: allRecords.value.length ? hit : '—',
    unknown: allRecords.value.length ? unknown : '—'
  }
})

function severityShort(code) {
  if (code === 'HIGH') return '高'
  if (code === 'MEDIUM') return '中'
  if (code === 'LOW') return '低'
  return '未填'
}

function severityDot(code) {
  if (code === 'HIGH') return 'dot--high'
  if (code === 'MEDIUM') return 'dot--mid'
  return 'dot--low'
}

function riskTone(item) {
  return riskMeta(item).tone
}

function isNoHit(item) {
  return isNoKnownMatch(item)
}

function tagClass(item) {
  if (isNoHit(item)) return 'tag--safe'
  const tone = riskTone(item)
  if (tone === 'red') return 'tag--high'
  if (tone === 'orange' || tone === 'yellow') return 'tag--mid'
  return 'tag--unknown'
}

function tagText(item) {
  if (isNoHit(item)) return '未命中'
  const tone = riskTone(item)
  if (tone === 'red') return `命中 ${item.matchedCount || 1}`
  if (tone === 'orange') return `交叉 ${item.matchedCount || 1}`
  if (tone === 'yellow') return `低风险 ${item.matchedCount || 1}`
  return '不可判定'
}

async function loadRecent() {
  if (!session.profileId) {
    recent.value = []
    allRecords.value = []
    return
  }
  loadingRecent.value = true
  try {
    const [page, all] = await Promise.all([
      listScreenings(session.profileId, 1, 6),
      listScreenings(session.profileId, 1, 50)
    ])
    recent.value = page?.items || []
    allRecords.value = all?.items || []
  } catch {
    recent.value = []
    allRecords.value = []
  } finally {
    loadingRecent.value = false
  }
}

async function loadAllergies() {
  if (!session.profileId) {
    allergies.value = []
    return
  }
  try {
    allergies.value = (await listAllergies(session.profileId)) || []
  } catch {
    allergies.value = []
  }
}

function goSearch() {
  if (!keyword.value.trim()) {
    ElMessage.warning('请输入药品名称')
    return
  }
  useKeyword(keyword.value)
}

function useKeyword(text) {
  const value = String(text || '').trim()
  if (!value) return
  debouncedSuggest.cancel()
  suggestSeq += 1
  suggestOpen.value = false
  suggestLoading.value = false
  pushSearchHistory(value)
  router.push({ path: '/candidates', query: { keyword: value } })
}

onMounted(() => {
  loadRecent()
  loadAllergies()
})
</script>

<style scoped>
.eyebrow {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 20px;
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

.search-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(270px, 0.6fr);
  gap: clamp(24px, 5vw, 64px);
  align-items: start;
}

.lede {
  font-family: var(--f-display);
  font-size: var(--t-display);
  line-height: 1.22;
  letter-spacing: 0;
}

.lede em {
  position: relative;
  font-style: normal;
  white-space: nowrap;
}

.lede em::after {
  content: "";
  position: absolute;
  left: -2px;
  right: -2px;
  bottom: 0.08em;
  height: 0.32em;
  background: rgba(179, 46, 36, 0.16);
  z-index: -1;
}

.rxwrap {
  position: relative;
  margin-top: 32px;
}

/* DEC-104 拍照识药 / 症状分析入口 */
.scan-entry {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 14px;
}
.scan-entry__link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 7px 14px;
  border: 1px solid var(--line-2);
  border-radius: 999px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(13px * var(--fs-scale));
  text-decoration: none;
  transition: all var(--dur-fast) var(--ease);
}
.scan-entry__link:hover {
  border-color: var(--red);
  color: var(--red-deep);
  background: var(--red-wash);
}

.rxbar {
  display: flex;
  align-items: stretch;
  border: 1.5px solid var(--ink);
  background: var(--card);
  box-shadow: 4px 4px 0 var(--line-2);
}

.rx-suggest {
  position: absolute;
  top: calc(100% + 6px);
  left: 0;
  right: 0;
  z-index: 40;
  border: 1.5px solid var(--ink);
  background: var(--card);
  box-shadow: 4px 4px 0 var(--line-2);
}

.rx-suggest__hint {
  padding: 10px 14px;
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.rx-suggest__row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  padding: 10px 14px;
  border: 0;
  border-bottom: 1px dotted var(--line-2);
  background: none;
  text-align: left;
  cursor: pointer;
}

.rx-suggest__row:last-child {
  border-bottom: 0;
}

.rx-suggest__row:hover {
  background: var(--paper-2);
}

.rx-suggest__name {
  font-size: calc(13.5px * var(--fs-scale));
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rx-suggest__meta {
  flex: none;
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.rxbar__mark {
  width: 54px;
  display: grid;
  place-items: center;
  flex: none;
  border-right: 1.5px solid var(--ink);
  font-family: var(--f-display);
  font-style: italic;
  font-size: calc(20px * var(--fs-scale));
  letter-spacing: 0.02em;
  background: var(--paper);
}

.rxbar input {
  flex: 1;
  min-width: 0;
  padding: 16px;
  border: 0;
  background: none;
  color: var(--ink);
  font-family: var(--f-sans);
  font-size: calc(17px * var(--fs-scale));
}

.rxbar input::placeholder {
  color: var(--ink-3);
  font-family: var(--f-mono);
  font-size: calc(13px * var(--fs-scale));
  letter-spacing: 0.02em;
}

.rxbar input:focus {
  outline: none;
}

.rxbar__go {
  flex: none;
  padding: 0 22px;
  border: 0;
  background: var(--ink);
  color: var(--paper);
  font-size: calc(14px * var(--fs-scale));
  letter-spacing: 0.08em;
  cursor: pointer;
  transition: background 0.18s;
}

.rxbar__go:hover {
  background: var(--red-deep);
}

.rxbar__go:disabled {
  opacity: 0.42;
  cursor: not-allowed;
}

.recentq {
  margin-top: 28px;
  border-top: 1px solid var(--line);
  padding-top: 10px;
}

.recentq__cap {
  margin-bottom: 4px;
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.14em;
  color: var(--ink-3);
}

.recentq__row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  padding: 8px 0;
  border: 0;
  border-bottom: 1px dotted var(--line-2);
  background: none;
  color: var(--ink-2);
  text-align: left;
  cursor: pointer;
  transition: color 0.16s, padding 0.16s;
}

.recentq__row:hover {
  padding-left: 6px;
  color: var(--ink);
}

.recentq__kw {
  font-size: calc(13.5px * var(--fs-scale));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ---------- 档案卡 ---------- */
.dossier {
  border-top: 2px solid var(--ink);
  padding-top: 12px;
}

.dossier__cap {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  margin-bottom: 12px;
}

.dossier__cap b {
  font-size: calc(13.5px * var(--fs-scale));
  font-weight: 600;
  letter-spacing: 0.04em;
}

.dossier__cap span {
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.dossier__empty {
  padding: 14px 0;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-3);
}

.dossier__empty a {
  color: var(--red);
  text-decoration: underline;
  text-underline-offset: 3px;
}

.alg {
  display: flex;
  flex-direction: column;
}

.alg__row {
  display: grid;
  grid-template-columns: 26px minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  padding: 9px 0;
  border-bottom: 1px dotted var(--line-2);
}

.alg__no {
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.alg__nm {
  font-size: calc(13.5px * var(--fs-scale));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.alg__lv {
  display: flex;
  align-items: center;
  gap: 5px;
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.dossier__stat {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 1px;
  margin-top: 20px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}

.dossier__stat div {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.dossier__stat b {
  font-family: var(--f-mono);
  font-size: calc(19px * var(--fs-scale));
  font-weight: 400;
  letter-spacing: -0.02em;
  line-height: 1.2;
}

.dossier__stat b.is-bad {
  color: var(--red);
}

.dossier__stat span {
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--ink-3);
}

.dossier__act {
  margin-top: 16px;
}

/* ---------- 最近台账 ---------- */
.recent {
  margin-top: 48px;
  border-top: 2px solid var(--ink);
  padding-top: 12px;
}

.recent__cap {
  margin-bottom: 8px;
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.18em;
  color: var(--ink-3);
}

.recent__list {
  border-top: 1px solid var(--line);
}

.recent__row {
  display: grid;
  grid-template-columns: 96px minmax(0, 1fr) 120px;
  align-items: center;
  gap: 16px;
  width: 100%;
  padding: 11px 0;
  border: 0;
  border-bottom: 1px solid var(--line);
  background: none;
  text-align: left;
  cursor: pointer;
}

.recent__row:hover {
  background: var(--paper-2);
}

.recent__d {
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.recent__n {
  font-size: calc(14px * var(--fs-scale));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.recent__v {
  text-align: right;
}

@media (max-width: 980px) {
  .search-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .dossier {
    margin-top: 8px;
  }
}

@media (max-width: 560px) {
  .rxbar {
    flex-wrap: wrap;
  }

  .rxbar__mark {
    width: 44px;
    font-size: calc(17px * var(--fs-scale));
  }

  .rxbar input {
    padding: 13px 12px;
    font-size: calc(15px * var(--fs-scale));
  }

  .rxbar__go {
    width: 100%;
    padding: 12px;
  }

  .recent__row {
    grid-template-columns: 72px minmax(0, 1fr) 96px;
    gap: 10px;
  }
}
</style>
