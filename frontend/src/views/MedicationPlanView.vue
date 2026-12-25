<template>
  <div class="plan-page" :class="{ page: !embedded, 'is-embedded': embedded }">

    <header class="page-head">
      <div class="page-head__titles">
        <h1>把每天的用药，排成一张能打勾的清单</h1>
      </div>
      <div class="page-head__actions">
        <router-link class="btn btn--ghost btn--sm" to="/follow-up">复诊摘要 →</router-link>
        <button
          class="btn btn--ghost btn--sm"
          type="button"
          :disabled="!profileId || exporting"
          @click="exportReminders"
        >
          {{ exporting ? '导出中…' : '导出日历提醒 (.ics)' }}
        </button>
        <button
          class="btn btn--primary btn--sm"
          type="button"
          :disabled="!profileId || !canEdit"
          @click="openCreate"
        >
          ＋ 新增用药计划
        </button>
      </div>
    </header>

    <!-- DEC-105：网站端用药提醒采用系统通知，首次进入提示授权；被拒绝时提示会降级为页内提醒 -->
    <div v-if="profileId && notifyPerm !== 'granted' && notifyPerm !== 'unsupported'" class="remind-banner">
      <p>
        <b>开启用药提醒</b>
        <span v-if="notifyPerm === 'denied'">系统通知已被浏览器拒绝，当前只在页面内提醒；可在地址栏站点设置中重新允许。</span>
        <span v-else>到点会用系统通知提醒你服药（页面打开时有效；关闭 App 后请用安卓端本地通知或导出日历）。</span>
      </p>
      <button class="btn btn--primary btn--sm" type="button" @click="enableNotifications">
        开启系统通知
      </button>
    </div>

    <div v-if="profilesLoading" class="sheet">
      <div class="skeleton">
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
      </div>
    </div>

    <div v-else-if="!profileId" class="state">
      <h2 class="state__title">还没有可用的过敏档案</h2>
      <p class="state__text">先建立一份健康档案，再为它安排用药计划与打卡提醒。</p>
      <div class="state__actions">
        <router-link class="btn btn--primary" to="/profile">去建立档案</router-link>
      </div>
    </div>

    <template v-else>
      <div class="plan-toolbar">
        <div class="plan-date">
          <button class="btn btn--ghost btn--sm" type="button" @click="shiftDay(-1)">← 前一天</button>
          <input
            class="input plan-date__input"
            type="date"
            :value="selectedDate"
            aria-label="选择日期"
            @change="onDateChange"
          />
          <button class="btn btn--ghost btn--sm" type="button" @click="shiftDay(1)">后一天 →</button>
          <button
            class="btn btn--ghost btn--sm"
            type="button"
            :disabled="selectedDate === todayStr"
            @click="goToday"
          >
            回到今天
          </button>
          <span class="tag" :class="selectedDate === todayStr ? 'tag--mid' : 'tag--unknown'">
            {{ selectedDate === todayStr ? '今天' : selectedDate }}
          </span>
        </div>
        <span v-if="!canEdit" class="tiny">当前档案为只读共享，无法打卡或修改计划。</span>
      </div>

      <div class="plan-stats" aria-label="当日用药统计">
        <div class="plan-stat">
          <span class="num">{{ today.totalSlots }}</span>
          <small>应服时间点</small>
        </div>
        <div class="plan-stat">
          <span class="num">{{ today.takenSlots }}</span>
          <small>已服用</small>
        </div>
        <div class="plan-stat">
          <span class="num">{{ today.skippedSlots }}</span>
          <small>已跳过</small>
        </div>
        <div class="plan-stat">
          <span class="num">{{ today.missedSlots }}</span>
          <small>未打卡</small>
        </div>
        <div class="plan-stat">
          <span class="num">{{ today.pendingSlots }}</span>
          <small>待服用</small>
        </div>
      </div>

      <section class="ledger ledger--block">
        <div class="block-head">
          <h2 class="block-title">{{ selectedDate }} 用药待办</h2>
          <span class="block-count mono">{{ today.plans.length }} 个计划</span>
        </div>
        <p v-if="todayLoading" class="tiny block-loading">正在读取当日计划…</p>
        <div v-else-if="!today.plans.length" class="block-empty">
          这一天没有进行中的用药计划。可以新增一条计划，或切换到其他日期查看。
        </div>
        <div v-else class="plan-cards">
          <article v-for="item in today.plans" :key="item.plan.planId" class="plan-card">
            <header class="plan-card__head">
              <div>
                <h3>{{ item.plan.drugName }}</h3>
                <p class="tiny">
                  <template v-if="item.plan.doseDesc">{{ item.plan.doseDesc }} · </template>
                  <template v-if="item.plan.frequencyDesc">{{ item.plan.frequencyDesc }} · </template>
                  {{ item.plan.startDate }} 至 {{ item.plan.endDate || '长期' }}
                </p>
              </div>
              <span class="tag" :class="planTagClass(item.plan.planStatus)">
                {{ planStatusText(item.plan.planStatus) }}
              </span>
            </header>
            <div class="slot-list">
              <div v-for="slot in item.slots" :key="slot.slotTime" class="slot-row">
                <span class="slot-row__time mono">{{ slot.slotTime }}</span>
                <span class="tag" :class="slotTagClass(slot.status)">{{ slotStatusText(slot.status) }}</span>
                <span v-if="slot.note" class="slot-row__note">{{ slot.note }}</span>
                <span v-if="canEdit" class="slot-row__ops">
                  <template v-if="slot.status === 'PENDING' || slot.status === 'MISSED'">
                    <button
                      class="btn btn--primary btn--xs"
                      type="button"
                      :disabled="loggingKey === slotKey(item.plan.planId, slot.slotTime)"
                      @click="markSlot(item.plan, slot.slotTime, 'TAKEN')"
                    >
                      已服用
                    </button>
                    <button
                      class="btn btn--ghost btn--xs"
                      type="button"
                      :disabled="loggingKey === slotKey(item.plan.planId, slot.slotTime)"
                      @click="markSlot(item.plan, slot.slotTime, 'SKIPPED')"
                    >
                      跳过
                    </button>
                  </template>
                  <template v-else>
                    <button
                      class="btn btn--ghost btn--xs"
                      type="button"
                      :disabled="loggingKey === slotKey(item.plan.planId, slot.slotTime)"
                      @click="undoSlot(item.plan, slot.slotTime)"
                    >
                      撤销
                    </button>
                  </template>
                </span>
              </div>
            </div>
          </article>
        </div>
      </section>

      <section class="ledger ledger--block">
        <div class="block-head">
          <h2 class="block-title">近 7 天打卡</h2>
          <span class="block-count mono">依从率 {{ adherence.adherenceRate }}%</span>
        </div>
        <p class="tiny">
          已服 {{ adherence.taken }} / 应服 {{ adherence.planned }}，跳过 {{ adherence.skipped }}，未打卡
          {{ adherence.missed }}，今日待服 {{ adherence.pending }}。依从率按已到期时间点计算，仅作自我记录参考。
        </p>
        <div v-if="adherence.items.length" class="adherence-bars">
          <div v-for="day in adherence.items" :key="day.date" class="adherence-day">
            <div class="adherence-day__bar">
              <i :style="{ height: barHeight(day) }" :class="barTone(day)"></i>
            </div>
            <span class="mono">{{ day.date.slice(5) }}</span>
            <small>{{ day.taken }}/{{ day.planned }}</small>
          </div>
        </div>
        <p v-else class="tiny">暂无打卡数据。</p>
      </section>

      <section class="ledger ledger--block">
        <div class="block-head">
          <h2 class="block-title">全部用药计划</h2>
          <span class="block-count mono">{{ plans.length }} 个</span>
        </div>
        <p v-if="!plans.length" class="block-empty">
          还没有用药计划。点击右上角「新增用药计划」开始记录。
        </p>
        <div v-else class="plan-table">
          <div v-for="plan in plans" :key="plan.planId" class="plan-manage-row">
            <div class="plan-manage-row__main">
              <b>{{ plan.drugName }}</b>
              <span class="tag" :class="planTagClass(plan.planStatus)">
                {{ planStatusText(plan.planStatus) }}
              </span>
              <p class="tiny">
                {{ (plan.scheduleTimes || []).join(' / ') }} · {{ plan.startDate }} 至
                {{ plan.endDate || '长期' }}
                <template v-if="plan.doseDesc"> · {{ plan.doseDesc }}</template>
                <template v-if="plan.note"> · {{ plan.note }}</template>
              </p>
            </div>
            <div class="plan-manage-row__remind">
              <button
                class="remind-toggle"
                :class="{ 'is-on': plan.reminderEnabled !== false }"
                type="button"
                :aria-pressed="plan.reminderEnabled !== false"
                @click="toggleReminder(plan)"
              >
                <i aria-hidden="true"></i>{{ plan.reminderEnabled !== false ? '应用内提醒 开' : '应用内提醒 关' }}
              </button>
              <span v-if="plan.alarmEnabled" class="alarm-badge">闹钟已设</span>
            </div>
            <div v-if="canEdit" class="plan-manage-row__ops">
              <button class="link-quiet" type="button" @click="openEdit(plan)">编辑</button>
              <button
                v-if="plan.planStatus === 'ACTIVE'"
                class="link-quiet"
                type="button"
                @click="changeStatus(plan, 'STOPPED')"
              >
                停用
              </button>
              <button v-else class="link-quiet" type="button" @click="changeStatus(plan, 'ACTIVE')">
                恢复
              </button>
              <button class="link-quiet link-quiet--danger" type="button" @click="removePlan(plan)">
                删除
              </button>
            </div>
          </div>
        </div>
      </section>

    </template>

    <el-dialog
      v-model="dialogOpen"
      :title="editing ? '编辑用药计划' : '新增用药计划'"
      width="min(560px, 94vw)"
      append-to-body
    >
      <div class="plan-form">
        <label class="field">
          <span class="field__label">药品名称 *</span>
          <input
            v-model.trim="form.drugName"
            class="input"
            type="text"
            maxlength="150"
            placeholder="例如：阿莫西林胶囊"
          />
        </label>
        <div class="plan-form__grid">
          <label class="field">
            <span class="field__label">单次剂量</span>
            <input
              v-model.trim="form.doseDesc"
              class="input"
              type="text"
              maxlength="100"
              placeholder="按医嘱/说明书填写，例如 0.25g×2粒"
            />
          </label>
          <label class="field">
            <span class="field__label">频次说明</span>
            <input
              v-model.trim="form.frequencyDesc"
              class="input"
              type="text"
              maxlength="100"
              placeholder="例如：每日3次，饭后"
            />
          </label>
        </div>
        <div class="plan-form__grid">
          <label class="field">
            <span class="field__label">每日次数</span>
            <select v-model.number="form.timesPerDay" class="input" @change="applyDefaultTimes">
              <option v-for="n in 4" :key="n" :value="n">{{ n }} 次</option>
            </select>
          </label>
          <label class="field">
            <span class="field__label">每日时间点（HH:mm，逗号分隔）</span>
            <input
              v-model.trim="form.scheduleTimesText"
              class="input"
              type="text"
              placeholder="例如 08:00,20:00；留空按次数生成"
            />
          </label>
        </div>
        <div class="plan-form__grid">
          <label class="field">
            <span class="field__label">开始日期 *</span>
            <input v-model="form.startDate" class="input" type="date" />
          </label>
          <label class="field">
            <span class="field__label">结束日期（留空=长期）</span>
            <input v-model="form.endDate" class="input" type="date" />
          </label>
        </div>
        <label class="field">
          <span class="field__label">备注</span>
          <textarea
            v-model.trim="form.note"
            class="input"
            rows="2"
            maxlength="500"
            placeholder="例如：饭后服用，医生要求服完一疗程"
          ></textarea>
        </label>
        <p v-if="formError" class="field__error">{{ formError }}</p>
      </div>
      <template #footer>
        <button class="btn btn--ghost" type="button" @click="dialogOpen = false">取消</button>
        <button class="btn btn--primary" type="button" :disabled="saving" @click="submitPlan">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </template>
    </el-dialog>

    <!-- DEC-105：保存用药计划后询问是否设置手机闹钟（三选） -->
    <div v-if="alarmPrompt.open" class="alarm-mask" role="dialog" aria-modal="true" aria-labelledby="alarm-title">
      <div class="alarm-modal">
        <h3 id="alarm-title">设置手机闹钟？</h3>
        <p class="alarm-modal__desc">
          已为「{{ alarmPrompt.drugName }}」设置 <b>{{ alarmPrompt.times.join('、') }}</b> 的用药安排。
          是否一键写入手机闹钟？
        </p>
        <div class="alarm-modal__acts">
          <button class="btn btn--primary btn--sm" type="button" @click="confirmAlarm">设为手机闹钟</button>
          <button class="btn btn--ghost btn--sm" type="button" @click="skipAlarm">仅应用内提醒</button>
          <button class="link-quiet" type="button" @click="neverAskAlarm">不再询问</button>
        </div>
        <p class="alarm-modal__hint">
          网页端无法直接修改系统闹钟：会改为「导出日历提醒（.ics）」添加到手机日历；
          在安卓 App 内点同一按钮会直接写入系统时钟。
        </p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createMedicationPlan,
  deleteMedicationPlan,
  getPlanAdherence,
  getPlanReminders,
  getTodayPlans,
  listMedicationPlans,
  listProfiles,
  logPlanDose,
  undoPlanDose,
  updateMedicationPlan,
  updateMedicationPlanStatus,
  updatePlanReminderPreference
} from '../api'
import { session, setActiveProfile } from '../stores/session'
import {
  notificationPermission,
  requestNotificationPermission
} from '../utils/medicationReminder'
import { isNativePlatform, setPhoneAlarms } from '../utils/alarmBridge'
import {
  downloadTextFile,
  parseScheduleTimes,
  planStatusText,
  planTagClass,
  slotStatusText,
  slotTagClass
} from '../utils/care'

