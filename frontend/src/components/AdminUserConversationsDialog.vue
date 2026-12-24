<template>
  <el-dialog
    v-model="visible"
    :title="dialogTitle"
    width="min(960px, 94vw)"
    append-to-body
  >
    <p class="admin-note">
      {{ userLabel }} · 共 {{ total }} 个会话 · 第 {{ page }} / {{ totalPages }} 页
    </p>

    <div v-if="loading" class="admin-empty">正在加载 AI 对话…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>
    <div v-else-if="!rows.length" class="admin-empty">该用户暂无 AI 对话记录。</div>
    <template v-else>
      <div class="admin-table">
        <div class="admin-row admin-row--head" :style="gridStyle">
          <span>会话标题</span>
          <span>消息数</span>
          <span>状态</span>
          <span>创建时间</span>
          <span>最近更新</span>
          <span>操作</span>
        </div>
        <div v-for="row in rows" :key="row.conversationId" class="admin-row" :style="gridStyle">
          <span>
            <span class="admin-row__main">{{ row.title || `会话#${row.conversationId}` }}</span>
            <span class="admin-row__sub mono">ID {{ row.conversationId }}</span>
          </span>
          <span class="admin-row__mono">{{ row.messageCount ?? 0 }}</span>
          <span>
            <span class="tag" :class="row.recordStatus === 1 ? 'tag--ok' : 'tag--off'">
              {{ row.recordStatus === 1 ? '进行中' : '已结束' }}
            </span>
          </span>
          <span class="admin-row__mono">{{ formatDateTime(row.createdAt) }}</span>
          <span class="admin-row__mono">{{ formatDateTime(row.updatedAt) }}</span>
          <span>
            <button class="btn btn--ghost btn--xs" type="button" @click="openDetail(row)">查看消息</button>
          </span>
        </div>
      </div>

      <div class="admin-pager">
        <button class="btn btn--ghost btn--sm" type="button" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="admin-pager__info">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost btn--sm" type="button" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>

    <AdminConversationDetailDrawer
      v-model="detailOpen"
      :conversation="activeRow"
      :username="user?.username || ''"
    />
  </el-dialog>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { adminListAiConversations } from '../api'
import { formatDateTime } from '../utils/format'
import AdminConversationDetailDrawer from './AdminConversationDetailDrawer.vue'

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
  gridTemplateColumns: 'minmax(150px, 1.9fr) 60px 74px 122px 122px 86px'
}

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const loading = ref(false)
const error = ref('')
const detailOpen = ref(false)
const activeRow = ref(null)
let requestSeq = 0

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const userLabel = computed(() =>
  props.user?.username ? `${props.user.username}（#${props.user.userId}）` : `用户#${props.user?.userId ?? ''}`
)
const dialogTitle = computed(() =>
  props.user ? `AI 对话历史 · ${props.user.username || `用户#${props.user.userId}`}` : 'AI 对话历史'
)

async function load(reset = false) {
  if (!props.user) return
  if (reset) page.value = 1
  const seq = ++requestSeq
  loading.value = true
  error.value = ''
  try {
    const resp = await adminListAiConversations({
      userId: props.user.userId,
      page: page.value,
      size: pageSize
    })
    if (seq !== requestSeq) return
    rows.value = resp?.items ?? []
    total.value = resp?.total ?? 0
  } catch (e) {
    if (seq !== requestSeq) return
    error.value = e?.response?.data?.message || 'AI 对话加载失败'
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

function openDetail(row) {
  activeRow.value = row
  detailOpen.value = true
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
