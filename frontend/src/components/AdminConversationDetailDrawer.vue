<template>
  <el-drawer v-model="visible" :title="detailTitle" :size="drawerSize" append-to-body>
    <div v-if="detailLoading" class="admin-empty">正在加载对话…</div>
    <div v-else-if="detailError" class="admin-empty">{{ detailError }}</div>
    <template v-else>
      <p class="admin-note">
        {{ displayUsername }} ·
        会话 {{ conversation?.conversationId }} · {{ messages.length }} 条消息
      </p>

      <div class="audit-msgs">
        <article
          v-for="msg in messages"
          :key="msg.messageId"
          class="audit-msg"
          :class="{ 'audit-msg--user': msg.role === 'USER' }"
        >
          <p class="audit-msg__cap mono">
            {{ msg.role === 'USER' ? '用户' : 'AI 助手' }} · {{ formatDateTime(msg.createdAt) }}
            <template v-if="msg.role !== 'USER'">
              <span v-if="msg.answerSource" class="tag" :class="sourceClass(msg.answerSource)">
                {{ sourceLabel(msg.answerSource) }}
              </span>
              <span v-if="msg.llmModel" class="audit-msg__model mono">{{ msg.llmProvider }} · {{ msg.llmModel }}</span>
              <span v-if="msg.fallback" class="tag tag--pending">降级</span>
              <span v-if="msg.recordStatus !== 1" class="tag tag--off">已删除</span>
            </template>
          </p>
          <p class="audit-msg__text">{{ msg.content }}</p>

          <div v-if="msg.role !== 'USER' && msg.evidence?.length" class="audit-evidence">
            <p class="audit-evidence__cap mono">检索到的知识 / 证据（{{ msg.evidence.length }}）</p>
            <div v-for="(item, index) in msg.evidence" :key="index" class="audit-evidence__item">
              <span class="tag tag--off">{{ evidenceTypeLabel(item.type) }}</span>
              <span class="audit-evidence__main">
                <b>{{ item.title || '未命名来源' }}</b>
                <small>{{ item.sourceName || '未记录来源' }}</small>
              </span>
              <span class="tag" :class="evidenceStatusClass(item)">{{ evidenceStatusLabel(item) }}</span>
              <a
                v-if="item.url"
                class="audit-evidence__link"
                :href="item.url"
                target="_blank"
                rel="noopener noreferrer"
              >原文</a>
            </div>
          </div>

          <div v-if="msg.role !== 'USER' && msg.toolCalls?.length" class="audit-tools-inline">
            <span
              v-for="(call, index) in msg.toolCalls"
              :key="index"
              class="tag"
              :class="callStatusClass(call.status)"
            >{{ toolLabel(call.toolName) }} · {{ call.status }}</span>
          </div>

          <p v-if="msg.role !== 'USER' && msg.warning" class="audit-msg__warning">{{ msg.warning }}</p>
        </article>
      </div>

      <div class="audit-tools">
        <p class="audit-tools__cap mono">工具调用审计（{{ toolRows.length }}）</p>
        <div v-if="!toolRows.length" class="admin-empty">本会话没有工具调用记录。</div>
        <div v-for="row in toolRows" :key="row.logId" class="audit-tools__row">
          <span class="audit-tools__name">
            <b>{{ toolLabel(row.toolName) }}</b>
            <small class="mono">{{ row.toolName }}</small>
          </span>
          <span class="tag" :class="callStatusClass(row.callStatus)">{{ row.callStatus }}</span>
          <span class="audit-tools__query">{{ toolQuery(row) }}</span>
          <span class="admin-row__mono">{{ row.durationMs }}ms · {{ formatDateTime(row.createdAt) }}</span>
          <span v-if="row.errorMessage" class="audit-tools__error">{{ row.errorMessage }}</span>
        </div>
      </div>
    </template>
  </el-drawer>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { adminListAiMessages, adminListAiToolAudit } from '../api'
import { formatDateTime } from '../utils/format'
import {
  callStatusClass,
  evidenceStatusClass,
  evidenceStatusLabel,
  evidenceTypeLabel,
  sourceClass,
  sourceLabel,
  toolLabel,
  toolQuery
} from '../utils/aiAudit'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  conversation: { type: Object, default: null },
  username: { type: String, default: '' }
})
const emit = defineEmits(['update:modelValue'])

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const detailLoading = ref(false)
const detailError = ref('')
const messages = ref([])
const toolRows = ref([])

const detailTitle = computed(
  () => props.conversation?.title || `会话#${props.conversation?.conversationId || ''}`
)
const displayUsername = computed(
  () => props.username || props.conversation?.username || `用户#${props.conversation?.userId ?? ''}`
)
const drawerSize = computed(() =>
  typeof window !== 'undefined' && window.innerWidth < 720 ? '100%' : '680px'
)

async function loadDetail() {
  const row = props.conversation
  if (!row?.conversationId) return
  detailLoading.value = true
  detailError.value = ''
  messages.value = []
  toolRows.value = []
  try {
    const [msgResp, toolResp] = await Promise.all([
      adminListAiMessages(row.conversationId, { page: 1, size: 200 }),
      adminListAiToolAudit(row.conversationId, { page: 1, size: 50 })
    ])
    messages.value = msgResp?.items ?? []
    toolRows.value = toolResp?.items ?? []
  } catch (e) {
    detailError.value = e?.response?.data?.message || '对话加载失败'
  } finally {
    detailLoading.value = false
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) loadDetail()
  }
)
</script>

<style scoped>
.audit-msgs {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.audit-msg {
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-left: 3px solid var(--safe);
  border-radius: 2px;
  background: var(--card);
}

.audit-msg--user {
  border-left-color: var(--ink-3);
  background: var(--paper-2);
}

.audit-msg__cap {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.06em;
  color: var(--ink-3);
}

.audit-msg__model {
  font-size: calc(9.5px * var(--fs-scale));
}

.audit-msg__text {
  margin-top: 6px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink);
  white-space: pre-wrap;
  word-break: break-word;
}

.audit-msg__warning {
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--line);
  font-size: calc(10.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

.audit-evidence {
  margin-top: 8px;
}

.audit-evidence__cap,
.audit-tools__cap {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.audit-evidence__item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
  padding: 6px 8px;
  border: 1px solid var(--line);
  border-radius: 2px;
}

.audit-evidence__main {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1;
}

.audit-evidence__main b {
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink);
}

.audit-evidence__main small {
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.audit-evidence__link {
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--safe);
  text-decoration: underline;
}

.audit-tools-inline {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.audit-tools {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--line-2);
}

.audit-tools__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 10px;
  margin-top: 8px;
  padding: 6px 8px;
  border: 1px solid var(--line);
  border-radius: 2px;
}

.audit-tools__name {
  display: flex;
  flex-direction: column;
}

.audit-tools__name b {
  font-size: calc(11.5px * var(--fs-scale));
}

.audit-tools__name small {
  font-size: calc(9px * var(--fs-scale));
  color: var(--ink-3);
}

.audit-tools__query {
  flex: 1;
  min-width: 160px;
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-2);
  word-break: break-word;
}

.audit-tools__error {
  width: 100%;
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--red-deep);
}
</style>
