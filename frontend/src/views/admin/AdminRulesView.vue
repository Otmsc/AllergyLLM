<template>
  <div class="page page--wide">
    <p class="admin-eyebrow">Admin / Rules</p>
    <h1 class="admin-title">成分-过敏原 <em>规则审核</em></h1>

    <form class="admin-toolbar" @submit.prevent="applyFilter">
      <div class="field">
        <label class="field__label" for="rule-status">审核状态</label>
        <select id="rule-status" v-model="reviewStatus" class="input">
          <option value="">全部</option>
          <option value="PENDING">待审核</option>
          <option value="APPROVED">已通过</option>
          <option value="REJECTED">已驳回</option>
        </select>
      </div>
      <div class="field">
        <label class="field__label" for="rule-source-status">来源核验状态</label>
        <select id="rule-source-status" v-model="sourceStatus" class="input">
          <option value="">全部</option>
          <option value="VERIFIED">已核验</option>
          <option value="PENDING">待核验</option>
          <option value="REJECTED">已驳回</option>
          <option value="UNVERIFIED">未关联核验</option>
        </select>
      </div>
      <div class="field">
        <label class="field__label" for="rule-keyword">成分 / 过敏原 / 依据</label>
        <input id="rule-keyword" v-model.trim="keyword" class="input" type="search" placeholder="输入关键词" />
      </div>
      <div class="admin-toolbar__spacer" />
      <button class="btn btn--ghost btn--sm" type="button" :disabled="loading" @click="reset">重置</button>
      <button class="btn btn--ghost btn--sm" type="button" :disabled="batchBusy" @click="runBatchPreReview">
        {{ batchBusy ? '提交中…' : '批量 AI 预审' }}
      </button>
      <button class="btn btn--sm" type="button" @click="openCreate">新建规则</button>
    </form>

    <div v-if="loading" class="admin-empty">正在加载规则…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>
    <div v-else-if="!rows.length" class="admin-empty">没有符合条件的规则。</div>

    <template v-else>
      <p class="admin-note">
        共 {{ total }} 条规则 · 第 {{ page }} / {{ totalPages }} 页
        <template v-if="aiPendingCount"> · AI 预审进行中 {{ aiPendingCount }} 条（每 3 秒刷新）</template>
        · 规则须先完成 AI 预审方可人工通过（AI 失败时可带原因强制人工）
      </p>
      <div class="admin-table">
        <div class="admin-row admin-row--head" :style="gridStyle">
          <span>成分 → 过敏原</span>
          <span>匹配方式</span>
          <span>风险</span>
          <span>匹配依据</span>
          <span>来源</span>
          <span>状态</span>
          <span>审核信息</span>
          <span>操作</span>
        </div>
        <div v-for="rule in rows" :key="rule.relationId" class="admin-row" :style="gridStyle">
          <span>
            <span class="admin-row__main">{{ rule.ingredientName || `成分#${rule.ingredientId}` }}</span>
            <span class="admin-row__sub">→ {{ rule.allergenName || `过敏原#${rule.allergenId}` }}</span>
          </span>
          <span class="admin-row__mono">{{ matchTypeLabel(rule.matchType) }}</span>
          <span>
            <span class="tag" :class="riskTagClass(rule.riskLevel)">{{ riskLabel(rule.riskLevel) }}</span>
          </span>
          <span class="admin-row__sub">{{ rule.matchBasis }}</span>
          <span>
            <span class="admin-row__sub">{{ rule.sourceName || '—' }}</span>
            <span v-if="rule.sourceId" class="admin-row__sub">
              {{ sourceVerifiedLabel(rule.sourceVerifiedStatus) }}
            </span>
          </span>
          <span>
            <span class="tag" :class="statusTagClass(rule.reviewStatus)">{{ statusLabel(rule.reviewStatus) }}</span>
            <span class="tag" :class="aiTagClass(rule.aiStatus, rule.aiDecision)" style="margin-top: 4px">
              {{ aiStatusLabel(rule) }}
            </span>
          </span>
          <span>
            <span class="admin-row__sub">{{ rule.reviewedByName || '—' }}</span>
            <span class="admin-row__sub mono">{{ formatDateTime(rule.reviewedAt) }}</span>
          </span>
          <span class="admin-row__actions">
            <template v-if="rule.reviewStatus === 'PENDING'">
              <button class="btn btn--ghost btn--xs" type="button" :disabled="busyId === rule.relationId || aiBlocking(rule)"
                      :title="aiBlocking(rule) ? 'AI 预审尚未完成，暂不能人工通过' : ''"
                      @click="approve(rule)">通过</button>
              <button class="btn btn--danger btn--xs" type="button" :disabled="busyId === rule.relationId"
                      @click="reject(rule)">驳回</button>
            </template>
            <button class="btn btn--ghost btn--xs" type="button" @click="openEvidenceEdit(rule)">证据</button>
            <button class="btn btn--ghost btn--xs" type="button" @click="openAiReport(rule)">AI预审</button>
            <button class="btn btn--ghost btn--xs" type="button" @click="openHistory(rule)">历史</button>
          </span>
        </div>
      </div>

      <div class="admin-pager">
        <button class="btn btn--ghost btn--sm" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="admin-pager__info">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost btn--sm" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>

    <AdminDialog
      v-model="historyOpen"
      :title="`规则历史 · ${historyRule?.ingredientName || ''} → ${historyRule?.allergenName || ''}`"
      eyebrow="Rule Audit Trail"
      width="820px"
    >
      <p class="admin-note">
        审核与回滚全部留痕；回滚只会恢复内容并重置为「待审核」，不会直接恢复为已通过，需重新审核后才会参与用户端筛查。
      </p>
      <div v-if="historyLoading" class="admin-empty">正在读取审核历史…</div>
      <div v-else-if="historyError" class="admin-empty">{{ historyError }}</div>
      <div v-else-if="!historyRows.length" class="admin-empty">暂无审核历史记录。</div>
      <div v-else class="rule-history">
        <article v-for="row in historyRows" :key="row.auditId" class="rule-history__item">
          <header class="rule-history__head">
            <span class="mono">#{{ row.auditId }}</span>
            <span class="tag" :class="operationTagClass(row.operationType)">{{ operationLabel(row.operationType) }}</span>
            <b>{{ row.operatorName || `管理员#${row.operatorUserId}` }}</b>
            <span class="mono admin-row__sub">{{ formatDateTime(row.createdAt) }}</span>
          </header>
          <p v-if="row.changeReason" class="rule-history__reason">{{ row.changeReason }}</p>
          <div v-if="diffItems(row).length" class="rule-history__diff">
            <div v-for="item in diffItems(row)" :key="item.field" class="rule-diff-row">
              <span class="rule-diff-row__field">{{ item.label }}</span>
              <span class="rule-diff-row__old">{{ item.before }}</span>
              <span class="rule-diff-row__arrow">→</span>
              <span class="rule-diff-row__new">{{ item.after }}</span>
            </div>
          </div>
          <p v-else class="admin-row__sub">本次操作未改变规则内容字段。</p>
          <div class="rule-history__ops">
            <button
              v-if="canRestore(row, false)"
              class="btn btn--ghost btn--xs"
              type="button"
              :disabled="historyBusyId === row.auditId"
              @click="revertTo(row, false)"
            >
              恢复为此记录变更后版本
            </button>
            <button
              v-if="canRestore(row, true)"
              class="btn btn--ghost btn--xs"
              type="button"
              :disabled="historyBusyId === row.auditId"
              @click="revertTo(row, true)"
            >
              恢复为变更前版本
            </button>
          </div>
        </article>
      </div>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="historyOpen = false">关闭</button>
      </template>
    </AdminDialog>

    <AdminDialog v-model="createOpen" title="新建成分-过敏原规则" eyebrow="New Rule" width="720px">
      <div class="admin-form-grid">
        <div class="field">
          <label class="field__label" for="rule-ingredient">成分 *</label>
          <select id="rule-ingredient" v-model.number="form.ingredientId" class="input">
            <option :value="0">请选择成分</option>
            <option v-for="item in ingredientOptions" :key="item.ingredientId" :value="item.ingredientId">
              {{ item.standardName }}
            </option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="rule-allergen">过敏原 *</label>
          <select id="rule-allergen" v-model.number="form.allergenId" class="input">
            <option :value="0">请选择过敏原</option>
            <option v-for="item in allergenOptions" :key="item.allergenId" :value="item.allergenId">
              {{ item.standardName }}
            </option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="rule-match">匹配方式</label>
          <select id="rule-match" v-model="form.matchType" class="input">
            <option value="DIRECT">直接匹配</option>
            <option value="CROSS_REACTIVITY">交叉反应</option>
            <option value="RELATED">相关</option>
            <option value="UNCERTAIN">不确定</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="rule-risk">风险级别</label>
          <select id="rule-risk" v-model="form.riskLevel" class="input">
            <option value="HIGH">高</option>
            <option value="MEDIUM">中</option>
            <option value="LOW">低</option>
            <option value="UNKNOWN">未知</option>
          </select>
        </div>
        <div class="field field--full">
          <label class="field__label" for="rule-basis">匹配依据 *</label>
          <textarea id="rule-basis" v-model.trim="form.matchBasis" class="input" rows="3"
                    placeholder="例如：说明书载明与青霉素类存在交叉过敏反应" />
        </div>
        <div class="field">
          <label class="field__label" for="rule-evidence-level">证据等级</label>
          <select id="rule-evidence-level" v-model="form.evidenceLevel" class="input">
            <option value="">未标注</option>
            <option value="A">A · 说明书明确</option>
            <option value="B">B · 权威数据库</option>
            <option value="C">C · 文献/综述</option>
            <option value="D">D · 专家意见</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="rule-evidence-locator">原文定位（章节/页码/URL）</label>
          <input id="rule-evidence-locator" v-model.trim="form.evidenceLocator" class="input" type="text"
                 placeholder="例如：说明书【禁忌】第 2 段 / 药典 2020 版二部 P123" />
        </div>
        <div class="field field--full">
          <label class="field__label" for="rule-evidence-quote">来源原文摘录</label>
          <textarea id="rule-evidence-quote" v-model.trim="form.evidenceQuote" class="input" rows="3"
                    placeholder="粘贴说明书/药典原文片段，便于用户查看证据（最多 1000 字）" />
        </div>
      </div>
      <p class="admin-note">新建规则提交后自动进入 AI 预审；AI 预审完成后方可人工审核通过。下拉列表最多展示前 50 条基础数据。</p>
      <p v-if="formError" class="field__error">{{ formError }}</p>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="createOpen = false">取消</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="saving" @click="submitRule">
          {{ saving ? '提交中…' : '提交并进入 AI 预审' }}
        </button>
      </template>
    </AdminDialog>

    <AdminDialog v-model="evidenceOpen" :title="`规则证据 · ${evRule?.ingredientName || ''} → ${evRule?.allergenName || ''}`"
                 eyebrow="Rule Evidence" width="720px">
      <div class="admin-form-grid">
        <div class="field">
          <label class="field__label" for="ev-level">证据等级</label>
          <select id="ev-level" v-model="evForm.evidenceLevel" class="input">
            <option value="">未标注</option>
            <option value="A">A · 说明书明确</option>
            <option value="B">B · 权威数据库</option>
            <option value="C">C · 文献/综述</option>
            <option value="D">D · 专家意见</option>
          </select>
        </div>
        <div class="field">
          <label class="field__label" for="ev-locator">原文定位（章节/页码/URL）</label>
          <input id="ev-locator" v-model.trim="evForm.evidenceLocator" class="input" type="text" />
        </div>
        <div class="field field--full">
          <label class="field__label" for="ev-quote">来源原文摘录</label>
          <textarea id="ev-quote" v-model.trim="evForm.evidenceQuote" class="input" rows="5"
                    placeholder="粘贴说明书/药典原文片段（最多 1000 字）；保存后会触发 AI 预审重新评估" />
        </div>
      </div>
      <p v-if="evError" class="field__error">{{ evError }}</p>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="evidenceOpen = false">关闭</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="evSaving" @click="saveEvidence">
          {{ evSaving ? '保存中…' : '保存并重新预审' }}
        </button>
      </template>
    </AdminDialog>

    <AdminDialog v-model="aiOpen" :title="`AI 预审报告 · ${aiRule?.ingredientName || ''} → ${aiRule?.allergenName || ''}`"
                 eyebrow="AI Pre-Review" width="760px">
      <div v-if="aiLoading" class="admin-empty">正在读取 AI 预审报告…</div>
      <div v-else-if="aiError" class="admin-empty">{{ aiError }}</div>
      <div v-else-if="!aiReport" class="admin-empty">该规则尚无 AI 预审记录。可点击下方「重新提交预审」。</div>
      <template v-else>
        <p class="admin-note">
          状态：{{ aiStatusText(aiReport.aiStatus) }}
          <template v-if="aiReport.decision"> · 建议：{{ aiDecisionLabel(aiReport.decision) }}</template>
          <template v-if="aiReport.confidence != null"> · 置信度 {{ Number(aiReport.confidence).toFixed(2) }}</template>
          <template v-if="aiReport.updatedAt"> · {{ formatDateTime(aiReport.updatedAt) }}</template>
        </p>
        <p class="ai-report__summary">{{ aiReport.summary || '（无摘要）' }}</p>
        <p v-if="aiReport.errorMessage" class="field__error">{{ aiReport.errorMessage }}</p>
        <p v-if="aiReport.forcedReason" class="admin-note">已由管理员 {{ aiReport.forcedBy }} 带原因强制人工审核：{{ aiReport.forcedReason }}</p>
        <div v-if="aiReport.findings && aiReport.findings.length" class="ai-findings">
          <div v-for="(f, idx) in aiReport.findings" :key="idx" class="ai-finding">
            <span class="tag" :class="gapClass(f.severity)">{{ f.severity || 'LOW' }}</span>
            <div>
              <b>{{ f.code || 'AI 检查项' }}</b>
              <p>{{ f.message }}</p>
              <p v-if="f.suggestion" class="ai-finding__sug">建议：{{ f.suggestion }}</p>
            </div>
          </div>
        </div>
        <p v-else class="admin-row__sub">未发现问题项。</p>
        <p class="admin-note">
          说明：AI 预审仅作参考，不构成医学结论；最终由人工审核决定。AI 未完成前规则不可人工通过；AI 失败时可带原因强制人工审核。
        </p>
      </template>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="aiOpen = false">关闭</button>
        <button class="btn btn--ghost btn--sm" type="button" :disabled="aiRetrying" @click="retryAi">
          {{ aiRetrying ? '提交中…' : '重新提交预审' }}
        </button>
      </template>
    </AdminDialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminDialog from '../../components/AdminDialog.vue'
