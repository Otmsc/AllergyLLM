<template>
  <div class="page page--wide">
    <p class="admin-eyebrow">Admin / AI Audit</p>
    <h1 class="admin-title">用户 <em>对话审计</em></h1>

    <form class="admin-toolbar" @submit.prevent="applyFilter">
      <div class="field">
        <label class="field__label" for="audit-username">用户名</label>
        <input
          id="audit-username"
          v-model.trim="username"
          class="input"
          type="search"
          placeholder="按用户名模糊过滤"
        />
      </div>
      <div class="admin-toolbar__spacer" />
      <button class="btn btn--ghost btn--sm" type="button" :disabled="loading" @click="reset">重置</button>
      <button class="btn btn--ghost btn--sm" type="button" :disabled="cleaning" @click="cleanup">
        {{ cleaning ? '清理中…' : '清理过期数据' }}
      </button>
    </form>

    <p v-if="policy" class="admin-note">
      审计数据保留 {{ policy.retentionDays }} 天 ·
      自动清理{{ policy.cleanupEnabled ? '已开启' : '已关闭' }}
    </p>

    <section class="ai-stats" aria-label="AI 质量统计">
      <div class="ai-stats__head">
        <span class="ai-stats__cap mono">AI 质量统计</span>
        <select
          v-model.number="statsDays"
          class="input ai-stats__days"
          data-test="stats-days"
          aria-label="统计窗口"
          @change="loadStats"
        >
          <option :value="7">近 7 天</option>
          <option :value="30">近 30 天</option>
          <option :value="90">近 90 天</option>
        </select>
      </div>
      <div v-if="statsLoading" class="admin-note">统计加载中…</div>
      <template v-else-if="stats">
        <div class="ai-stats__grid">
          <div class="ai-stats__item">
            <span class="ai-stats__value">{{ percent(stats.tools.successRate) }}</span>
            <span class="ai-stats__label">工具成功率（{{ stats.tools.success }}/{{ stats.tools.success + stats.tools.failed }}，拒绝 {{ stats.tools.denied }}）</span>
          </div>
          <div class="ai-stats__item">
            <span class="ai-stats__value">{{ percent(stats.completion.completionRate) }}</span>
            <span class="ai-stats__label">任务完成率（{{ stats.completion.completed }}/{{ stats.completion.conversations }} 会话）</span>
          </div>
          <div class="ai-stats__item">
            <span class="ai-stats__value">{{ stats.llm.calls }}</span>
            <span class="ai-stats__label">LLM 调用 · {{ stats.llm.totalTokens }} tokens</span>
          </div>
          <div class="ai-stats__item">
            <span class="ai-stats__value">{{ stats.llm.p95ElapsedMs != null ? `${stats.llm.p95ElapsedMs}ms` : '—' }}</span>
            <span class="ai-stats__label">响应 P95（P50 {{ stats.llm.p50ElapsedMs != null ? `${stats.llm.p50ElapsedMs}ms` : '—' }}）</span>
          </div>
          <div class="ai-stats__item">
            <span class="ai-stats__value">{{ stats.llm.p95FirstTokenMs != null ? `${stats.llm.p95FirstTokenMs}ms` : '—' }}</span>
            <span class="ai-stats__label">流式首 token P95</span>
          </div>
          <div class="ai-stats__item">
            <span class="ai-stats__value">¥{{ stats.llm.estimatedCostYuan }}</span>
            <span class="ai-stats__label">成本估算（按配置单价，非实扣）</span>
          </div>
        </div>
        <div v-if="stats.tools.perTool?.length" class="ai-stats__tools">
          <span v-for="item in stats.tools.perTool" :key="item.toolName" class="ai-stats__tool mono">
            {{ toolLabel(item.toolName) }} {{ item.success }}/{{ item.total }} · {{ Math.round(item.avgDurationMs) }}ms
          </span>
        </div>
      </template>
    </section>

    <div v-if="loading" class="admin-empty">正在加载会话…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>
    <div v-else-if="!rows.length" class="admin-empty">没有符合条件的 AI 会话。</div>

    <template v-else>
      <p class="admin-note">共 {{ total }} 个会话 · 第 {{ page }} / {{ totalPages }} 页</p>
      <div class="admin-table">
        <div class="admin-row admin-row--head" :style="gridStyle">
          <span>会话标题</span>
          <span>用户</span>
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
          <span>
            <span class="admin-row__main">{{ row.username || `用户#${row.userId}` }}</span>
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
            <button class="btn btn--ghost btn--sm" type="button" @click="openDetail(row)">查看</button>
          </span>
        </div>
      </div>

      <div class="admin-pager">
        <button class="btn btn--ghost btn--sm" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="admin-pager__info">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost btn--sm" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>

    <!-- ============================== 对话详情抽屉 ============================== -->
    <el-drawer v-model="detailOpen" :title="detailTitle" :size="drawerSize" append-to-body>
      <div v-if="detailLoading" class="admin-empty">正在加载对话…</div>
      <div v-else-if="detailError" class="admin-empty">{{ detailError }}</div>
      <template v-else>
        <p class="admin-note">
          {{ activeRow?.username || `用户#${activeRow?.userId}` }} ·
          会话 {{ activeRow?.conversationId }} · {{ messages.length }} 条消息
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
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminCleanupAiAudit,
  adminGetAiAuditPolicy,
  adminGetAiStats,
  adminListAiConversations,
  adminListAiMessages,
  adminListAiToolAudit
} from '../../api'
import { formatDateTime } from '../../utils/format'
import { debounce } from '../../utils/debounce'

