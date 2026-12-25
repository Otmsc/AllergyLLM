<template>
  <div :class="embedded ? 'drug-registry' : 'page'">
    <h1 class="lede">本地药库<br /><em>已收录的药品</em></h1>

    <form class="rxbar rxbar--sm" @submit.prevent="applyFilter">
      <span class="rxbar__mark" aria-hidden="true">Rx</span>
      <input v-model.trim="filterKeyword" type="search" placeholder="在本地药库内再筛一次..." />
      <button v-if="filterKeyword" class="rxbar__reset" type="button" @click="clearFilter">清除</button>
    </form>

    <SkeletonBlock v-if="loading" variant="table" :rows="8" />
    <div class="ledger-hint" v-else-if="error" :class="['ledger-hint--err']">{{ error }}</div>
    <div class="ledger-hint" v-else-if="!records.length">本地药库暂无可展示的常见药品（仅展示已收录且带药品图片的有效药品）。</div>

    <template v-else>
      <p class="ledger-cap mono">
        共 {{ total }} 条 · 当前第 {{ page }} 页 / 每页 {{ pageSize }} 条
        <span v-if="filterKeyword" class="ledger-cap__tag">关键词：{{ filterKeyword }}</span>
      </p>

      <div class="ledger-grid">
        <div class="ledger-row ledger-row--head" role="row">
          <span class="ledger-row__c ledger-row__c--img">药品</span>
          <span class="ledger-row__c ledger-row__c--idx mono">#</span>
          <span class="ledger-row__c">通用名 / 商品名</span>
          <span class="ledger-row__c">剂型</span>
          <span class="ledger-row__c">生产厂商</span>
          <span class="ledger-row__c ledger-row__c--date mono">录入方式</span>
          <span class="ledger-row__c ledger-row__c--date mono">更新时间</span>
        </div>

        <div
          v-for="(d, i) in records"
          :key="d.drugId"
          class="ledger-row ledger-row--link"
          role="link"
          tabindex="0"
          :title="`查看 ${d.genericName} 的详细信息`"
          @click="goDetail(d)"
          @keydown.enter="goDetail(d)"
        >
          <span class="ledger-row__c ledger-row__c--img">
            <img :src="resolveAssetUrl(d.imageUrl)" :alt="d.genericName" class="drug-thumb" loading="lazy"
                 @error="onImgError(d)" />
          </span>
          <span class="ledger-row__c ledger-row__c--idx mono">{{ (page - 1) * pageSize + i + 1 }}</span>
          <span class="ledger-row__c">
            <strong>{{ d.genericName }}</strong>
            <small v-if="d.brandName && d.brandName !== d.genericName">· {{ d.brandName }}</small>
          </span>
          <span class="ledger-row__c">{{ d.dosageForm || '—' }}</span>
          <span class="ledger-row__c">{{ d.manufacturer || '—' }}</span>
          <span class="ledger-row__c ledger-row__c--date mono">
            <span :class="['tag', sourceTagClass(d.labelVersion)]">{{ sourceLabel(d.labelVersion) }}</span>
          </span>
          <span class="ledger-row__c ledger-row__c--date mono">{{ fmtDate(d.createdAt) }}</span>
        </div>
      </div>

      <div class="ledger-pager" v-if="total > pageSize">
        <button class="btn btn--ghost" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="ledger-pager__info mono">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
        <form class="ledger-pager__jump" @submit.prevent="jumpPage">
          <label for="drug-page-input">跳至</label>
          <input
            id="drug-page-input"
            v-model="pageInput"
            type="number"
            inputmode="numeric"
            min="1"
            :max="totalPages"
            step="1"
            :disabled="loading"
            aria-label="输入要跳转的页码"
          />
          <span>页</span>
          <button class="btn btn--ghost" type="submit" :disabled="loading">确定</button>
          <span v-if="pageError" class="ledger-pager__error" role="alert">{{ pageError }}</span>
        </form>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, ref, watch, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { listDrugRegistry } from '../api'
import SkeletonBlock from '../components/SkeletonBlock.vue'
import { resolveAssetUrl } from '../utils/assets'
import { debounce } from '../utils/debounce'