import {
  adminCreateRule,
  adminListAllergens,
  adminListIngredients,
  adminListRules,
  adminReviewRule,
  adminRevertRule,
  adminRuleHistory,
  adminUpdateRuleEvidence,
  adminGetRulePreReview,
  adminRetryRulePreReview,
  adminBatchRulePreReview
} from '../../api'
import { formatDateTime, MATCH_TYPE_LABEL } from '../../utils/format'
import { debounce } from '../../utils/debounce'

const gridStyle = {
  gridTemplateColumns: 'minmax(170px, 1.5fr) 90px 70px minmax(160px, 1.6fr) 110px 80px 140px 110px'
}

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const reviewStatus = ref('PENDING')
const sourceStatus = ref('')
const keyword = ref('')
const applied = ref({ reviewStatus: 'PENDING', sourceStatus: '', keyword: '' })
const loading = ref(false)
const error = ref('')
const busyId = ref(null)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

const createOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const ingredientOptions = ref([])
const allergenOptions = ref([])
const form = reactive({ ingredientId: 0, allergenId: 0, matchType: 'DIRECT', riskLevel: 'HIGH', matchBasis: '', evidenceLevel: '', evidenceQuote: '', evidenceLocator: '' })

const evidenceOpen = ref(false)
const evRule = ref(null)
const evSaving = ref(false)
const evError = ref('')
const evForm = reactive({ evidenceLevel: '', evidenceQuote: '', evidenceLocator: '' })
const aiOpen = ref(false)
const aiRule = ref(null)
const aiLoading = ref(false)
const aiError = ref('')
const aiReport = ref(null)
const aiRetrying = ref(false)
const batchBusy = ref(false)
let aiPollTimer = null
const aiPendingCount = computed(() => rows.value.filter((r) => ['QUEUED', 'RUNNING'].includes(r.aiStatus)).length)

