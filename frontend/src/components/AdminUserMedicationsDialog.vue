<template>
  <el-dialog
    v-model="visible"
    :title="dialogTitle"
    width="min(920px, 94vw)"
    append-to-body
  >
    <p class="admin-note">
      {{ userLabel }} · 共 {{ total }} 条 · 第 {{ page }} / {{ totalPages }} 页
    </p>

    <div v-if="loading" class="admin-empty">正在加载用药记录…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>
    <div v-else-if="!rows.length" class="admin-empty">该用户暂无用药记录。</div>
    <template v-else>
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
            <span class="admin-row__sub">{{ row.profileName || `档案#${row.profileId}` }}</span>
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
        <button class="btn btn--ghost btn--sm" type="button" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="admin-pager__info">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost btn--sm" type="button" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { adminListMedications } from '../api'
import { formatDateTime } from '../utils/format'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  user: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue'])

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const gridStyle = {
  gridTemplateColumns: 'minmax(125px, 1.4fr) minmax(92px, 1fr) 112px 70px minmax(125px, 1.3fr) 104px'
}

const SEVERITY_LABEL = { LOW: '轻度', MEDIUM: '中度', HIGH: '重度', UNKNOWN: '程度未填' }
const STATUS_LABEL = { CURRENT: '正在服用', COMPLETED: '已用完', STOPPED: '已停用' }

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const loading = ref(false)
const error = ref('')
let requestSeq = 0

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const userLabel = computed(() =>
  props.user?.username ? `${props.user.username}（#${props.user.userId}）` : `用户#${props.user?.userId ?? ''}`
)
const dialogTitle = computed(() =>
  props.user ? `用药记录 · ${props.user.username || `用户#${props.user.userId}`}` : '用药记录'
)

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

async function load(reset = false) {
  if (!props.user) return
  if (reset) page.value = 1
  const seq = ++requestSeq
  loading.value = true
  error.value = ''
  try {
    const resp = await adminListMedications({
      userId: props.user.userId,
      page: page.value,
      size: pageSize
    })
    if (seq !== requestSeq) return
    rows.value = resp?.items ?? []
    total.value = resp?.total ?? 0
  } catch (e) {
    if (seq !== requestSeq) return
    error.value = e?.response?.data?.message || '用药记录加载失败'
    rows.value = []
    total.value = 0
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function goPage(target) {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  page.value = target
  load()
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) load(true)
  },
  { immediate: true }
)

watch(
  () => props.user?.userId,
  () => {
    if (props.modelValue) load(true)
  }
)
</script>
