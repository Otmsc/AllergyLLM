<template>
  <div class="page family-page">

    <header class="page-head">
      <div class="page-head__titles">
        <h1>一家人，一起把用药这件事看住</h1>
      </div>
      <div class="page-head__actions">
        <router-link class="btn btn--ghost btn--sm" to="/profile">档案与邀请 →</router-link>
      </div>
    </header>

    <div v-if="profilesLoading" class="sheet">
      <div class="skeleton">
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
      </div>
    </div>

    <div v-else-if="!profiles.length" class="state">
      <h2 class="state__title">还没有可用的档案</h2>
      <p class="state__text">先建立自己的健康档案，再邀请家属加入一起照护。</p>
      <div class="state__actions">
        <router-link class="btn btn--primary" to="/profile">去建立档案</router-link>
      </div>
    </div>

    <template v-else>
      <section class="family-profiles">
        <div class="block-head">
          <h2 class="block-title">我参与的家庭档案</h2>
          <span class="block-count mono">{{ profiles.length }} 份</span>
        </div>
        <div class="family-profiles__grid">
          <button
            v-for="item in profiles"
            :key="item.profileId"
            class="family-profile-card"
            :class="{ 'is-active': item.profileId === profileId }"
            type="button"
            @click="switchProfile(item)"
          >
            <span class="family-profile-card__name">{{ item.profileName }}</span>
            <span class="tag" :class="permissionTag(item.permission)">
              {{ roleLabel(item.permission === 'OWNER' ? 'OWNER' : item.permission) }}
            </span>
            <small class="mono">
              {{ relationLabel(item.relationToOwner) }} · YA-P-{{ pad(item.profileId) }}
            </small>
          </button>
        </div>
      </section>

      <div class="family-join">
        <label class="field family-join__field">
          <span class="field__label">收到家属邀请码？粘贴加入共享档案</span>
          <div class="family-join__row">
            <input
              v-model.trim="acceptCode"
              class="input"
              type="text"
              placeholder="把邀请码粘贴到这里"
              :disabled="accepting"
            />
            <button
              class="btn btn--primary btn--sm"
              type="button"
              :disabled="!acceptCode || accepting"
              @click="joinByInvite"
            >
              {{ accepting ? '加入中…' : '加入' }}
            </button>
          </div>
        </label>
      </div>

      <div class="family-grid">
        <div class="family-col">
          <section class="ledger ledger--block">
            <div class="block-head">
              <h2 class="block-title">{{ currentProfile?.profileName || '当前档案' }} · 成员</h2>
              <span class="block-count mono">{{ members.length }} 人</span>
            </div>
            <p v-if="membersLoading" class="tiny block-loading">正在读取成员…</p>
            <p v-else-if="!members.length" class="block-empty">
              还没有家庭成员。请档案所有者在「我的档案」生成邀请码并发送给家属。
            </p>
            <div v-else class="fam-member-list">
              <div
                v-for="m in members"
                :key="m.accessId || `owner-${m.userId}`"
                class="fam-member"
              >
                <div class="fam-member__main">
                  <div class="fam-member__title">
                    <b>{{ m.username || `用户 #${m.userId}` }}</b>
                    <span v-if="m.memberRemark" class="fam-remark" title="家属备注">{{ m.memberRemark }}</span>
                    <span class="tag" :class="permissionTag(m.permissionCode)">
                      {{ roleLabel(m.permissionCode) }}
                    </span>
                    <span
                      v-if="m.permissionCode !== 'OWNER' && m.accessStatus === 0"
                      class="tag tag--unknown"
                    >
                      已撤销
                    </span>
                    <span
                      v-else-if="m.permissionCode !== 'OWNER' && m.expired"
                      class="tag tag--high"
                    >
                      已过期
                    </span>
                  </div>
                  <p class="tiny">
                    <template v-if="m.phone">{{ m.phone }} · </template>
                    <template v-if="m.permissionCode === 'OWNER'">档案创建者</template>
                    <template v-else>
                      {{ m.grantedAt ? `${formatDate(m.grantedAt)} 由 ${m.grantedByName || '档案所有者'} 授权` : '已授权' }}
                      · {{ formatExpiry(m.expiresAt, m.expired) }}
                    </template>
                  </p>
                </div>
                <div
                  v-if="isOwner && m.permissionCode !== 'OWNER' && m.accessStatus === 1 && !m.expired"
                  class="fam-member__ops"
                >
                  <select
                    class="input input--mini"
                    :value="m.permissionCode"
                    aria-label="成员权限"
                    @change="changePermission(m, $event.target.value)"
                  >
                    <option value="VIEW">只读亲属</option>
                    <option value="EDIT">可编辑照护者</option>
                  </select>
                  <select
                    class="input input--mini"
                    :value="expiryOption(m)"
                    aria-label="授权有效期"
                    @change="changeExpiry(m, $event.target.value)"
                  >
                    <option
                      v-for="opt in expiryOptionsFor(m)"
                      :key="opt.value"
                      :value="opt.value"
                    >
                      {{ opt.label }}
                    </option>
                  </select>
                  <button class="link-quiet" type="button" @click="editRemark(m)">备注</button>
                  <button class="link-quiet link-quiet--danger" type="button" @click="removeMember(m)">
                    移除
                  </button>
                </div>
                <div
                  v-else-if="m.permissionCode !== 'OWNER' && m.accessStatus === 1 && m.userId === auth.user?.userId"
                  class="fam-member__ops"
                >
                  <button class="link-quiet link-quiet--danger" type="button" @click="removeMember(m)">
                    退出共享
                  </button>
                </div>
              </div>
            </div>
          </section>

          <section class="ledger ledger--block">
            <div class="block-head">
              <h2 class="block-title">今日照护待办</h2>
              <span class="block-count mono">{{ today.date || todayStr }}</span>
            </div>
            <p v-if="todayLoading" class="tiny block-loading">正在读取今日用药计划…</p>
            <p v-else-if="!today.plans.length" class="block-empty">
              今天没有进行中的用药计划。
              <router-link class="link-quiet" to="/records?tab=plans">去安排计划 →</router-link>
            </p>
            <template v-else>
              <p class="tiny">
                应服 {{ today.totalSlots }} · 已服 {{ today.takenSlots }} · 跳过 {{ today.skippedSlots }} ·
                待服 {{ today.pendingSlots }} · 未打卡 {{ today.missedSlots }}
              </p>
              <div class="care-todo-list">
                <article v-for="item in today.plans" :key="item.plan.planId" class="care-todo">
                  <header class="care-todo__head">
                    <b>{{ item.plan.drugName }}</b>
                    <span class="tiny">
                      <template v-if="item.plan.doseDesc">{{ item.plan.doseDesc }} · </template>
                      {{ item.plan.frequencyDesc || '按计划服用' }}
                    </span>
                  </header>
                  <div v-for="slot in item.slots" :key="slot.slotTime" class="care-slot">
                    <span class="mono">{{ slot.slotTime }}</span>
                    <span class="tag" :class="slotTagClass(slot.status)">{{ slotStatusText(slot.status) }}</span>
                    <span v-if="canEdit && (slot.status === 'PENDING' || slot.status === 'MISSED')" class="care-slot__ops">
                      <button
                        class="btn btn--primary btn--xs"
                        type="button"
                        :disabled="todayLoggingKey === `${item.plan.planId}-${slot.slotTime}`"
                        @click="markSlot(item.plan, slot.slotTime, 'TAKEN')"
                      >
                        已服
                      </button>
                      <button
                        class="btn btn--ghost btn--xs"
                        type="button"
                        :disabled="todayLoggingKey === `${item.plan.planId}-${slot.slotTime}`"
                        @click="markSlot(item.plan, slot.slotTime, 'SKIPPED')"
                      >
                        跳过
                      </button>
                    </span>
                    <span v-else-if="canEdit && slot.status !== 'PENDING'" class="care-slot__ops">
                      <button
                        class="btn btn--ghost btn--xs"
                        type="button"
                        :disabled="todayLoggingKey === `${item.plan.planId}-${slot.slotTime}`"
                        @click="undoSlot(item.plan, slot.slotTime)"
                      >
                        撤销
                      </button>
                    </span>
                  </div>
                </article>
              </div>
              <p v-if="!canEdit" class="tiny">当前档案为只读共享，仅可查看待办。</p>
            </template>
          </section>
        </div>

        <div class="family-col">
          <section class="ledger ledger--block">
            <div class="block-head">
              <h2 class="block-title">照护动态</h2>
              <span class="block-count mono">{{ activityTotal }} 条</span>
            </div>
            <div class="activity-filters" role="group" aria-label="照护动态分类">
              <button
                v-for="cat in ACTIVITY_CATEGORIES"
                :key="cat.value"
                class="filter-chip"
                :class="{ 'is-active': activityCategory === cat.value }"
                type="button"
                @click="switchCategory(cat.value)"
              >
                {{ cat.label }}
              </button>
            </div>
            <p v-if="activityLoading" class="tiny block-loading">正在读取照护动态…</p>
            <p v-else-if="!activities.length" class="block-empty">还没有照护动态。</p>
            <div v-else class="activity-list">
              <div v-for="item in activities" :key="item.logId" class="activity-row">
                <span class="activity-row__time mono">{{ formatDate(item.createdAt) }}</span>
                <div class="activity-row__main">
                  <p class="activity-row__who">
                    <b>{{ item.operatorName || `用户 #${item.operatorUserId}` }}</b>
                    <span class="tag" :class="permissionTag(item.actorRole)">
                      {{ roleLabel(item.actorRole) }}
                    </span>
                  </p>
                  <p class="activity-row__summary">{{ item.summary }}</p>
                </div>
              </div>
            </div>
            <div v-if="activityTotal > activityPageSize" class="ledger-pager">
              <button
                class="btn btn--ghost btn--sm"
                type="button"
                :disabled="activityLoading || activityPage <= 1"
                @click="goActivityPage(activityPage - 1)"
              >
                上一页
              </button>
              <span class="ledger-pager__info mono">{{ activityPage }} / {{ activityPages }}</span>
              <button
                class="btn btn--ghost btn--sm"
                type="button"
                :disabled="activityLoading || activityPage >= activityPages"
                @click="goActivityPage(activityPage + 1)"
              >
                下一页
              </button>
              <form class="ledger-pager__jump" @submit.prevent="jumpActivityPage">
                <label for="activity-page-input">跳至</label>
                <input
                  id="activity-page-input"
                  v-model="activityPageInput"
                  type="number"
                  inputmode="numeric"
                  min="1"
                  :max="activityPages"
                  step="1"
                  :disabled="activityLoading"
                  aria-label="输入要跳转的页码"
                />
                <span>页</span>
                <button class="btn btn--ghost btn--sm" type="submit" :disabled="activityLoading">确定</button>
                <span v-if="activityPageError" class="ledger-pager__error" role="alert">{{ activityPageError }}</span>
              </form>
            </div>
          </section>

          <section class="ledger ledger--block family-tip">
            <div class="block-head">
              <h2 class="block-title">照护协作说明</h2>
            </div>
            <ul class="family-tip__list">
              <li><b>档案所有者</b>：可邀请成员、调整权限与有效期、查看全部动态。</li>
              <li><b>可编辑照护者</b>：可代录过敏史/用药/反应、打卡今日计划、代发起筛查（记录操作人）。</li>
              <li><b>只读亲属</b>：可查看档案、今日待办与照护动态，不能修改任何记录。</li>
              <li>授权到期后自动失效，需档案所有者重新邀请或续期；所有健康写操作仍要求数据主体有效同意。</li>
            </ul>
          </section>
        </div>
      </div>
    </template>

  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  acceptFamilyInvite,
  getTodayPlans,
  listFamilyActivity,
  listFamilyMembers,
  listProfiles,
  logPlanDose,
  revokeFamilyMember,
  undoPlanDose,
  updateFamilyExpiry,
  updateFamilyPermission,
  updateFamilyRemark
} from '../api'
import { auth } from '../stores/auth'
import { session, setActiveProfile } from '../stores/session'
import {
  ACTIVITY_CATEGORIES,
  FAMILY_EXPIRY_OPTIONS,
  formatDateTimeText,
  formatExpiry,
  roleLabel,
  slotStatusText,
  slotTagClass
} from '../utils/care'