const historyOpen = ref(false)
const historyRule = ref(null)
const historyRows = ref([])
const historyLoading = ref(false)
const historyError = ref('')
const historyBusyId = ref(null)

const STATUS_LABEL = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
const RISK_LABEL = { HIGH: '高', MEDIUM: '中', LOW: '低', UNKNOWN: '未知' }

function statusLabel(status) {
  return STATUS_LABEL[status] || status
}

function statusTagClass(status) {
  if (status === 'APPROVED') return 'tag--ok'
  if (status === 'REJECTED') return 'tag--rejected'
  return 'tag--pending'
}

function riskLabel(level) {
  return RISK_LABEL[level] || level || '未知'
}

function riskTagClass(level) {
  if (level === 'HIGH') return 'tag--high'
  if (level === 'MEDIUM' || level === 'LOW') return 'tag--mid'
  return 'tag--unknown'
}

function matchTypeLabel(type) {
  return MATCH_TYPE_LABEL[type] || type || '—'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const resp = await adminListRules({
      reviewStatus: applied.value.reviewStatus || undefined,
      sourceStatus: applied.value.sourceStatus || undefined,
      keyword: applied.value.keyword || undefined,
      page: page.value,
      size: pageSize
    })
    rows.value = resp?.items ?? []
    total.value = resp?.total ?? 0
  } catch (e) {
    error.value = e?.response?.data?.message || '规则列表加载失败'
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const debouncedApply = debounce(applyFilter, 300)

watch([reviewStatus, sourceStatus, keyword], ([, , kw], [, , oldKw]) => {
  if (kw === oldKw || !kw) {
    debouncedApply.cancel()
    applyFilter()
    return
  }
  debouncedApply()
})

function applyFilter() {
  debouncedApply.cancel()
  page.value = 1
  applied.value = {
    reviewStatus: reviewStatus.value,
    sourceStatus: sourceStatus.value,
    keyword: keyword.value
  }
  load()
}

function reset() {
  reviewStatus.value = ''
  sourceStatus.value = ''
  keyword.value = ''
}

function goPage(target) {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  page.value = target
  load()
}

async function openCreate() {
  createOpen.value = true
  formError.value = ''
  form.ingredientId = 0
  form.allergenId = 0
  form.matchType = 'DIRECT'
  form.riskLevel = 'HIGH'
  form.matchBasis = ''
  form.evidenceLevel = ''
  form.evidenceQuote = ''
  form.evidenceLocator = ''
  try {
    const [ingredients, allergens] = await Promise.all([
      adminListIngredients({ page: 1, size: 50 }),
      adminListAllergens({ page: 1, size: 50 })
    ])
    ingredientOptions.value = ingredients?.items ?? []
    allergenOptions.value = allergens?.items ?? []
  } catch {
    ingredientOptions.value = []
    allergenOptions.value = []
  }
}

async function submitRule() {
  if (!form.ingredientId || !form.allergenId) {
    formError.value = '请选择成分与过敏原'
    return
  }
  if (!form.matchBasis) {
    formError.value = '匹配依据不能为空'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    await adminCreateRule({ ...form })
    ElMessage.success('规则已提交，进入 AI 预审队列')
    createOpen.value = false
    startAiPolling()
    if (!applied.value.reviewStatus) {
      // watch 检测到审核状态变化后会自动刷新列表
      reviewStatus.value = 'PENDING'
    } else {
      await load()
    }
  } catch (e) {
    formError.value = e?.response?.data?.message || '提交失败'
  } finally {
    saving.value = false
  }
}

async function approve(rule) {
  if (aiBlocking(rule)) {
    ElMessage.warning('AI 预审尚未完成，暂不能人工通过，请等待预审报告生成')
    await load()
    startAiPolling()
    return
  }
  let forceReview = false
  let reason = '审核通过'
  if (rule.aiStatus === 'FAILED') {
    try {
      const result = await ElMessageBox.prompt(
        '该规则 AI 预审失败。如仍要人工通过，请填写原因（将写入知识审计）：',
        'AI 预审失败 · 强制人工审核',
        {
          confirmButtonText: '强制通过',
          cancelButtonText: '取消',
          type: 'warning',
          inputPlaceholder: '例如：已人工核对说明书原文，确认规则无误',
          inputValidator: (value) => (value && value.trim() ? true : '强制人工审核必须填写原因')
        }
      )
      forceReview = true
      reason = result.value.trim()
    } catch { return }
  } else {
    try {
      await ElMessageBox.confirm(
        `通过后该规则将参与用户端筛查：${rule.ingredientName} → ${rule.allergenName}。` +
          (rule.aiDecision && rule.aiDecision !== 'PASS' ? '（AI 预审提示存在需核实项，请确认已人工核查）' : ''),
        '审核通过',
        { confirmButtonText: '通过', cancelButtonText: '取消', type: 'warning' }
      )
    } catch { return }
  }
  await review(rule, 'APPROVED', reason, forceReview)
}

async function reject(rule) {
  let reason
  try {
    const result = await ElMessageBox.prompt(
      `请填写驳回 ${rule.ingredientName} → ${rule.allergenName} 的原因：`,
      '驳回规则',
      {
        confirmButtonText: '驳回',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：依据不足，需补充说明书来源',
        inputValidator: (value) => (value && value.trim() ? true : '驳回原因不能为空')
      }
    )
    reason = result.value
  } catch {
    return
  }
  await review(rule, 'REJECTED', reason)
}

async function review(rule, status, reason, forceReview = false) {
  busyId.value = rule.relationId
  try {
    await adminReviewRule(rule.relationId, { reviewStatus: status, changeReason: reason, forceReview })
    ElMessage.success(status === 'APPROVED' ? '规则已通过' : '规则已驳回')
    await load()
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    busyId.value = null
  }
}

const AI_STATUS_LABEL = {
  QUEUED: 'AI 预审排队中',
  RUNNING: 'AI 预审中',
  DONE: 'AI 预审完成',
  FAILED: 'AI 预审失败'
}
const AI_DECISION_LABEL = { PASS: '通过', FLAG: '存疑待核实', REJECT: '建议驳回' }

function aiStatusText(status) {
  return AI_STATUS_LABEL[status] || '未预审'
}
function aiDecisionLabel(decision) {
  return AI_DECISION_LABEL[decision] || decision || ''
}
function aiStatusLabel(rule) {
  if (!rule.aiStatus) return '未预审'
  const base = aiStatusText(rule.aiStatus)
  if (rule.aiStatus === 'DONE' && rule.aiDecision) return `${base} · ${aiDecisionLabel(rule.aiDecision)}`
  return base
}
function aiTagClass(status, decision) {
  if (status === 'DONE') {
    if (decision === 'PASS') return 'tag--ok'
    if (decision === 'REJECT') return 'tag--rejected'
    return 'tag--pending'
  }
  if (status === 'FAILED') return 'tag--rejected'
  return 'tag--off'
}
function aiBlocking(rule) {
  return rule.aiStatus !== 'DONE' && rule.aiStatus !== 'FAILED'
}

async function runBatchPreReview() {
  try {
    await ElMessageBox.confirm(
      '将把所有存量规则提交 AI 预审（只生成报告、标记存疑项，不会自动修改规则审核状态），确认继续？',
      '批量 AI 预审',
      { confirmButtonText: '开始预审', cancelButtonText: '取消', type: 'warning' }
    )
  } catch { return }
  batchBusy.value = true
  try {
    const resp = await adminBatchRulePreReview()
    ElMessage.success(`已提交 ${resp?.queued ?? 0} 条规则进入 AI 预审队列`)
    await load()
    startAiPolling()
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || '批量提交失败')
  } finally {
    batchBusy.value = false
  }
}

