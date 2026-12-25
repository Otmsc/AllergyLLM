<template>
  <div class="page">
    <PageTabs v-model="activeTab" :items="tabs" label="用药记录" />
    <template v-if="activeTab === 'records'">

    <h1 class="rec-title">这次用药，后来怎么样了</h1>

    <div class="records-tools">
      <button
        class="btn btn--ghost btn--sm"
        type="button"
        :disabled="!profileId || !canEdit"
        @click="openMedication()"
      >
        ＋ 新增用药记录
      </button>
      <button
        class="btn btn--ghost btn--sm"
        type="button"
        :disabled="!profileId || !canEdit"
        @click="openReaction()"
      >
        ＋ 记录一次反应
      </button>
      <span v-if="profileId && !canEdit" class="tiny">当前档案为只读共享，无法新增记录。</span>
    </div>

    <section class="ledger ledger--block">
      <div class="block-head">
        <h2 class="block-title">用药记录</h2>
        <span class="block-count mono">{{ medTotal }} 条</span>
      </div>

      <p v-if="loadingMeds" class="tiny block-loading">正在读取用药记录…</p>
      <p v-else-if="!medications.length" class="block-empty">
        还没有用药记录。服用新药后记一笔，复诊时可对照查看。
      </p>
      <div v-else class="rec-list">
        <div v-for="item in medications" :key="item.medicationId" class="rec-row">
          <div class="rec-row__main">
            <div class="rec-row__title">
              <b>{{ item.drugName }}</b>
              <span class="tag" :class="medStatusClass(item)">{{ medStatusText(item) }}</span>
            </div>
            <p class="rec-row__meta">
              <span v-if="item.doseDesc">剂量 {{ item.doseDesc }}</span>
              <span v-if="item.frequencyDesc">{{ item.frequencyDesc }}</span>
              <span>{{ item.startDate || '日期未填' }} 至 {{ item.endDate || '未填' }}</span>
            </p>
            <p v-if="item.note" class="rec-row__note">{{ item.note }}</p>
          </div>
          <div v-if="canEdit" class="rec-row__ops">
            <button class="link-quiet" type="button" @click="openMedication(item)">编辑</button>
            <button class="link-quiet link-quiet--danger" type="button" @click="removeMedication(item)">
              删除
            </button>
          </div>
        </div>
      </div>

      <button
        v-if="medications.length < medTotal"
        class="load-more"
        type="button"
        :disabled="loadingMedMore"
        @click="loadMoreMedications"
      >
        {{ loadingMedMore ? '加载中…' : '查看更早的用药记录' }}
      </button>
    </section>

    <section class="ledger ledger--block">
      <div class="block-head">
        <h2 class="block-title">反应日志</h2>
        <div class="block-head__right">
          <div v-if="reactions.length" class="view-toggle" role="group" aria-label="反应日志视图">
            <button
              type="button"
              class="view-toggle__btn"
              :class="{ 'view-toggle__btn--on': reactionView === 'list' }"
              @click="reactionView = 'list'"
            >
              列表
            </button>
            <button
              type="button"
              class="view-toggle__btn"
              :class="{ 'view-toggle__btn--on': reactionView === 'timeline' }"
              @click="reactionView = 'timeline'"
            >
              时间线
            </button>
          </div>
          <span class="block-count mono">{{ reactionTotal }} 条</span>
        </div>
      </div>

      <p v-if="loadingReactions" class="tiny block-loading">正在读取反应日志…</p>
      <p v-else-if="!reactions.length" class="block-empty">
        还没有反应日志。用药后若出现皮疹、呼吸困难等表现，记下来便于复诊时说明。
      </p>
      <ReactionTimeline
        v-else-if="reactionView === 'timeline'"
        :items="reactions"
        :can-edit="canEdit"
        @edit="openReaction"
        @remove="removeReaction"
      />
      <div v-else class="rec-list">
        <div v-for="item in reactions" :key="item.reactionId" class="rec-row rec-row--reaction">
          <span class="rec-row__time mono">{{ formatDate(item.occurredAt) }}</span>
          <div class="rec-row__main">
            <div class="rec-row__title">
              <b>{{ item.drugName || '未关联药品' }}</b>
              <span class="tag" :class="severityClass(item)">{{ severityText(item) }}</span>
            </div>
            <p class="rec-row__desc">{{ item.symptomDesc }}</p>
            <p class="rec-row__meta">
              <span>后续：{{ item.outcomeDesc || '未记录' }}</span>
              <span>来源：{{ sourceText(item) }}</span>
            </p>
          </div>
          <div v-if="canEdit" class="rec-row__ops">
            <button class="link-quiet" type="button" @click="openReaction(item)">编辑</button>
            <button class="link-quiet link-quiet--danger" type="button" @click="removeReaction(item)">
              删除
            </button>
          </div>
        </div>
      </div>

      <button
        v-if="reactions.length < reactionTotal"
        class="load-more"
        type="button"
        :disabled="loadingReactionMore"
        @click="loadMoreReactions"
      >
        {{ loadingReactionMore ? '加载中…' : '查看更早的反应日志' }}
      </button>
    </section>

    <div v-if="loading" class="sheet" style="margin-top: 20px">
      <div class="skeleton">
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
      </div>
    </div>

    <div v-else-if="!profileId" class="state" style="margin-top: 20px">
      <h2 class="state__title">还没有可用的过敏档案</h2>
      <p class="state__text">建立档案并完成一次筛查后，记录会出现在这里。</p>
      <div class="state__actions">
        <router-link class="btn btn--primary btn--sm" to="/profile">去建立档案</router-link>
      </div>
    </div>

    <div v-else-if="!records.length" class="state" style="margin-top: 20px">
      <h2 class="state__title">还没有筛查记录</h2>
      <p class="state__text">查一盒药并完成筛查后，这里会保留结论与依据，方便复诊时查看。</p>
      <div class="state__actions">
        <router-link class="btn btn--primary btn--sm" to="/search">去查一盒药</router-link>
      </div>
    </div>

    <div v-else class="records-grid">
      <section class="ledger">
        <div class="block-head">
          <h2 class="block-title">筛查记录</h2>
          <span class="block-count mono">{{ total }} 条</span>
        </div>
        <div class="loglist">
          <div
            v-for="(item, index) in records"
            :key="item.screeningId"
            class="logline"
            :class="{ 'logline--bad': isHit(item) }"
          >
            <span class="logline__d mono">
              {{ dateInfo(index).day }}
              <small>{{ dateInfo(index).time }}</small>
            </span>
            <span class="logline__main">
              <span class="logline__title">
                <b>{{ item.drugName || item.inputDrugName }}</b>
                <span class="tag" :class="tagClass(item)">{{ tagText(item) }}</span>
              </span>
              <span class="logline__b">
                {{ item.strength || '规格未记录' }}　·　命中 {{ item.matchedCount || 0 }} 项　·　{{ profileName }}
                <template v-if="item.operatorName && item.operatorRole === 'FAMILY'">
                  　·　操作人 {{ item.operatorName }}（家属代录）
                </template>
              </span>
              <router-link class="link-quiet" :to="`/result/${item.screeningId}`">
                查看详情与规则依据 →
              </router-link>
            </span>
            <span class="logline__st mono">
              {{ item.matchStatus === 'MATCHED' ? '已比对' : item.matchStatus === 'NO_KNOWN_MATCH' ? '未命中规则' : '未完成' }}<br />
              {{ isHit(item) ? '命中过敏原' : isNoHit(item) ? '未命中档案' : '需要复核' }}
            </span>
          </div>
        </div>

        <button v-if="hasMore" class="load-more" type="button" :disabled="loadingMore" @click="loadMore">
          {{ loadingMore ? '加载中…' : '查看更早的记录' }}
        </button>

        <p class="section-foot mono">
          记录由筛查结果自动生成　·　删除档案不会删除历史筛查快照，但记录将无法再关联到该档案
        </p>
      </section>

      <aside class="records-side">
        <section class="side-block">
          <p class="side-cap mono">复诊摘要</p>
          <button class="btn btn--solid btn--block btn--sm" type="button" @click="copyClinic">
            生成并复制摘要
          </button>
          <router-link class="btn btn--ghost btn--block btn--sm" style="margin-top: 8px" to="/follow-up">
            打开打印版复诊摘要 →
          </router-link>
        </section>

        <section class="side-block">
          <p class="side-cap mono">近 90 天</p>
          <div class="stat-row">
            <div class="stat">
              <strong class="mono">{{ stats.total }}</strong>
              <span>筛查次数</span>
            </div>
            <div class="stat">
              <strong class="mono stat--bad">{{ stats.red }}</strong>
              <span>高风险</span>
            </div>
            <div class="stat">
              <strong class="mono stat--muted">{{ stats.gray }}</strong>
              <span>未完成筛查</span>
            </div>
          </div>

          <div v-if="stats.total" class="timeline">
            <div class="timeline__track">
              <span
                v-for="dot in timelineDots"
                :key="dot.id"
                class="tl-dot"
                :class="`tl-dot--${dot.tone}`"
                :style="{ left: `${dot.left}%` }"
                :title="dot.title"
              ></span>
            </div>
            <div class="timeline__axis mono">
              <span>{{ axisLabels[0] }}</span><span>{{ axisLabels[1] }}</span><span>{{ axisLabels[2] }}</span><span>今天</span>
            </div>
          </div>
        </section>

        <section class="side-block">
          <div class="side-head">
            <p class="side-cap mono">最近筛查</p>
            <router-link class="link-quiet" to="/profile">回到档案</router-link>
          </div>
          <router-link
            v-for="item in recentThree"
            :key="`recent-${item.screeningId}`"
            class="recent-row"
            :to="`/result/${item.screeningId}`"
          >
            <span class="recent-row__main">
              <strong>{{ item.drugName || item.inputDrugName }}</strong>
              <small class="mono">{{ shortDate(item.createdAt) }}　·　命中 {{ item.matchedCount || 0 }} 项</small>
            </span>
            <span class="tag" :class="tagClass(item)">{{ tagText(item) }}</span>
          </router-link>
        </section>
      </aside>
    </div>


    <RecordDrawer
      v-model="medicationDrawer"
      mode="medication"
      :profile-id="profileId"
      :record="editingMedication"
      @saved="onRecordsSaved"
    />
    <RecordDrawer
      v-model="reactionDrawer"
      mode="reaction"
      :profile-id="profileId"
      :record="editingReaction"
      :medications="medications"
      @saved="onRecordsSaved"
    />
    </template>
    <MedicationPlanView v-else embedded />
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import RecordDrawer from '../components/RecordDrawer.vue'
import ReactionTimeline from '../components/ReactionTimeline.vue'
import PageTabs from '../components/PageTabs.vue'
import MedicationPlanView from './MedicationPlanView.vue'
import {
  deleteMedication,
  deleteReaction,
  listAllergies,
  listMedications,
  listProfiles,
  listReactions,
  listScreenings
} from '../api'
import { session } from '../stores/session'
import { formatDate, isNoKnownMatch, riskMeta, riskTagText, shortDate } from '../utils/risk'