const RELATION_TEXT = { SELF: '本人', PARENT: '父母', CHILD: '子女', SPOUSE: '配偶', OTHER: '其他' }
const todayStr = (() => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
})()

const profilesLoading = ref(false)
const profiles = ref([])
const membersLoading = ref(false)
const members = ref([])
const todayLoading = ref(false)
const today = ref({ date: todayStr, totalSlots: 0, takenSlots: 0, skippedSlots: 0, pendingSlots: 0, missedSlots: 0, plans: [] })
const todayLoggingKey = ref('')
const activityLoading = ref(false)
const activities = ref([])
const activityTotal = ref(0)
const activityPage = ref(1)
const activityPageSize = 10
const activityPageInput = ref('')
const activityPageError = ref('')
const activityCategory = ref('ALL')
const activityPages = computed(() => Math.max(1, Math.ceil(activityTotal.value / activityPageSize)))
const acceptCode = ref('')
const accepting = ref(false)

const profileId = computed(() => session.profileId)
const currentProfile = computed(
  () => profiles.value.find((item) => item.profileId === profileId.value) || null
)
const isOwner = computed(() => currentProfile.value?.permission === 'OWNER')
const canEdit = computed(() => {
  const permission = currentProfile.value?.permission
  return !currentProfile.value || permission === 'OWNER' || permission === 'EDIT'
})