function openEvidenceEdit(rule) {
  evRule.value = rule
  evForm.evidenceLevel = rule.evidenceLevel || ''
  evForm.evidenceQuote = rule.evidenceQuote || ''
  evForm.evidenceLocator = rule.evidenceLocator || ''
  evError.value = ''
  evidenceOpen.value = true
}

async function saveEvidence() {
  evSaving.value = true
  evError.value = ''
  try {
    await adminUpdateRuleEvidence(evRule.value.relationId, {
      evidenceLevel: evForm.evidenceLevel || null,
      evidenceQuote: evForm.evidenceQuote || null,
      evidenceLocator: evForm.evidenceLocator || null
    })
    ElMessage.success('证据已保存，AI 预审将重新评估')
    evidenceOpen.value = false
    await load()
    startAiPolling()
  } catch (e) {
    evError.value = e?.response?.data?.message || '保存失败'
  } finally {
    evSaving.value = false
  }
}

async function openAiReport(rule) {
  aiRule.value = rule
  aiReport.value = null
  aiError.value = ''
  aiOpen.value = true
  aiLoading.value = true
  try {
    aiReport.value = await adminGetRulePreReview(rule.relationId)
  } catch (e) {
    aiError.value = e?.response?.data?.message || '读取 AI 预审报告失败'
  } finally {
    aiLoading.value = false
  }
}