defineProps({
  embedded: { type: Boolean, default: false }
})

const DEFAULT_SCHEDULES = {
  1: '08:00',
  2: '08:00,20:00',
  3: '08:00,12:00,18:00',
  4: '08:00,12:00,18:00,21:00'
}

function localDateString(date = new Date()) {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

const todayStr = localDateString()
const selectedDate = ref(todayStr)
const profilesLoading = ref(false)
const profiles = ref([])
const plans = ref([])
const plansLoading = ref(false)
const todayLoading = ref(false)
const exporting = ref(false)
const loggingKey = ref('')
const emptyToday = () => ({
  date: selectedDate.value,
  totalSlots: 0,
  takenSlots: 0,
  skippedSlots: 0,
  pendingSlots: 0,
  missedSlots: 0,
  adherenceRate: 0,
  plans: []
})
const today = ref(emptyToday())
const adherence = ref({
  days: 7,
  planned: 0,
  taken: 0,
  skipped: 0,
  missed: 0,
  pending: 0,
  adherenceRate: 0,
  items: []
})

const dialogOpen = ref(false)
const saving = ref(false)
const editing = ref(null)
const formError = ref('')
const emptyForm = () => ({
  drugName: '',
  doseDesc: '',
  frequencyDesc: '',
  timesPerDay: 1,
  scheduleTimesText: '08:00',
  startDate: selectedDate.value,
  endDate: '',
  note: ''
})
const form = reactive(emptyForm())

// ---------------- DEC-105：提醒 / 闹钟 ----------------
const ALARM_DISMISS_KEY = 'allergy.alarmPromptDismissed'
/** 计划变更后通知全局（安卓端据此重排本地通知） */
function notifyPlansChanged() {
  window.dispatchEvent(new Event('medication-plans-changed'))
}
const notifyPerm = ref(notificationPermission())
const alarmPrompt = reactive({ open: false, drugName: '', times: [], planId: null })

async function enableNotifications() {
  const result = await requestNotificationPermission()
  notifyPerm.value = result
  if (result === 'granted') {
    ElMessage.success('已开启用药提醒，到点会用系统通知提醒你')
  } else if (result === 'denied') {
    ElMessage.warning('系统通知未被允许，将只在页面内提醒')
  } else {
    ElMessage.info('当前环境不支持系统通知，将只在页面内提醒')
  }
}

async function toggleReminder(plan) {
  const next = plan.reminderEnabled === false
  try {
    await updatePlanReminderPreference(profileId.value, plan.planId, { reminderEnabled: next })
    plan.reminderEnabled = next
    ElMessage.success(next ? '已开启该计划的应用内提醒' : '已关闭该计划的应用内提醒')
    notifyPlansChanged()
  } catch {
    /* 错误提示由拦截器统一处理 */
  }
}

function askAlarmPrompt(drugName, times, planId) {
  if (localStorage.getItem(ALARM_DISMISS_KEY) === '1') return
  if (!times || !times.length) return
  alarmPrompt.drugName = drugName
  alarmPrompt.times = times
  alarmPrompt.planId = planId || null
  alarmPrompt.open = true
}

async function markAlarmEnabled() {
  if (!alarmPrompt.planId || !profileId.value) return
  try {
    await updatePlanReminderPreference(profileId.value, alarmPrompt.planId, { alarmEnabled: true })
    const target = plans.value.find((item) => item.planId === alarmPrompt.planId)
    if (target) target.alarmEnabled = true
  } catch {
    /* 偏好写入失败不阻断主流程 */
  }
}

async function confirmAlarm() {
  const { drugName, times, planId } = { ...alarmPrompt }
  alarmPrompt.open = false
  // 安卓 App：一键写入系统时钟
  const result = await setPhoneAlarms({ drugName, times })
  if (result?.handled) {
    await markAlarmEnabled()
    ElMessage.success(
      result.message
        || (result.repeated === false
          ? `已设置 ${result.count} 个单次闹钟（当前时钟应用不支持每天重复）`
          : `已为 ${result.count} 个时间点设置手机闹钟`)
    )
    notifyPlansChanged()
    return
  }
  // 网页端：浏览器不能改系统闹钟 → 降级为导出 .ics 添加到手机日历
  if (isNativePlatform()) {
    ElMessage.error(result?.error || '设置手机闹钟失败，可改用「导出日历提醒」')
    return
  }
  try {
    ElMessage.info('浏览器无法直接设置系统闹钟，已改为导出日历提醒，可添加到手机日历')
    await exportReminders()
  } catch {
    /* 错误提示由拦截器统一处理 */
  }
}

function skipAlarm() {
  alarmPrompt.open = false
}

function neverAskAlarm() {
  localStorage.setItem(ALARM_DISMISS_KEY, '1')
  alarmPrompt.open = false
  ElMessage.info('之后不再询问；需要时可重新点击「导出日历提醒」或使用安卓端')
}

const profileId = computed(() => session.profileId)
const currentProfile = computed(
  () => profiles.value.find((item) => item.profileId === profileId.value) || null
)
const profileName = computed(() => currentProfile.value?.profileName || '当前档案')
const canEdit = computed(() => {
  const permission = currentProfile.value?.permission
  return !currentProfile.value || permission === 'OWNER' || permission === 'EDIT'
})

async function reloadProfiles() {
  profilesLoading.value = true
  try {
    profiles.value = (await listProfiles()) || []
    if (!profiles.value.length) return
    if (!profiles.value.some((item) => item.profileId === session.profileId)) {
      const preferred = profiles.value.find((item) => item.isDefault === 1) || profiles.value[0]
      setActiveProfile(preferred.profileId)
    }
    await loadAll()
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    profilesLoading.value = false
  }
}

async function loadAll() {
  if (!profileId.value) return
  await Promise.all([loadPlans(), loadToday(), loadAdherence()])
}

async function loadPlans() {
  if (!profileId.value) return
  plansLoading.value = true
  try {
    const data = await listMedicationPlans(profileId.value, { page: 1, size: 50 })
    plans.value = data?.items || []
  } catch {
    plans.value = []
  } finally {
    plansLoading.value = false
  }
}

async function loadToday() {
  if (!profileId.value) return
  todayLoading.value = true
  try {
    const data = await getTodayPlans(profileId.value, selectedDate.value)
    today.value = {
      ...emptyToday(),
      ...(data || {}),
      date: data?.date || selectedDate.value,
      plans: data?.plans || []
    }
  } catch {
    today.value = emptyToday()
  } finally {
    todayLoading.value = false
  }
}

async function loadAdherence() {
  if (!profileId.value) return
  try {
    const data = await getPlanAdherence(profileId.value, 7)
    adherence.value = {
      days: data?.days ?? 7,
      planned: data?.planned ?? 0,
      taken: data?.taken ?? 0,
      skipped: data?.skipped ?? 0,
      missed: data?.missed ?? 0,
      pending: data?.pending ?? 0,
      adherenceRate: data?.adherenceRate ?? 0,
      items: data?.items || []
    }
  } catch {
    /* 保留现有展示 */
  }
}

function shiftDay(delta) {
  const base = new Date(`${selectedDate.value}T00:00:00`)
  base.setDate(base.getDate() + delta)
  selectedDate.value = localDateString(base)
  loadToday()
}

function onDateChange(event) {
  selectedDate.value = event.target.value || todayStr
  loadToday()
}

function goToday() {
  selectedDate.value = todayStr
  loadToday()
}

function slotKey(planId, slotTime) {
  return `${planId}-${slotTime}`
}

async function markSlot(plan, slotTime, logStatus) {
  if (!canEdit.value) return
  loggingKey.value = slotKey(plan.planId, slotTime)
  try {
    await logPlanDose(profileId.value, plan.planId, {
      date: selectedDate.value,
      slotTime,
      logStatus
    })
    ElMessage.success(logStatus === 'TAKEN' ? '已记录服用' : '已记录跳过')
    await Promise.all([loadToday(), loadAdherence()])
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    loggingKey.value = ''
  }
}

async function undoSlot(plan, slotTime) {
  if (!canEdit.value) return
  loggingKey.value = slotKey(plan.planId, slotTime)
  try {
    await undoPlanDose(profileId.value, plan.planId, selectedDate.value, slotTime)
    ElMessage.success('已撤销打卡')
    await Promise.all([loadToday(), loadAdherence()])
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    loggingKey.value = ''
  }
}

function openCreate() {
  if (!canEdit.value) return
  editing.value = null
  Object.assign(form, emptyForm(), { startDate: selectedDate.value })
  formError.value = ''
  dialogOpen.value = true
}

function openEdit(plan) {
  if (!canEdit.value) return
  editing.value = plan
  const times = plan.scheduleTimes || []
  Object.assign(form, {
    drugName: plan.drugName || '',
    doseDesc: plan.doseDesc || '',
    frequencyDesc: plan.frequencyDesc || '',
    timesPerDay: times.length || plan.timesPerDay || 1,
    scheduleTimesText: times.join(','),
    startDate: plan.startDate || todayStr,
    endDate: plan.endDate || '',
    note: plan.note || ''
  })
  formError.value = ''
  dialogOpen.value = true
}

function applyDefaultTimes() {
  form.scheduleTimesText = DEFAULT_SCHEDULES[form.timesPerDay] || ''
}

async function submitPlan() {
  if (!form.drugName) {
    formError.value = '请填写药品名称'
    return
  }
  if (!form.startDate) {
    formError.value = '请选择开始日期'
    return
  }
  if (form.endDate && form.endDate < form.startDate) {
    formError.value = '结束日期不能早于开始日期'
    return
  }
  const parsedTimes = parseScheduleTimes(form.scheduleTimesText)
  if (parsedTimes.length && !parsedTimes.every((item) => /^([01]\d|2[0-3]):[0-5]\d$/.test(item))) {
    formError.value = '时间点需为 HH:mm 格式，多个用逗号分隔'
    return
  }
  const payload = {
    drugId: editing.value?.drugId ?? null,
    drugName: form.drugName,
    doseDesc: form.doseDesc || null,
    frequencyDesc: form.frequencyDesc || null,
    timesPerDay: parsedTimes.length || Number(form.timesPerDay) || 1,
    scheduleTimes: parsedTimes.length ? parsedTimes : null,
    startDate: form.startDate,
    endDate: form.endDate || null,
    note: form.note || null
  }
  saving.value = true
  formError.value = ''
  try {
    let saved = null
    if (editing.value) {
      saved = await updateMedicationPlan(profileId.value, editing.value.planId, payload)
      ElMessage.success('用药计划已更新')
    } else {
      saved = await createMedicationPlan(profileId.value, payload)
      ElMessage.success('用药计划已新增')
    }
    dialogOpen.value = false
    await loadAll()
    notifyPlansChanged()
    // DEC-105：保存后询问是否把这次的用药安排设为手机闹钟
    const savedTimes = saved?.scheduleTimes || parsedTimes
    askAlarmPrompt(payload.drugName, savedTimes, saved?.planId || editing.value?.planId || null)
  } catch (err) {
    formError.value = err?.response?.data?.message || '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

async function changeStatus(plan, status) {
  try {
    await updateMedicationPlanStatus(profileId.value, plan.planId, status)
    ElMessage.success(status === 'ACTIVE' ? '计划已恢复' : '计划已停用')
    await loadAll()
    notifyPlansChanged()
  } catch {
    /* 错误提示由拦截器统一处理 */
  }
}

async function removePlan(plan) {
  try {
    await ElMessageBox.confirm(
      `删除「${plan.drugName}」的用药计划？该计划下的打卡记录会一并删除，且无法恢复。`,
      '删除用药计划',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteMedicationPlan(profileId.value, plan.planId)
    ElMessage.success('用药计划已删除')
    await loadAll()
    notifyPlansChanged()
  } catch {
    /* 错误提示由拦截器统一处理 */
  }
}

async function exportReminders() {
  if (!profileId.value || exporting.value) return
  exporting.value = true
  try {
    const data = await getPlanReminders(profileId.value, 7)
    if (!data?.eventCount) {
      ElMessage.info('未来 7 天没有进行中的用药计划可导出')
      return
    }
    downloadTextFile(data.filename || '用药提醒.ics', data.content || '', 'text/calendar;charset=utf-8')
    ElMessage.success(`已导出 ${data.eventCount} 个日历提醒`)
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    exporting.value = false
  }
}

function barHeight(day) {
  if (!day.planned) return '4px'
  return `${Math.max(8, Math.round((day.taken / day.planned) * 100))}%`
}

function barTone(day) {
  if (!day.planned) return 'is-empty'
  if (day.missed > 0 && day.taken === 0) return 'is-miss'
  if (day.taken > 0 && day.missed === 0) return 'is-ok'
  if (day.pending > 0 && day.taken === 0) return 'is-idle'
  return 'is-partial'
}

watch(
  () => session.profileId,
  () => {
    if (!profilesLoading.value) loadAll()
  }
)

onMounted(reloadProfiles)
</script>

<style scoped>
.plan-page.is-embedded .page-head {
  margin-top: 4px;
}

.plan-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 18px 0 14px;
}

.plan-date {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.plan-date__input {
  width: 158px;
  height: 34px;
}

.plan-stats {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 18px;
}

.plan-stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 12px;
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--card);
}

.plan-stat .num {
  font-size: calc(1.55rem * var(--fs-scale));
  line-height: 1.1;
  color: var(--ink);
}

.plan-stat small {
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-3);
  letter-spacing: 0.04em;
}

.plan-cards {
  display: grid;
  gap: 12px;
}

.plan-card {
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--card);
  padding: 14px 16px;
}