function pad(value) {
  return String(value ?? '').padStart(4, '0')
}

function relationLabel(code) {
  return RELATION_TEXT[code] || code || '档案'
}

function permissionTag(code) {
  if (code === 'OWNER') return 'tag--high'
  if (code === 'EDIT') return 'tag--mid'
  return 'tag--safe'
}

function formatDate(value) {
  return formatDateTimeText(value)
}

function expiryOption(member) {
  if (!member.expiresAt) return 0
  const hours = (new Date(member.expiresAt).getTime() - Date.now()) / 3600000
  if (hours <= 0) return 0
  let best = FAMILY_EXPIRY_OPTIONS[0]
  let bestDiff = Infinity
  for (const opt of FAMILY_EXPIRY_OPTIONS.slice(1)) {
    const diff = Math.abs(opt.value - hours)
    if (diff < bestDiff) {
      best = opt
      bestDiff = diff
    }
  }
  return bestDiff <= 24 ? best.value : Math.max(1, Math.ceil(hours))
}

function expiryOptionsFor(member) {
  if (!member.expiresAt) return FAMILY_EXPIRY_OPTIONS
  const hours = (new Date(member.expiresAt).getTime() - Date.now()) / 3600000
  if (hours <= 0) return FAMILY_EXPIRY_OPTIONS
  const near = FAMILY_EXPIRY_OPTIONS.slice(1).some((opt) => Math.abs(opt.value - hours) <= 24)
  if (near) return FAMILY_EXPIRY_OPTIONS
  return [
    ...FAMILY_EXPIRY_OPTIONS,
    { value: Math.max(1, Math.ceil(hours)), label: `当前（${formatExpiry(member.expiresAt)}）` }
  ]
}