async function retryAi() {
  if (!aiRule.value) return
  aiRetrying.value = true
  try {
    await adminRetryRulePreReview(aiRule.value.relationId)
    ElMessage.success('已重新提交 AI 预审，请稍后刷新')
    aiReport.value = await adminGetRulePreReview(aiRule.value.relationId)
    await load()
    startAiPolling()
  } catch (e) {
    ElMessage.error(e?.response?.data?.message || '重新提交失败')
  } finally {
    aiRetrying.value = false
  }
}

function gapClass(severity) {
  if (severity === 'HIGH') return 'tag--high'
  if (severity === 'MEDIUM') return 'tag--pending'
  return 'tag--off'
}

function startAiPolling() {
  stopAiPolling()
  aiPollTimer = setInterval(async () => {
    if (!aiPendingCount.value) { stopAiPolling(); return }
    if (!loading.value) await load()
    if (!aiPendingCount.value) stopAiPolling()
  }, 3000)
}
function stopAiPolling() {
  if (aiPollTimer) { clearInterval(aiPollTimer); aiPollTimer = null }
}

const SOURCE_VERIFIED_LABEL = {
  VERIFIED: '来源已核验',
  PENDING: '来源待核验',
  REJECTED: '来源已驳回',
  UNVERIFIED: '来源未关联核验'
}
const OPERATION_LABEL = {
  INSERT: '新建',
  UPDATE: '编辑',
  REVIEW: '审核',
  REVERT: '回滚',
  DELETE: '删除'
}
const FIELD_LABEL = {
  matchType: '匹配方式',
  riskLevel: '风险级别',
  matchBasis: '匹配依据',
  sourceId: '来源 ID',
  reviewStatus: '审核状态',
  ingredientId: '成分 ID',
  allergenId: '过敏原 ID'
}