.plan-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 10px;
  border-bottom: 1px dashed var(--line);
}

.plan-card__head h3 {
  margin: 0 0 4px;
  font-size: calc(1.05rem * var(--fs-scale));
  font-weight: 600;
}

.slot-list {
  display: grid;
  gap: 8px;
  padding-top: 10px;
}

.slot-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  min-height: 34px;
}

.slot-row__time {
  min-width: 46px;
  font-weight: 600;
  color: var(--ink);
}

.slot-row__note {
  font-size: calc(12px * var(--fs-scale));
  color: var(--ink-3);
}

.slot-row__ops {
  display: flex;
  gap: 6px;
  margin-left: auto;
}

.adherence-bars {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 8px;
  margin-top: 14px;
  align-items: end;
}

.adherence-day {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.adherence-day__bar {
  display: flex;
  align-items: flex-end;
  width: 100%;
  max-width: 34px;
  height: 64px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--paper-2);
  overflow: hidden;
}

.adherence-day__bar i {
  display: block;
  width: 100%;
  border-radius: 1px 1px 0 0;
  transition: height var(--dur-base) var(--ease);
}

.adherence-day__bar i.is-ok {
  background: var(--safe);
}

.adherence-day__bar i.is-partial {
  background: var(--amber);
}

.adherence-day__bar i.is-miss {
  background: var(--red);
}

