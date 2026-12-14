<template>
  <div class="page page--wide">
    <p class="admin-eyebrow">Admin / Medications</p>
    <h1 class="admin-title">全站 <em>用药记录</em></h1>

    <form class="admin-toolbar" @submit.prevent="applyFilter">
      <div class="field">
        <label class="field__label" for="med-from">用药开始日期（起）</label>
        <input id="med-from" v-model="fromDate" class="input" type="date" />
      </div>
      <div class="field">
        <label class="field__label" for="med-to">用药开始日期（止）</label>
        <input id="med-to" v-model="toDate" class="input" type="date" />
      </div>
      <div class="field">
        <label class="field__label" for="med-drug">药品名称</label>
        <input id="med-drug" v-model.trim="drugName" class="input" type="search" placeholder="输入药品名称" />
      </div>
      <div class="field">
        <label class="field__label" for="med-reaction">反应类型</label>
        <select id="med-reaction" v-model="reactionType" class="input">
          <option value="">全部</option>
          <option value="LOW">轻度</option>
          <option value="MEDIUM">中度</option>
          <option value="HIGH">重度</option>
          <option value="UNKNOWN">程度未填</option>
        </select>
      </div>
      <div class="admin-toolbar__spacer" />
      <button class="btn btn--ghost btn--sm" type="button" :disabled="loading" @click="reset">重置</button>
    </form>

    <div v-if="loading" class="admin-empty">正在加载用药记录…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>
    <div v-else-if="!rows.length" class="admin-empty">没有符合条件的用药记录。</div>

    <template v-else>
      <p class="admin-note">共 {{ total }} 条用药记录 · 第 {{ page }} / {{ totalPages }} 页</p>
      <div class="admin-table">
        <div class="admin-row admin-row--head" :style="gridStyle">
          <span>药品 / 档案</span>
          <span>剂量 / 频次</span>
          <span>用药周期</span>
          <span>状态</span>
          <span>反应汇总</span>
          <span>记录时间</span>
        </div>
        <div v-for="row in rows" :key="row.medicationId" class="admin-row" :style="gridStyle">
          <span>
            <span class="admin-row__main">{{ row.drugName }}</span>
            <span class="admin-row__sub">
              {{ row.profileName || `档案#${row.profileId}` }}
              <template v-if="row.ownerUsername"> · {{ row.ownerUsername }}</template>
            </span>
          </span>
          <span>
            <span class="admin-row__main">{{ row.doseDesc || '—' }}</span>
            <span class="admin-row__sub">{{ row.frequencyDesc || '频次未填' }}</span>
          </span>
          <span class="admin-row__mono">
            {{ row.startDate || '未填' }}<br />至 {{ row.endDate || '未填' }}
          </span>
          <span>
            <span class="tag" :class="statusClass(row.medicationStatus)">
              {{ statusLabel(row.medicationStatus) }}
            </span>
          </span>
          <span>
            <template v-if="row.reactionCount">
              <span class="tag" :class="severityClass(row.highestSeverity)">
                {{ severityLabel(row.highestSeverity) }}
              </span>
              <span class="admin-row__sub">
                {{ row.reactionCount }} 条 · {{ formatDateTime(row.latestReactionAt) }}
              </span>
              <span class="admin-row__sub">{{ truncate(row.latestSymptom) }}</span>
            </template>
            <span v-else class="tag tag--off">无反应记录</span>
          </span>
          <span class="admin-row__mono">{{ formatDateTime(row.createdAt) }}</span>
        </div>
      </div>

      <div class="admin-pager">
        <button class="btn btn--ghost btn--sm" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="admin-pager__info">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost btn--sm" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { adminListMedications } from '../../api'
import { formatDateTime } from '../../utils/format'
import { debounce } from '../../utils/debounce'

const gridStyle = {
  gridTemplateColumns: 'minmax(160px, 1.5fr) minmax(110px, 1fr) 150px 80px minmax(160px, 1.3fr) 120px'
}

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const fromDate = ref('')
const toDate = ref('')
const drugName = ref('')
const reactionType = ref('')
const applied = ref({ fromDate: '', toDate: '', drugName: '', reactionType: '' })
const loading = ref(false)
const error = ref('')

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

const SEVERITY_LABEL = { LOW: '轻度', MEDIUM: '中度', HIGH: '重度', UNKNOWN: '程度未填' }
const STATUS_LABEL = { CURRENT: '正在服用', COMPLETED: '已用完', STOPPED: '已停用' }

function severityLabel(code) {
  return SEVERITY_LABEL[code] || '程度未填'
}

function severityClass(code) {
  if (code === 'HIGH') return 'tag--high'
  if (code === 'MEDIUM') return 'tag--mid'
  if (code === 'LOW') return 'tag--safe'
  return 'tag--unknown'
}

function statusLabel(code) {
  return STATUS_LABEL[code] || code || '状态未填'
}

function statusClass(code) {
  if (code === 'CURRENT') return 'tag--ok'
  if (code === 'STOPPED') return 'tag--pending'
  return 'tag--off'
}

function truncate(text, max = 42) {
  if (!text) return '未记录症状描述'
  return text.length > max ? `${text.slice(0, max)}…` : text
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const resp = await adminListMedications({
      fromDate: applied.value.fromDate || undefined,
      toDate: applied.value.toDate || undefined,
      drugName: applied.value.drugName || undefined,
      reactionType: applied.value.reactionType || undefined,
      page: page.value,
      size: pageSize
    })
    rows.value = resp?.items ?? []
    total.value = resp?.total ?? 0
  } catch (e) {
    error.value = e?.response?.data?.message || '用药记录加载失败'
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const debouncedApply = debounce(applyFilter, 300)

watch([fromDate, toDate, drugName, reactionType], ([, , drug], [, , oldDrug]) => {
  if (drug === oldDrug || !drug) {
    debouncedApply.cancel()
    applyFilter()
    return
  }
  debouncedApply()
})

function applyFilter() {
  debouncedApply.cancel()
  if (fromDate.value && toDate.value && fromDate.value > toDate.value) {
    ElMessage.warning('开始日期不能晚于结束日期')
    return
  }
  page.value = 1
  applied.value = {
    fromDate: fromDate.value,
    toDate: toDate.value,
    drugName: drugName.value,
    reactionType: reactionType.value
  }
  load()
}

function reset() {
  fromDate.value = ''
  toDate.value = ''
  drugName.value = ''
  reactionType.value = ''
}

function goPage(target) {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  page.value = target
  load()
}

onMounted(load)
</script>