async function loadProfiles() {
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
  await Promise.all([loadMembers(), loadToday(), loadActivity()])
}

async function loadMembers() {
  if (!profileId.value) return
  membersLoading.value = true
  try {
    const data = await listFamilyMembers(profileId.value)
    members.value = data?.items ?? data ?? []
  } catch {
    members.value = []
  } finally {
    membersLoading.value = false
  }
}

async function loadToday() {
  if (!profileId.value) return
  todayLoading.value = true
  try {
    const data = await getTodayPlans(profileId.value)
    today.value = {
      date: data?.date || todayStr,
      totalSlots: data?.totalSlots ?? 0,
      takenSlots: data?.takenSlots ?? 0,
      skippedSlots: data?.skippedSlots ?? 0,
      pendingSlots: data?.pendingSlots ?? 0,
      missedSlots: data?.missedSlots ?? 0,
      plans: data?.plans || []
    }
  } catch {
    today.value = { date: todayStr, totalSlots: 0, takenSlots: 0, skippedSlots: 0, pendingSlots: 0, missedSlots: 0, plans: [] }
  } finally {
    todayLoading.value = false
  }
}

async function loadActivity(page = 1) {
  if (!profileId.value) return
  activityLoading.value = true
  activityPageError.value = ''
  try {
    const params = { page, size: activityPageSize }
    if (activityCategory.value !== 'ALL') params.category = activityCategory.value
    const data = await listFamilyActivity(profileId.value, params)
    const items = data?.items || []
    activities.value = items
    activityTotal.value = data?.total ?? items.length
    activityPage.value = page
  } catch {
    activities.value = []
    activityTotal.value = 0
    activityPage.value = 1
  } finally {
    activityLoading.value = false
  }
}

function switchProfile(item) {
  if (!item || item.profileId === profileId.value) return
  setActiveProfile(item.profileId)
}

function switchCategory(value) {
  if (activityCategory.value === value) return
  activityCategory.value = value
  loadActivity(1)
}