function sourceVerifiedLabel(status) {
  return SOURCE_VERIFIED_LABEL[status] || status || '—'
}

function operationLabel(type) {
  return OPERATION_LABEL[type] || type || '—'
}

function operationTagClass(type) {
  if (type === 'REVIEW') return 'tag--ok'
  if (type === 'REVERT') return 'tag--mid'
  if (type === 'DELETE') return 'tag--rejected'
  return 'tag--pending'
}

function parseSnapshot(text) {
  if (!text) return null
  try {
    const parsed = JSON.parse(text)
    return parsed && typeof parsed === 'object' ? parsed : null
  } catch {
    return null
  }
}

function contentOf(obj) {
  if (!obj) return null
  return {
    matchType: obj.matchType ?? null,
    riskLevel: obj.riskLevel ?? null,
    matchBasis: obj.matchBasis ?? null,
    sourceId: obj.sourceId ?? null
  }
}

function valueText(field, value) {
  if (value === null || value === undefined || value === '') return '（空）'
  if (field === 'matchType') return matchTypeLabel(String(value))
  if (field === 'riskLevel') return riskLabel(String(value))
  if (field === 'reviewStatus') return statusLabel(String(value))
  return String(value)
}

function diffItems(row) {
  const before = parseSnapshot(row.beforeData)
  const after = parseSnapshot(row.afterData)
  if (!before && !after) return []
  const items = []
  for (const field of ['matchType', 'riskLevel', 'matchBasis', 'sourceId', 'reviewStatus']) {
    const b = before?.[field] ?? null
    const a = after?.[field] ?? null
    if (b !== a) {
      items.push({
        field,
        label: FIELD_LABEL[field] || field,
        before: valueText(field, b),
        after: valueText(field, a)
      })
    }
  }
  return items
}