const route = useRoute()
const router = useRouter()
const activeTab = computed({
  get: () => (route.query.tab === 'plans' ? 'plans' : 'records'),
  set: (tab) => router.replace({ path: '/records', query: tab === 'plans' ? { tab: 'plans' } : {} })
})
const tabs = [
  { key: 'records', label: '用药与反应记录' },
  { key: 'plans', label: '用药计划' }
]

const loading = ref(false)
const loadingMore = ref(false)
const records = ref([])
const statsRecords = ref([])
const allergies = ref([])
const profiles = ref([])
const page = ref(1)
const total = ref(0)
const profileId = computed(() => session.profileId)
const profileName = computed(
  () => profiles.value.find((item) => item.profileId === session.profileId)?.profileName || '当前档案'
)
const canEdit = computed(() => {
  const profile = profiles.value.find((item) => item.profileId === session.profileId)
  return !profile || profile.permission === 'OWNER' || profile.permission === 'EDIT'
})

const medications = ref([])
const reactions = ref([])
const medPage = ref(1)
const medTotal = ref(0)
const reactionPage = ref(1)
const reactionTotal = ref(0)
const loadingMeds = ref(false)
const loadingReactions = ref(false)
const loadingMedMore = ref(false)
const loadingReactionMore = ref(false)
const reactionView = ref('list')
const medicationDrawer = ref(false)
const reactionDrawer = ref(false)
const editingMedication = ref(null)
const editingReaction = ref(null)