const gridStyle = {
  gridTemplateColumns: 'minmax(200px, 2fr) 120px 70px 80px 150px 150px 80px'
}

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const username = ref('')
const appliedUsername = ref('')
const loading = ref(false)
const error = ref('')
const policy = ref(null)
const cleaning = ref(false)
const stats = ref(null)
const statsLoading = ref(false)
const statsDays = ref(7)

const detailOpen = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const activeRow = ref(null)
const messages = ref([])
const toolRows = ref([])

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const detailTitle = computed(() => activeRow.value?.title || `会话#${activeRow.value?.conversationId || ''}`)
const drawerSize = computed(() =>
  typeof window !== 'undefined' && window.innerWidth < 720 ? '100%' : '680px'
)

const SOURCE_LABELS = {
  RULE_ENGINE: '规则引擎',
  KNOWLEDGE_BASE: '知识库',
  LLM_GENERAL: '模型通用知识',
  EXTERNAL_AUGMENTED: '外部增强',
  LOCAL_TEMPLATE: '本地模板'
}
const TOOL_LABELS = {
  DRUG_LOOKUP: '药品查询',
  INGREDIENT_LOOKUP: '成分查询',
  PROFILE_ALLERGY: '个人过敏档案',
  RISK_SCREENING: '风险筛查',
  KNOWLEDGE_SEARCH: '知识库检索',
  MEDICATION_DRAFT: '用药记录草稿',
  REACTION_DRAFT: '反应记录草稿',
  WEB_SEARCH: '外部网页检索'
}

function sourceLabel(code) {
  return SOURCE_LABELS[code] || code || '未知来源'
}

function sourceClass(code) {
  if (code === 'RULE_ENGINE' || code === 'KNOWLEDGE_BASE') return 'tag--safe'
  if (code === 'LLM_GENERAL' || code === 'EXTERNAL_AUGMENTED') return 'tag--pending'
  return 'tag--off'
}

function toolLabel(name) {
  return TOOL_LABELS[name] || name
}

function callStatusClass(status) {
  if (status === 'SUCCESS') return 'tag--ok'
  if (status === 'FAILED') return 'tag--high'
  return 'tag--pending'
}

function evidenceTypeLabel(type) {
  if (type === 'RULE') return '规则'
  if (type === 'EXTERNAL') return '外部'
  return '文档'
}

function evidenceStatusLabel(item) {
  if (item.formal) return '已审核'
  if (item.reviewStatus === 'UNVERIFIED') return '未审核'
  return item.reviewStatus || '待审核'
}

function evidenceStatusClass(item) {
  if (item.formal) return 'tag--safe'
  if (item.reviewStatus === 'UNVERIFIED') return 'tag--mid'
  return 'tag--pending'
}