function goActivityPage(page) {
  if (activityLoading.value || !Number.isInteger(page) || page < 1 || page > activityPages.value || page === activityPage.value) return
  loadActivity(page)
}

function jumpActivityPage() {
  const target = Number(activityPageInput.value)
  if (!Number.isInteger(target) || target < 1 || target > activityPages.value) {
    activityPageError.value = `请输入 1 至 ${activityPages.value} 之间的整数页码`
    return
  }
  activityPageError.value = ''
  goActivityPage(target)
}

async function joinByInvite() {
  if (accepting.value || !acceptCode.value) return
  accepting.value = true
  try {
    await acceptFamilyInvite({ inviteCode: acceptCode.value })
    acceptCode.value = ''
    ElMessage.success('已接受邀请，可在上方切换到共享档案')
    await loadProfiles()
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    accepting.value = false
  }
}

async function changePermission(member, permissionCode) {
  try {
    await updateFamilyPermission(profileId.value, member.accessId, permissionCode)
    ElMessage.success(`已调整为${roleLabel(permissionCode)}`)
    await Promise.all([loadMembers(), loadActivity()])
  } catch {
    await loadMembers()
  }
}

async function changeExpiry(member, value) {
  const expireHours = Number(value) || 0
  try {
    await updateFamilyExpiry(profileId.value, member.accessId, expireHours)
    ElMessage.success(expireHours === 0 ? '已设为长期有效' : '授权有效期已更新')
    await Promise.all([loadMembers(), loadActivity()])
  } catch {
    await loadMembers()
  }
}

async function editRemark(member) {
  let value
  try {
    const res = await ElMessageBox.prompt(
      `为「${member.username || `用户 #${member.userId}`}」设置备注，例如：妈妈。留空保存可清除备注。`,
      '家属备注',
      {
        inputValue: member.memberRemark || '',
        inputPlaceholder: '最长 50 个字符，可留空',
        confirmButtonText: '保存',
        cancelButtonText: '取消',
        inputValidator: (v) => (v || '').trim().length <= 50 || '备注最长 50 个字符'
      }
    )
    value = (res?.value || '').trim()
  } catch {
    return
  }
  try {
    await updateFamilyRemark(profileId.value, member.accessId, value)
    ElMessage.success(value ? '备注已保存' : '备注已清除')
    await Promise.all([loadMembers(), loadActivity()])
  } catch {
    /* 错误提示由拦截器统一处理 */
  }
}

async function removeMember(member) {
  const label = member.username || `用户 #${member.userId}`
  const isSelf = member.userId === auth.user?.userId
  try {
    await ElMessageBox.confirm(
      isSelf ? '确认退出该档案的家庭共享？退出后将无法查看此档案。' : `确认移除 ${label} 的访问授权？`,
      isSelf ? '退出共享' : '移除成员',
      { type: 'warning', confirmButtonText: isSelf ? '退出' : '移除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await revokeFamilyMember(member.accessId)
    ElMessage.success(isSelf ? '已退出共享' : '成员已移除')
    if (isSelf) {
      await loadProfiles()
    } else {
      await Promise.all([loadMembers(), loadActivity()])
    }
  } catch {
    /* 错误提示由拦截器统一处理 */
  }
}

async function markSlot(plan, slotTime, logStatus) {
  if (!canEdit.value) return
  const key = `${plan.planId}-${slotTime}`
  todayLoggingKey.value = key
  try {
    await logPlanDose(profileId.value, plan.planId, {
      date: today.value.date || todayStr,
      slotTime,
      logStatus
    })
    ElMessage.success(logStatus === 'TAKEN' ? '已记录服用' : '已记录跳过')
    await Promise.all([loadToday(), loadActivity()])
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    todayLoggingKey.value = ''
  }
}

async function undoSlot(plan, slotTime) {
  if (!canEdit.value) return
  const key = `${plan.planId}-${slotTime}`
  todayLoggingKey.value = key
  try {
    await undoPlanDose(profileId.value, plan.planId, today.value.date || todayStr, slotTime)
    ElMessage.success('已撤销打卡')
    await Promise.all([loadToday(), loadActivity()])
  } catch {
    /* 错误提示由拦截器统一处理 */
  } finally {
    todayLoggingKey.value = ''
  }
}

watch(
  () => session.profileId,
  () => {
    if (!profilesLoading.value) loadAll()
  }
)

onMounted(loadProfiles)
</script>

<style scoped>
.family-profiles {
  margin: 18px 0 14px;
}

.family-profiles__grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 10px;
  margin-top: 10px;
}

.family-profile-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--card);
  text-align: left;
  cursor: pointer;
  transition: border-color var(--dur-fast) var(--ease), box-shadow var(--dur-fast) var(--ease);
}

