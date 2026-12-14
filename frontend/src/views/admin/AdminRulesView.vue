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
        <label class="field__label" for="rule-keyword">成分 / 过敏原 / 依据</label>
        <input id="rule-keyword" v-model.trim="keyword" class="input" type="search" placeholder="输入关键词" />
      </div>
      <div class="admin-toolbar__spacer" />
      <button class="btn btn--ghost btn--sm" type="button" :disabled="loading" @click="reset">重置</button>
      <button class="btn btn--sm" type="button" @click="openCreate">新建规则</button>
    </form>

    <div v-if="loading" class="admin-empty">正在加载规则…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>
    <div v-else-if="!rows.length" class="admin-empty">没有符合条件的规则。</div>

    <template v-else>
      <p class="admin-note">共 {{ total }} 条规则 · 第 {{ page }} / {{ totalPages }} 页</p>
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
          <span class="admin-row__sub">{{ rule.sourceName || '—' }}</span>
          <span>
            <span class="tag" :class="statusTagClass(rule.reviewStatus)">{{ statusLabel(rule.reviewStatus) }}</span>
          </span>
          <span>
            <span class="admin-row__sub">{{ rule.reviewedByName || '—' }}</span>
            <span class="admin-row__sub mono">{{ formatDateTime(rule.reviewedAt) }}</span>
          </span>
          <span class="admin-row__actions">
            <template v-if="rule.reviewStatus === 'PENDING'">
              <button class="btn btn--ghost btn--xs" type="button" :disabled="busyId === rule.relationId"
                      @click="approve(rule)">通过</button>
              <button class="btn btn--danger btn--xs" type="button" :disabled="busyId === rule.relationId"
                      @click="reject(rule)">驳回</button>
            </template>
            <span v-else class="admin-row__sub">已处理</span>
          </span>
        </div>
      </div>

      <div class="admin-pager">
        <button class="btn btn--ghost btn--sm" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="admin-pager__info">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost btn--sm" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>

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
      </div>
      <p class="admin-note">下拉列表最多展示前 50 条基础数据；如需更多，请先在「基础数据」中确认目标记录。</p>
      <p v-if="formError" class="field__error">{{ formError }}</p>
      <template #footer>
        <button class="btn btn--ghost btn--sm" type="button" @click="createOpen = false">取消</button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="saving" @click="submitRule">
          {{ saving ? '提交中…' : '提交为待审核' }}
        </button>
      </template>
    </AdminDialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminDialog from '../../components/AdminDialog.vue'
import {
  adminCreateRule,
  adminListAllergens,
  adminListIngredients,
  adminListRules,
  adminReviewRule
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
const keyword = ref('')
const applied = ref({ reviewStatus: 'PENDING', keyword: '' })
const loading = ref(false)
const error = ref('')
const busyId = ref(null)
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

const createOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const ingredientOptions = ref([])
const allergenOptions = ref([])
const form = reactive({ ingredientId: 0, allergenId: 0, matchType: 'DIRECT', riskLevel: 'HIGH', matchBasis: '' })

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

watch([reviewStatus, keyword], ([, kw], [, oldKw]) => {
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
  applied.value = { reviewStatus: reviewStatus.value, keyword: keyword.value }
  load()
}

function reset() {
  reviewStatus.value = ''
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
    ElMessage.success('规则已提交，等待审核')
    createOpen.value = false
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
  try {
    await ElMessageBox.confirm(
      `通过后该规则将参与用户端筛查：${rule.ingredientName} → ${rule.allergenName}。`,
      '审核通过',
      { confirmButtonText: '通过', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  await review(rule, 'APPROVED', '审核通过')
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

async function review(rule, status, reason) {
  busyId.value = rule.relationId
  try {
    await adminReviewRule(rule.relationId, { reviewStatus: status, changeReason: reason })
    ElMessage.success(status === 'APPROVED' ? '规则已通过' : '规则已驳回')
    await load()
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    busyId.value = null
  }
}

onMounted(load)
</script>