.adherence-day__bar i.is-idle {
  background: var(--line-2);
}

.adherence-day__bar i.is-empty {
  background: var(--line);
}

.plan-table {
  display: grid;
  gap: 2px;
}

.plan-manage-row {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 0;
  border-bottom: 1px dashed var(--line);
}

.plan-manage-row:last-child {
  border-bottom: 0;
}

.plan-manage-row__main {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.plan-manage-row__main p {
  flex-basis: 100%;
  margin: 0;
}

.plan-manage-row__ops {
  display: flex;
  gap: 12px;
  align-items: center;
}

/* DEC-105：提醒开关与闹钟徽标 / 通知授权横幅 / 闹钟三选弹窗 */
.plan-manage-row__remind {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.remind-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border: 1px solid var(--line-2);
  border-radius: 999px;
  background: var(--card);
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
  cursor: pointer;
  white-space: nowrap;
}

.remind-toggle i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--line-2);
}

.remind-toggle.is-on {
  border-color: var(--safe);
  color: var(--safe);
}

.remind-toggle.is-on i {
  background: var(--safe);
}

.alarm-badge {
  padding: 3px 8px;
  border-radius: 999px;
  background: var(--amber-wash);
  color: var(--amber);
  font-size: calc(11.5px * var(--fs-scale));
  white-space: nowrap;
}