function canRestore(row, useBefore) {
  if (!historyRule.value) return false
  const snapshot = parseSnapshot(useBefore ? row.beforeData : row.afterData)
  const content = contentOf(snapshot)
  if (!content) return false
  const rule = historyRule.value
  return (
    content.matchType !== rule.matchType ||
    content.riskLevel !== rule.riskLevel ||
    content.matchBasis !== rule.matchBasis ||
    content.sourceId !== rule.sourceId
  )
}

async function loadHistory() {
  if (!historyRule.value) return
  historyLoading.value = true
  historyError.value = ''
  try {
    historyRows.value = (await adminRuleHistory(historyRule.value.relationId)) || []
  } catch (e) {
    historyError.value = e?.response?.data?.message || '审核历史加载失败'
    historyRows.value = []
  } finally {
    historyLoading.value = false
  }
}

async function openHistory(rule) {
  historyRule.value = rule
  historyRows.value = []
  historyOpen.value = true
  await loadHistory()
}

async function revertTo(row, useBefore) {
  try {
    await ElMessageBox.confirm(
      `将把规则内容恢复为审计记录 #${row.auditId} 的${useBefore ? '变更前' : '变更后'}版本，` +
        '并重置为「待审核」；需重新审核通过后才会进入用户端筛查。确认继续？',
      '回滚规则版本',
      { type: 'warning', confirmButtonText: '回滚', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  historyBusyId.value = row.auditId
  try {
    await adminRevertRule(historyRule.value.relationId, {
      auditId: row.auditId,
      useBefore,
      changeReason: '管理端规则历史回滚'
    })
    ElMessage.success('已回滚并重置为待审核，请重新审核')
    if (applied.value.reviewStatus && applied.value.reviewStatus !== 'PENDING') {
      reviewStatus.value = 'PENDING'
    } else {
      await load()
    }
    await loadHistory()
  } catch {
    /* 错误提示由请求拦截器统一处理 */
  } finally {
    historyBusyId.value = null
  }
}

onMounted(load)

onBeforeUnmount(() => stopAiPolling())
</script>

<style scoped>
.rule-history {
  display: grid;
  gap: 10px;
  max-height: 52vh;
  overflow-y: auto;
}
.rule-history__item {
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--paper);
}
.rule-history__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: calc(12.5px * var(--fs-scale));
}
.rule-history__reason {
  margin: 6px 0 0;
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink-2);
}
.rule-history__diff {
  display: grid;
  gap: 4px;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--line);
}
.rule-diff-row {
  display: grid;
  grid-template-columns: 82px minmax(0, 1fr) 18px minmax(0, 1fr);
  gap: 6px;
  align-items: baseline;
  font-size: calc(12px * var(--fs-scale));
}
.rule-diff-row__field {
  color: var(--ink-3);
}
.rule-diff-row__old {
  color: var(--ink-3);
  text-decoration: line-through;
  overflow-wrap: anywhere;
}
.rule-diff-row__new {
  color: var(--ink);
  font-weight: 600;
  overflow-wrap: anywhere;
}
.rule-diff-row__arrow {
  color: var(--ink-3);
  text-align: center;
}
.rule-history__ops {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}

.ai-report__summary {
  margin: 8px 0 12px;
  padding: 10px 12px;
  border-left: 3px solid var(--red);
  background: var(--paper-2);
  font-size: calc(13px * var(--fs-scale));
  line-height: 1.7;
}
.ai-findings {
  display: grid;
  gap: 10px;
  margin-top: 10px;
}
.ai-finding {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  background: var(--paper);
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.6;
}
.ai-finding p {
  margin: 2px 0 0;
}
.ai-finding__sug {
  color: var(--ink-3);
}

</style>