const stats = computed(() => {
  const ninetyDaysAgo = Date.now() - 90 * 24 * 60 * 60 * 1000
  const recent = statsRecords.value.filter((item) => {
    const time = new Date(String(item.createdAt || '').replace(' ', 'T')).getTime()
    return Number.isFinite(time) ? time >= ninetyDaysAgo : false
  })
  return {
    total: recent.length,
    red: recent.filter((item) => riskMeta(item).tone === 'red').length,
    gray: recent.filter((item) => riskMeta(item).tone === 'gray' && !isNoHit(item)).length
  }
})

const timelineDots = computed(() => {
  const now = Date.now()
  const start = now - 90 * 24 * 60 * 60 * 1000
  return statsRecords.value
    .map((item) => {
      const time = new Date(String(item.createdAt || '').replace(' ', 'T')).getTime()
      if (!Number.isFinite(time) || time < start) return null
      const ratio = Math.min(1, Math.max(0, (time - start) / (now - start)))
      return {
        id: item.screeningId,
        left: Math.round(ratio * 100),
        tone: riskMeta(item).tone,
        title: `${shortDate(item.createdAt)} ${item.drugName || item.inputDrugName} · ${riskTagText(item)}`
      }
    })
    .filter(Boolean)
})

const axisLabels = computed(() => {
  const format = (offset) => {
    const date = new Date(Date.now() - offset * 24 * 60 * 60 * 1000)
    return `${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
  }
  return [format(90), format(60), format(30)]
})

const recentThree = computed(() => statsRecords.value.slice(0, 3))
const hasMore = computed(() => records.value.length < total.value)

function isHit(item) {
  return riskMeta(item).tone === 'red'
}

function isNoHit(item) {
  return isNoKnownMatch(item)
}

function tagClass(item) {
  if (isNoHit(item)) return 'tag--safe'
  const tone = riskMeta(item).tone
  if (tone === 'red') return 'tag--high'
  if (tone === 'orange' || tone === 'yellow') return 'tag--mid'
  return 'tag--unknown'
}

function tagText(item) {
  if (isNoHit(item)) return '未命中'
  const tone = riskMeta(item).tone
  if (tone === 'red') return `命中 ${item.matchedCount || 1}`
  if (tone === 'orange') return `交叉 ${item.matchedCount || 1}`
  if (tone === 'yellow') return '低风险'
  return '不可判定'
}

function dateInfo(index) {
  const current = formatDate(records.value[index]?.createdAt)
  const previous = index > 0 ? formatDate(records.value[index - 1]?.createdAt) : ''
  const [fullDay, time] = current.includes(' ') ? current.split(' ') : [current, '']
  const prevDay = previous.includes(' ') ? previous.split(' ')[0] : previous
  const day = fullDay.length >= 10 ? fullDay.slice(5) : fullDay
  return { day, time, showDate: fullDay !== prevDay }
}

async function loadPage() {
  if (!session.profileId) return
  loading.value = page.value === 1
  try {
    const data = await listScreenings(session.profileId, page.value, 10)
    const items = data?.items || []
    records.value = page.value === 1 ? items : [...records.value, ...items]
    total.value = data?.total || items.length
  } finally {
    loading.value = false
  }
}

async function loadSide() {
  if (!session.profileId) return
  const [pageData, allergyList, profileList] = await Promise.all([
    listScreenings(session.profileId, 1, 50),
    listAllergies(session.profileId),
    listProfiles()
  ])
  statsRecords.value = pageData?.items || []
  allergies.value = allergyList || []
  profiles.value = profileList || []
}

async function loadMedications({ reset = false, more = false } = {}) {
  if (!session.profileId) return
  if (reset) {
    medPage.value = 1
    medTotal.value = 0
    loadingMeds.value = true
  }
  if (more) {
    loadingMedMore.value = true
  }
  try {
    const data = await listMedications(session.profileId, medPage.value, 20)
    const items = data?.items || []
    medications.value = reset ? items : [...medications.value, ...items]
    medTotal.value = data?.total || items.length
  } finally {
    loadingMeds.value = false
    loadingMedMore.value = false
  }
}

async function loadReactions({ reset = false, more = false } = {}) {
  if (!session.profileId) return
  if (reset) {
    reactionPage.value = 1
    reactionTotal.value = 0
    loadingReactions.value = true
  }
  if (more) {
    loadingReactionMore.value = true
  }
  try {
    const data = await listReactions(session.profileId, reactionPage.value, 20)
    const items = data?.items || []
    reactions.value = reset ? items : [...reactions.value, ...items]
    reactionTotal.value = data?.total || items.length
  } finally {
    loadingReactions.value = false
    loadingReactionMore.value = false
  }
}

function loadMoreMedications() {
  if (loadingMedMore.value) return
  medPage.value += 1
  loadMedications({ more: true }).catch(() => {})
}

function loadMoreReactions() {
  if (loadingReactionMore.value) return
  reactionPage.value += 1
  loadReactions({ more: true }).catch(() => {})
}

function openMedication(record = null) {
  if (!session.profileId || !canEdit.value) return
  editingMedication.value = record
  medicationDrawer.value = true
}

function openReaction(record = null) {
  if (!session.profileId || !canEdit.value) return
  editingReaction.value = record
  reactionDrawer.value = true
}

async function onRecordsSaved() {
  await Promise.all([
    loadMedications({ reset: true }).catch(() => {}),
    loadReactions({ reset: true }).catch(() => {})
  ])
}

async function removeMedication(item) {
  try {
    await ElMessageBox.confirm(
      `删除「${item.drugName}」的用药记录？已记录的反应日志会保留，但不再关联这条用药。`,
      '删除用药记录',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteMedication(session.profileId, item.medicationId)
    ElMessage.success('已删除用药记录')
    await onRecordsSaved()
  } catch {
    /* 错误已由请求拦截器提示 */
  }
}

async function removeReaction(item) {
  try {
    await ElMessageBox.confirm(
      `删除 ${formatDate(item.occurredAt)} 的这条反应日志？删除后无法恢复。`,
      '删除反应日志',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteReaction(session.profileId, item.reactionId)
    ElMessage.success('已删除反应日志')
    await loadReactions({ reset: true })
  } catch {
    /* 错误已由请求拦截器提示 */
  }
}

function medStatusText(item) {
  return { CURRENT: '正在服用', COMPLETED: '已用完', STOPPED: '已停用' }[item.medicationStatus] || '状态未填'
}

function medStatusClass(item) {
  return item.medicationStatus === 'STOPPED' ? 'tag--mid' : 'tag--unknown'
}

function severityText(item) {
  return { LOW: '轻度', MEDIUM: '中度', HIGH: '重度', UNKNOWN: '程度未填' }[item.severityCode] || '程度未填'
}

function severityClass(item) {
  return {
    LOW: 'tag--safe',
    MEDIUM: 'tag--mid',
    HIGH: 'tag--high',
    UNKNOWN: 'tag--unknown'
  }[item.severityCode] || 'tag--unknown'
}

function sourceText(item) {
  return { USER: '本人', FAMILY: '家属', OTHER: '其他' }[item.reportSource] || '本人'
}

async function loadAll() {
  records.value = []
  page.value = 1
  total.value = 0
  medications.value = []
  reactions.value = []
  medPage.value = 1
  reactionPage.value = 1
  medTotal.value = 0
  reactionTotal.value = 0
  if (!session.profileId) {
    await loadSide().catch(() => {})
    return
  }
  try {
    await Promise.all([
      loadPage(),
      loadSide(),
      loadMedications({ reset: true }),
      loadReactions({ reset: true })
    ])
  } catch {
    /* 错误已由请求拦截器提示 */
  }
}

function loadMore() {
  if (loadingMore.value) return
  loadingMore.value = true
  page.value += 1
  loadPage().finally(() => {
    loadingMore.value = false
  })
}

async function copyClinic() {
  const line = (value) => value || '未记录'
  const allergyLines = allergies.value.length
    ? allergies.value.map(
        (item) =>
          `· ${item.allergenName}：${item.reactionDesc || '未记录反应'}；严重程度 ${item.severityCode || '未填'}；${item.recordStatus === 'CONFIRMED' ? '医生已确认' : '未确认'}`
      )
    : ['· 暂无过敏记录']
  const screeningLines = statsRecords.value.length
    ? statsRecords.value.slice(0, 10).map(
        (item) =>
          `· ${formatDate(item.createdAt)} ${line(item.drugName || item.inputDrugName)}：${riskTagText(item)}，命中 ${item.matchedCount || 0} 项`
      )
    : ['· 近 90 天暂无筛查记录']
  const medicationLines = medications.value.length
    ? medications.value.slice(0, 10).map(
        (item) =>
          `· ${item.drugName}${item.doseDesc ? ` ${item.doseDesc}` : ''}${item.frequencyDesc ? `，${item.frequencyDesc}` : ''}（${item.startDate || '日期未填'} 至 ${item.endDate || '未填'}，${medStatusText(item)}）`
      )
    : ['· 暂无用药记录']
  const reactionLines = reactions.value.length
    ? reactions.value.slice(0, 10).map(
        (item) =>
          `· ${formatDate(item.occurredAt)} ${item.drugName || '未关联药品'}：${item.symptomDesc}（${severityText(item)}）${item.outcomeDesc ? `；后续：${item.outcomeDesc}` : ''}`
      )
    : ['· 暂无反应日志']

  const text = [
    '复诊摘要',
    `档案：${profileName.value}`,
    '过敏史：',
    ...allergyLines,
    '近期筛查：',
    ...screeningLines,
    '用药记录：',
    ...medicationLines,
    '反应日志：',
    ...reactionLines,
    '说明：本摘要由筛查记录自动生成，不含身份信息；结论仅供复诊沟通参考，不构成诊断或处方建议。'
  ].join('\n')

  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('复诊摘要已复制')
  } catch {
    const area = document.createElement('textarea')
    area.value = text
    document.body.appendChild(area)
    area.select()
    document.execCommand('copy')
    document.body.removeChild(area)
    ElMessage.success('复诊摘要已复制')
  }
}

watch(() => session.profileId, loadAll)
onMounted(loadAll)
</script>

<style scoped>
.eyebrow {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 20px;
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.18em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.eyebrow::after {
  content: "";
  flex: 1;
  height: 1px;
  background: var(--line);
}

.rec-title {
  font-size: var(--t-h1);
}

.records-tools {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-top: 18px;
}

.ledger--block {
  margin-top: 26px;
  padding-top: 12px;
  border-top: 2px solid var(--ink);
}

.block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 4px;
}

.block-title {
  font-size: calc(1.0625rem * var(--fs-scale));
}

.block-count {
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.block-head__right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.view-toggle {
  display: inline-flex;
  border: 1px solid var(--line);
  border-radius: 2px;
  overflow: hidden;
}

.view-toggle__btn {
  padding: 4px 10px;
  border: none;
  background: var(--card);
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-3);
  cursor: pointer;
}

.view-toggle__btn + .view-toggle__btn {
  border-left: 1px solid var(--line);
}

.view-toggle__btn--on {
  background: var(--ink);
  color: var(--paper);
}

.block-empty,
.block-loading {
  padding: 14px 0;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

.rec-list {
  border-top: 1px solid var(--line);
}

.rec-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 0;
  border-bottom: 1px solid var(--line);
}

.rec-row--reaction {
  display: grid;
  grid-template-columns: 128px minmax(0, 1fr) auto;
}

.rec-row__time {
  padding-top: 2px;
  font-size: calc(11px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

.rec-row__main {
  flex: 1;
  min-width: 0;
}

.rec-row__title {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
}

.rec-row__title b {
  font-size: calc(14px * var(--fs-scale));
  font-weight: 600;
  overflow-wrap: anywhere;
}

.rec-row__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin-top: 5px;
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-2);
}

.rec-row__desc {
  margin-top: 4px;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink);
  overflow-wrap: anywhere;
}

.rec-row__note {
  margin-top: 4px;
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

.rec-row__ops {
  display: flex;
  flex: none;
  gap: 12px;
  padding-top: 2px;
}

.link-quiet--danger {
  color: var(--red);
}

@media (max-width: 767px) {
  .rec-row--reaction {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .rec-row__time {
    grid-column: 1 / -1;
  }
}

.records-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 32px;
  margin-top: 24px;
  align-items: start;
}

.ledger {
  min-width: 0;
}

.loglist {
  border-top: 2px solid var(--ink);
}

.logline {
  display: grid;
  grid-template-columns: 128px minmax(0, 1fr) 132px;
  gap: 20px;
  padding: 16px 0;
  border-bottom: 1px solid var(--line);
  align-items: start;
}

.logline__d {
  font-size: calc(11px * var(--fs-scale));
  line-height: 1.6;
  color: var(--ink-3);
}

.logline__d small {
  display: block;
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
  opacity: 0.8;
}

.logline__main {
  min-width: 0;
}

.logline__title {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
}

.logline__title b {
  font-size: calc(14.5px * var(--fs-scale));
  font-weight: 600;
  overflow-wrap: anywhere;
}

.logline__b {
  display: block;
  margin-top: 5px;
  max-width: 56em;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.75;
  color: var(--ink-2);
}

.logline__main .link-quiet {
  display: inline-block;
  margin-top: 6px;
  font-size: calc(11.5px * var(--fs-scale));
}

.logline__st {
  font-size: calc(10px * var(--fs-scale));
  line-height: 1.7;
  letter-spacing: 0.04em;
  color: var(--ink-3);
  text-align: right;
}

.logline--bad .logline__title b {
  color: var(--red-deep);
}

.logline--bad .logline__st {
  color: var(--red);
}

.load-more {
  display: block;
  width: 100%;
  height: 40px;
  margin-top: 16px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink-2);
  font-family: var(--f-mono);
  font-size: calc(11px * var(--fs-scale));
  letter-spacing: 0.08em;
  cursor: pointer;
}

.load-more:hover {
  border-color: var(--ink);
  color: var(--ink);
}

.section-foot {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  font-size: calc(10px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

/* ---------- 右侧 ---------- */
.records-side {
  display: flex;
  flex-direction: column;
  gap: 28px;
  min-width: 0;
}

.side-block {
  border-top: 2px solid var(--ink);
  padding-top: 12px;
}

.side-cap {
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.16em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.btn--solid {
  background: var(--ink);
  border-color: var(--ink);
  color: var(--paper);
}

.btn--solid:hover {
  background: var(--red-deep);
  border-color: var(--red-deep);
  color: var(--paper);
}

.side-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 4px;
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 1px;
  margin-top: 12px;
  border-top: 1px solid var(--line);
}

.stat {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 10px 0;
}

.stat strong {
  font-size: calc(1.6rem * var(--fs-scale));
  font-weight: 400;
  line-height: 1.1;
  color: var(--ink);
}

.stat strong.stat--bad {
  color: var(--red);
}

.stat strong.stat--muted {
  color: var(--ink-3);
}

.stat span {
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

.timeline {
  margin-top: 16px;
}

.timeline__track {
  position: relative;
  height: 2px;
  background: var(--line);
}

.tl-dot {
  position: absolute;
  top: -3px;
  width: 8px;
  height: 8px;
  transform: translateX(-50%);
  border: 1px solid var(--paper);
  border-radius: 50%;
  background: var(--unknown);
}

.tl-dot--red {
  background: var(--red);
}

.tl-dot--orange,
.tl-dot--yellow {
  background: var(--amber);
}

.tl-dot--gray {
  background: var(--unknown);
}

.timeline__axis {
  display: flex;
  justify-content: space-between;
  margin-top: 8px;
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.recent-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid var(--line);
  color: var(--ink);
}

.recent-row:hover {
  background: var(--paper-2);
}

.recent-row__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.recent-row__main strong {
  font-size: calc(12.5px * var(--fs-scale));
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.recent-row__main small {
  font-size: calc(10px * var(--fs-scale));
  color: var(--ink-3);
}

@media (max-width: 1023px) {
  .records-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .records-side {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 24px;
  }

  .records-side .side-block:last-child {
    grid-column: 1 / -1;
  }
}

@media (max-width: 767px) {
  .logline {
    grid-template-columns: 96px minmax(0, 1fr);
    row-gap: 6px;
  }

  .logline__st {
    grid-column: 2;
    text-align: left;
  }

  .records-side {
    grid-template-columns: minmax(0, 1fr);
  }

  .records-side .side-block:last-child {
    grid-column: auto;
  }
}
</style>