.remind-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  margin-bottom: 16px;
  padding: 12px 16px;
  border: 1px solid var(--line-2);
  border-left: 3px solid var(--amber);
  border-radius: 4px;
  background: var(--amber-wash);
}

.remind-banner p {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  color: var(--ink-2);
}

.remind-banner span {
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink-3);
}

.alarm-mask {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: grid;
  place-items: center;
  padding: 18px;
  background: rgba(25, 30, 27, 0.45);
}

.alarm-modal {
  width: min(520px, 100%);
  padding: 22px 24px;
  border-radius: 8px;
  background: var(--card);
  box-shadow: 0 18px 48px rgba(25, 30, 27, 0.28);
}

.alarm-modal h3 {
  margin: 0 0 10px;
  font-family: var(--f-display);
  font-size: calc(20px * var(--fs-scale));
}

.alarm-modal__desc {
  margin: 0 0 16px;
  color: var(--ink-2);
  line-height: 1.6;
}

.alarm-modal__acts {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.alarm-modal__hint {
  margin: 14px 0 0;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
  color: var(--ink-3);
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.6;
}

.plan-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.plan-form__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.plan-page :deep(.el-dialog) {
  max-width: 94vw;
}

@media (max-width: 720px) {
  .plan-stats {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .plan-form__grid {
    grid-template-columns: 1fr;
  }
}
</style>