.family-profile-card:hover {
  border-color: var(--line-2);
}

.family-profile-card.is-active {
  border-color: var(--ink);
  box-shadow: 3px 3px 0 var(--line-2);
}

.family-profile-card__name {
  font-weight: 600;
  color: var(--ink);
}

.family-profile-card small {
  color: var(--ink-3);
  font-size: calc(11px * var(--fs-scale));
}

.family-join {
  margin-bottom: 16px;
}

.family-join__field {
  max-width: 520px;
}

.family-join__row {
  display: flex;
  gap: 8px;
}

.family-join__row .input {
  flex: 1;
  height: 36px;
}

.family-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.family-col {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.fam-member-list {
  display: grid;
  gap: 2px;
}

.fam-member {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  padding: 11px 0;
  border-bottom: 1px dashed var(--line);
}

.fam-member:last-child {
  border-bottom: 0;
}

.fam-member__main {
  min-width: 0;
  flex: 1 1 200px;
}

.fam-member__title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 3px;
}

.fam-remark {
  padding: 1px 6px;
  border: 1px dashed var(--line-2);
  border-radius: 2px;
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
}

.fam-member__ops {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.fam-member__ops .input--mini {
  height: 28px;
  width: auto;
  min-width: 92px;
  padding: 0 24px 0 8px;
  font-size: calc(12px * var(--fs-scale));
  background-position: calc(100% - 13px) 11px, calc(100% - 8px) 11px;
}

.care-todo-list {
  display: grid;
  gap: 10px;
  margin-top: 10px;
}

.care-todo {
  border: 1px solid var(--line);
  border-radius: 3px;
  background: var(--paper);
  padding: 10px 12px;
}

.care-todo__head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 8px;
  border-bottom: 1px dashed var(--line);
}

.care-slot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding-top: 8px;
}

.care-slot__ops {
  display: flex;
  gap: 6px;
  margin-left: auto;
}

.activity-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 10px 0 12px;
}

.filter-chip {
  padding: 4px 10px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink-2);
  font-size: calc(12px * var(--fs-scale));
  cursor: pointer;
}

.filter-chip:hover {
  border-color: var(--ink-3);
}

.filter-chip.is-active {
  border-color: var(--ink);
  background: var(--ink);
  color: var(--card);
}

.activity-list {
  display: grid;
  gap: 0;
}

.activity-row {
  display: flex;
  gap: 10px;
  padding: 10px 0;
  border-bottom: 1px dashed var(--line);
}

.activity-row:last-child {
  border-bottom: 0;
}

.activity-row__time {
  flex: none;
  width: 110px;
  font-size: calc(11px * var(--fs-scale));
  color: var(--ink-3);
  padding-top: 2px;
}

.activity-row__main {
  min-width: 0;
}

.activity-row__who {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin: 0 0 3px;
  font-size: calc(12.5px * var(--fs-scale));
}

.activity-row__summary {
  margin: 0;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.65;
  color: var(--ink-2);
  overflow-wrap: anywhere;
}

.ledger-pager {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: center;
  align-items: center;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}

.ledger-pager__info {
  color: var(--ink-2);
  font-size: calc(12px * var(--fs-scale));
}

.ledger-pager__jump {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-left: 8px;
  color: var(--ink-2);
  font-size: calc(12px * var(--fs-scale));
}

.ledger-pager__jump input {
  width: 54px;
  height: 30px;
  padding: 0 6px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--paper);
  color: var(--ink);
  font: calc(12px * var(--fs-scale)) var(--f-mono);
  text-align: center;
}

.ledger-pager__jump input:focus {
  border-color: var(--ink);
  outline: 2px solid var(--red-wash);
  outline-offset: 1px;
}

.ledger-pager__error {
  flex-basis: 100%;
  color: var(--red-deep);
  text-align: center;
}

.family-tip__list {
  margin: 12px 0 0;
  padding-left: 18px;
  display: grid;
  gap: 6px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
}

@media (max-width: 880px) {
  .family-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 520px) {
  .activity-row {
    flex-direction: column;
    gap: 2px;
  }

  .activity-row__time {
    width: auto;
  }
}
</style>