function toolQuery(row) {
  try {
    const params = JSON.parse(row.toolParamsJson || '{}')
    const parts = []
    if (params.query) parts.push(`检索词：${params.query}`)
    if (params.question) parts.push(`检索词：${params.question}`)
    if (params.keyword) parts.push(`关键词：${params.keyword}`)
    if (params.drugName) parts.push(`药品：${params.drugName}`)
    if (params.provider) parts.push(`来源：${params.provider}`)
    if (params.resultCount != null) parts.push(`结果 ${params.resultCount} 条`)
    return parts.length ? parts.join(' · ') : row.toolParamsJson || '无参数'
  } catch {
    return row.toolParamsJson || '无参数'
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const resp = await adminListAiConversations({
      username: appliedUsername.value || undefined,
      page: page.value,
      size: pageSize
    })
    rows.value = resp?.items ?? []
    total.value = resp?.total ?? 0
  } catch (e) {
    error.value = e?.response?.data?.message || '会话加载失败'
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function loadPolicy() {
  try {
    policy.value = await adminGetAiAuditPolicy()
  } catch {
    policy.value = null
  }
}

function percent(value) {
  return `${((value ?? 0) * 100).toFixed(1)}%`
}

async function loadStats() {
  statsLoading.value = true
  try {
    stats.value = await adminGetAiStats(statsDays.value)
  } catch {
    stats.value = null
  } finally {
    statsLoading.value = false
  }
}

const debouncedApply = debounce(applyFilter, 300)

watch(username, (value) => {
  if (!value) {
    debouncedApply.cancel()
    applyFilter()
    return
  }
  debouncedApply()
})

function applyFilter() {
  debouncedApply.cancel()
  page.value = 1
  appliedUsername.value = username.value
  load()
}

function reset() {
  username.value = ''
}

function goPage(target) {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  page.value = target
  load()
}

async function openDetail(row) {
  activeRow.value = row
  detailOpen.value = true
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

async function cleanup() {
  const days = policy.value?.retentionDays ?? 90
  try {
    await ElMessageBox.confirm(
      `将永久删除超过 ${days} 天的会话、消息与工具调用日志，近期数据不受影响。是否继续？`,
      '清理过期审计数据',
      { type: 'warning', confirmButtonText: '清理', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  cleaning.value = true
  try {
    const result = await adminCleanupAiAudit()
    ElMessage.success(
      `清理完成：会话 ${result?.conversations ?? 0} 条、消息 ${result?.messages ?? 0} 条、工具日志 ${result?.toolLogs ?? 0} 条`
    )
    load()
  } catch {
    /* 错误提示由 http 拦截器统一处理 */
  } finally {
    cleaning.value = false
  }
}

onMounted(() => {
  load()
  loadPolicy()
  loadStats()
})
</script>

<style scoped>
.ai-stats {
  margin: 14px 0;
  padding: 12px 0;
  border-top: 1px solid var(--line-2);
  border-bottom: 1px solid var(--line-2);
}

.ai-stats__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.ai-stats__cap {
  font-size: 9.5px;
  letter-spacing: 0.08em;
  color: var(--ink-3);
}

.ai-stats__days {
  width: 110px;
  padding: 4px 8px;
  font-size: 11.5px;
}

.ai-stats__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px 16px;
  margin-top: 10px;
}

.ai-stats__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.ai-stats__value {
  font-size: 17px;
  font-weight: 600;
  color: var(--ink);
}

.ai-stats__label {
  font-size: 10px;
  line-height: 1.5;
  color: var(--ink-3);
  word-break: break-word;
}

.ai-stats__tools {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin-top: 10px;
}

.ai-stats__tool {
  font-size: 10px;
  color: var(--ink-2);
}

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
  font-size: 9.5px;
  letter-spacing: 0.06em;
  color: var(--ink-3);
}

.audit-msg__model {
  font-size: 9.5px;
}

.audit-msg__text {
  margin-top: 6px;
  font-size: 12.5px;
  line-height: 1.75;
  color: var(--ink);
  white-space: pre-wrap;
  word-break: break-word;
}

.audit-msg__warning {
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--line);
  font-size: 10.5px;
  line-height: 1.7;
  color: var(--ink-3);
}

.audit-evidence {
  margin-top: 8px;
}

.audit-evidence__cap,
.audit-tools__cap {
  font-size: 9.5px;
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
  font-size: 11.5px;
  color: var(--ink);
}

.audit-evidence__main small {
  font-size: 10px;
  color: var(--ink-3);
}

.audit-evidence__link {
  font-size: 10.5px;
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
  font-size: 11.5px;
}

.audit-tools__name small {
  font-size: 9px;
  color: var(--ink-3);
}

.audit-tools__query {
  flex: 1;
  min-width: 160px;
  font-size: 11px;
  color: var(--ink-2);
  word-break: break-word;
}

.audit-tools__error {
  width: 100%;
  font-size: 10.5px;
  color: var(--red-deep);
}
</style>