defineProps({
  embedded: { type: Boolean, default: false }
})

const router = useRouter()

const records = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const error = ref('')
const filterKeyword = ref('')
const appliedKeyword = ref('')
const pageInput = ref('1')
const pageError = ref('')
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

watch(page, (value) => {
  pageInput.value = String(value)
  pageError.value = ''
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    // http 拦截器已解包 body.data，此处直接拿到 { total, page, size, items }
    const resp = await listDrugRegistry(appliedKeyword.value, page.value, pageSize.value)
    // 无图片信息的药品不展示（后端已过滤，前端再兜底一次）
    const items = (resp?.items ?? []).filter((item) => item.imageUrl && String(item.imageUrl).trim())
    records.value = items
    total.value = Math.max(0, (resp?.total ?? 0) - ((resp?.items?.length ?? 0) - items.length))
  } catch (e) {
    error.value = e?.response?.data?.message || '加载失败'
    records.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const debouncedFilter = debounce(applyFilter, 300)

watch(filterKeyword, (value) => {
  if (!value) {
    debouncedFilter.cancel()
    applyFilter()
    return
  }
  debouncedFilter()
})

function applyFilter() {
  debouncedFilter.cancel()
  page.value = 1
  appliedKeyword.value = filterKeyword.value
  load()
}
function clearFilter() { filterKeyword.value = '' }
function goPage(p) {
  pageError.value = ''
  if (loading.value || !Number.isInteger(p) || p < 1 || p > totalPages.value || p === page.value) return
  page.value = p
  load()
}
function jumpPage() {
  pageError.value = ''
  const target = Number(pageInput.value)
  if (!Number.isInteger(target) || target < 1 || target > totalPages.value) {
    pageError.value = `请输入 1 至 ${totalPages.value} 之间的整数页码`
    pageInput.value = String(page.value)
    return
  }
  goPage(target)
}

function goDetail(drug) {
  router.push(`/drugs/${drug.drugId}`)
}

/** 图片加载失败（缺失/失效）的药品直接移出常见药品展示，不使用占位符顶替。 */
function onImgError(drug) {
  const before = records.value.length
  records.value = records.value.filter((item) => item.drugId !== drug.drugId)
  if (records.value.length !== before) {
    total.value = Math.max(0, total.value - (before - records.value.length))
  }
}

function fmtDate(s) {
  if (!s) return '—'
  const d = new Date(s)
  if (Number.isNaN(d.getTime())) return s
  const pad = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

function sourceLabel(v) {
  if (!v) return '本地录入'
  if (v.startsWith('openFDA')) return '外部导入'
  if (v.includes('manual') || v.startsWith('v') || v.startsWith('label')) return '本地录入'
  return v.length > 18 ? v.slice(0, 16) + '…' : v
}
function sourceTagClass(v) {
  if (!v) return 'tag--gray'
  if (v.startsWith('openFDA')) return 'tag--amber'
  return 'tag--gray'
}

onMounted(load)
</script>

<style scoped>
.rxbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  max-width: 640px;
  margin-top: 24px;
}

.rxbar__mark {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 44px;
  height: 40px;
  border: 1.5px solid var(--ink);
  background: var(--paper);
  font-family: var(--f-display);
  font-style: italic;
  font-size: calc(16px * var(--fs-scale));
  letter-spacing: 0.02em;
}

.rxbar input {
  flex: 1 1 220px;
  min-width: 0;
  height: 40px;
  padding: 0 12px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink);
  font-family: var(--f-sans);
  font-size: calc(14px * var(--fs-scale));
}

.rxbar input::placeholder {
  color: var(--ink-3);
  font-family: var(--f-mono);
  font-size: calc(12px * var(--fs-scale));
}

.rxbar input:focus {
  border-color: var(--ink);
  outline: 2px solid var(--red-wash);
  outline-offset: 1px;
}

.rxbar__reset {
  flex: none;
  height: 40px;
  padding: 0 16px;
  border-radius: 2px;
  font-family: var(--f-sans);
  font-size: calc(13px * var(--fs-scale));
  letter-spacing: 0.04em;
  cursor: pointer;
  transition: background 0.18s, border-color 0.18s, color 0.18s;
}

.rxbar__reset {
  border: 1px solid var(--line-2);
  background: var(--card);
  color: var(--ink-2);
}

.rxbar__reset:hover {
  border-color: var(--ink);
  color: var(--ink);
}

.ledger-hint { padding: 14px 16px; border: 1px dashed var(--line-2); color: var(--ink-2); font-size: calc(14px * var(--fs-scale)); }
.ledger-hint--err { border-color: var(--red); color: var(--red-deep); }
.ledger-cap { margin: 18px 0 8px; color: var(--ink-2); font-size: calc(12px * var(--fs-scale)); letter-spacing: .03em; }
.ledger-cap__tag { margin-left: 8px; background: var(--red-wash); color: var(--red-deep); padding: 1px 6px; }

.ledger-grid { border-top: 1px solid var(--line); border-bottom: 1px solid var(--line); background: var(--paper-2); }
.ledger-row { display: grid; grid-template-columns: 64px 44px minmax(150px, 2fr) 120px 150px 130px 100px; gap: 12px; padding: 12px 16px; border-bottom: 1px dashed var(--line-2); font-size: calc(14px * var(--fs-scale)); align-items: center; }
.ledger-row:last-child { border-bottom: none; }
.ledger-row--head { background: var(--ink); color: var(--paper); font-size: calc(12px * var(--fs-scale)); letter-spacing: .04em; border-bottom: 1px solid var(--ink); }
.ledger-row--link { cursor: pointer; transition: background .18s ease, box-shadow .18s ease; }
.ledger-row--link:hover { background: var(--paper); box-shadow: inset 3px 0 0 var(--red); }
.ledger-row--link:focus-visible { outline: none; background: var(--paper); box-shadow: inset 3px 0 0 var(--red); }
.ledger-row__c--img { display: flex; justify-content: center; }
.ledger-row__c--idx { color: var(--ink-2); }
.ledger-row__c--date { color: var(--ink-2); font-size: calc(12px * var(--fs-scale)); }

.drug-thumb { width: 56px; height: 42px; object-fit: cover; border: 1px solid var(--line); border-radius: 2px; display: block; background: var(--paper); }
.drug-thumb--empty { display: flex; align-items: center; justify-content: center; color: var(--ink-3); font-size: calc(10px * var(--fs-scale)); background: var(--paper-2); }

.btn-link { color: var(--ink); text-decoration: underline; text-underline-offset: 3px; font-size: calc(13px * var(--fs-scale)); }
.btn-link:hover { color: var(--red-deep); }

.ledger-pager { display: flex; flex-wrap: wrap; gap: 10px; justify-content: center; margin-top: 20px; align-items: center; }
.ledger-pager__info { color: var(--ink-2); font-size: calc(12px * var(--fs-scale)); }
.ledger-pager__jump { display: flex; align-items: center; gap: 7px; margin-left: 8px; color: var(--ink-2); font-size: calc(12px * var(--fs-scale)); }
.ledger-pager__jump input { width: 58px; height: 34px; padding: 0 6px; border: 1px solid var(--line-2); border-radius: 2px; background: var(--paper); color: var(--ink); font: calc(12px * var(--fs-scale)) var(--f-mono); text-align: center; }
.ledger-pager__jump input:focus { border-color: var(--ink); outline: 2px solid var(--red-wash); outline-offset: 1px; }
.ledger-pager__jump .btn { min-height: 34px; padding: 0 12px; }
.ledger-pager__error { flex-basis: 100%; color: var(--red-deep); text-align: center; }

@media (max-width: 820px) {
  .ledger-row { grid-template-columns: 52px 38px minmax(110px, 2fr) 100px 90px; gap: 8px; padding: 10px 12px; }
  .ledger-row__c--date:last-of-type, .ledger-row__c:nth-child(6) { display: none; }
  .drug-thumb { width: 46px; height: 34px; }
}
</style>
