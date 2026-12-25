<template>
  <div class="page summary-page">

    <header class="summary-actions no-print">
      <div>
        <h1 class="summary-title">复诊摘要</h1>
      </div>
      <div class="summary-actions__btns">
        <router-link class="btn btn--ghost btn--sm" to="/records?tab=plans">← 返回用药计划</router-link>
        <button class="btn btn--ghost btn--sm" type="button" :disabled="!summary" @click="printSummary">
          打印摘要
        </button>
        <button class="btn btn--primary btn--sm" type="button" :disabled="!summary" @click="downloadMarkdown">
          下载 Markdown
        </button>
      </div>
    </header>

    <div v-if="loading" class="sheet">
      <div class="skeleton">
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
        <div class="skeleton__line"></div>
      </div>
    </div>

    <div v-else-if="error" class="state">
      <h2 class="state__title">摘要加载失败</h2>
      <p class="state__text">{{ error }}</p>
      <div class="state__actions">
        <button class="btn btn--primary btn--sm" type="button" @click="load">重试</button>
      </div>
    </div>

    <article v-else-if="summary" class="summary-sheet">
      <header class="summary-head">
        <div>
          <p class="summary-head__cap mono">FOLLOW-UP SUMMARY</p>
          <h2>{{ summary.profileName }}</h2>
          <p class="tiny">
            档案关系：{{ relationText }} · 查看权限：{{ roleLabel(summary.permission) }} · 生成时间：
            {{ formatDateTimeText(summary.generatedAt) }}
          </p>
        </div>
        <div class="summary-head__stamp">
          <span>供就诊沟通参考</span>
          <small>非诊断证明</small>
        </div>
      </header>

      <div class="summary-stats">
        <div class="summary-stat">
          <span class="num">{{ summary.allergyTotal }}</span>
          <small>过敏记录（已确认 {{ summary.confirmedAllergyCount }}）</small>
        </div>
        <div class="summary-stat">
          <span class="num">{{ summary.activeMedicationCount }}</span>
          <small>当前用药</small>
        </div>
        <div class="summary-stat">
          <span class="num">{{ summary.activePlanCount }}</span>
          <small>进行中计划</small>
        </div>
        <div class="summary-stat">
          <span class="num">{{ summary.adherence?.adherenceRate ?? 0 }}%</span>
          <small>近 {{ summary.adherence?.days ?? 7 }} 天打卡依从率</small>
        </div>
      </div>

      <section class="summary-sec">
        <h2><span class="mono">01</span> 过敏史</h2>
        <div v-if="!summary.allergies?.length" class="summary-empty">暂无过敏记录。</div>
        <div v-else class="summary-table-wrap">
          <table class="summary-table">
            <thead>
              <tr>
                <th>过敏原</th>
                <th>反应表现</th>
                <th>严重程度</th>
                <th>记录状态</th>
                <th>来源</th>
                <th>日期</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in summary.allergies" :key="item.profileAllergyId">
                <td><b>{{ item.allergenName || '—' }}</b></td>
                <td>{{ item.reactionDesc || '未记录具体反应' }}</td>
                <td>{{ severityLabel(item.severityCode) }}</td>
                <td>
                  {{ RECORD_STATUS_TEXT[item.recordStatus] || item.recordStatus || '—' }}
                  <small v-if="item.recordStatus === 'RULED_OUT'" class="summary-muted">（不参与筛查）</small>
                </td>
                <td>{{ SOURCE_TYPE_TEXT[item.sourceType] || item.sourceType || '—' }}</td>
                <td class="mono">{{ item.confirmedDate || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="summary-sec">
        <h2><span class="mono">02</span> 当前用药</h2>
        <div v-if="!summary.activeMedications?.length" class="summary-empty">暂无正在服用的用药记录。</div>
        <div v-else class="summary-table-wrap">
          <table class="summary-table">
            <thead>
              <tr>
                <th>药品</th>
                <th>剂量</th>
                <th>频次</th>
                <th>开始日期</th>
                <th>结束日期</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in summary.activeMedications" :key="item.medicationId">
                <td><b>{{ item.drugName }}</b></td>
                <td>{{ item.doseDesc || '—' }}</td>
                <td>{{ item.frequencyDesc || '—' }}</td>
                <td class="mono">{{ item.startDate || '—' }}</td>
                <td class="mono">{{ item.endDate || '未填' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="summary-sec">
        <h2><span class="mono">03</span> 用药计划</h2>
        <div v-if="!summary.plans?.length" class="summary-empty">暂无用药计划。</div>
        <div v-else class="summary-table-wrap">
          <table class="summary-table">
            <thead>
              <tr>
                <th>药品</th>
                <th>剂量</th>
                <th>每日时间点</th>
                <th>起止日期</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in summary.plans" :key="item.planId">
                <td><b>{{ item.drugName }}</b></td>
                <td>{{ item.doseDesc || '—' }}</td>
                <td class="mono">{{ (item.scheduleTimes || []).join(' / ') || '—' }}</td>
                <td class="mono">{{ item.startDate }} 至 {{ item.endDate || '长期' }}</td>
                <td>{{ planStatusText(item.planStatus) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="summary-sec">
        <h2><span class="mono">04</span> 近 7 天用药打卡</h2>
        <p class="tiny">
          应服 {{ summary.adherence?.planned ?? 0 }} 个时间点，已服 {{ summary.adherence?.taken ?? 0 }}，跳过
          {{ summary.adherence?.skipped ?? 0 }}，未打卡 {{ summary.adherence?.missed ?? 0 }}，待服
          {{ summary.adherence?.pending ?? 0 }}。
        </p>
        <div v-if="!summary.adherence?.items?.length" class="summary-empty">暂无打卡数据。</div>
        <div v-else class="summary-table-wrap">
          <table class="summary-table">
            <thead>
              <tr>
                <th>日期</th>
                <th>应服</th>
                <th>已服</th>
                <th>跳过</th>
                <th>未打卡</th>
                <th>待服</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="day in summary.adherence.items" :key="day.date">
                <td class="mono">{{ day.date }}</td>
                <td>{{ day.planned }}</td>
                <td>{{ day.taken }}</td>
                <td>{{ day.skipped }}</td>
                <td>{{ day.missed }}</td>
                <td>{{ day.pending }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="summary-sec">
        <h2><span class="mono">05</span> 最近筛查</h2>
        <div v-if="!summary.recentScreenings?.length" class="summary-empty">暂无筛查记录。</div>
        <div v-else class="summary-table-wrap">
          <table class="summary-table">
            <thead>
              <tr>
                <th>时间</th>
                <th>药品</th>
                <th>结论</th>
                <th>命中条数</th>
                <th>说明</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in summary.recentScreenings" :key="item.screeningId">
                <td class="mono">{{ formatDateTimeText(item.createdAt) }}</td>
                <td>
                  <router-link v-if="item.screeningId" class="link-quiet" :to="`/result/${item.screeningId}`">
                    {{ item.drugName || '—' }}
                  </router-link>
                  <span v-else>{{ item.drugName || '—' }}</span>
                </td>
                <td>{{ screeningConclusion(item) }}</td>
                <td>{{ item.matchedCount ?? 0 }}</td>
                <td>{{ item.resultSummary || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="summary-sec">
        <h2><span class="mono">06</span> 近期反应</h2>
        <div v-if="!summary.recentReactions?.length" class="summary-empty">暂无反应记录。</div>
        <div v-else class="summary-table-wrap">
          <table class="summary-table">
            <thead>
              <tr>
                <th>发生时间</th>
                <th>药品</th>
                <th>症状描述</th>
                <th>严重程度</th>
                <th>转归</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in summary.recentReactions" :key="item.reactionId">
                <td class="mono">{{ formatDateTimeText(item.occurredAt) }}</td>
                <td>{{ item.drugName || '未关联药品' }}</td>
                <td>{{ item.symptomDesc }}</td>
                <td>{{ severityLabel(item.severityCode) }}</td>
                <td>{{ item.outcomeDesc || '未记录' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <footer class="summary-foot">
        <b>说明：</b>{{ summary.disclaimer }}
      </footer>
    </article>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getFollowUpSummary, listProfiles } from '../api'
import { session } from '../stores/session'
import {
  buildFollowUpMarkdown,
  downloadTextFile,
  formatDateTimeText,
  planStatusText,
  roleLabel
} from '../utils/care'
import {
  RECORD_STATUS_TEXT,
  RISK_META,
  SOURCE_TYPE_TEXT,
  severityMeta
} from '../utils/risk'

const loading = ref(false)
const error = ref('')
const summary = ref(null)
const profiles = ref([])

const profileId = computed(() => session.profileId)
const matchedProfile = computed(
  () => profiles.value.find((item) => item.profileId === profileId.value) || null
)
const relationText = computed(() => {
  const value = summary.value?.relationToOwner || matchedProfile.value?.relationToOwner
  const map = { SELF: '本人', PARENT: '父母', CHILD: '子女', SPOUSE: '配偶', OTHER: '其他' }
  return map[value] || value || '—'
})

function severityLabel(code) {
  return severityMeta(code).label
}

function screeningConclusion(item) {
  if (!item) return '—'
  if (item.matchStatus === 'MATCHED') {
    return RISK_META[item.riskLevel]?.label || item.riskLevel || '命中规则'
  }
  if (item.matchStatus === 'NO_KNOWN_MATCH') return '未命中已知规则'
  if (item.matchStatus === 'AMBIGUOUS') return '药品存在歧义'
  if (item.matchStatus === 'NOT_FOUND') return '未找到药品'
  if (item.matchStatus === 'INCOMPLETE') return '成分数据缺失，未完成'
  return item.matchStatus || '—'
}

async function load() {
  if (!profileId.value) {
    error.value = '请先选择一份健康档案。'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const [profileList, data] = await Promise.all([
      listProfiles().catch(() => []),
      getFollowUpSummary(profileId.value)
    ])
    profiles.value = profileList || []
    summary.value = data || null
  } catch (err) {
    error.value = err?.response?.data?.message || '无法读取复诊摘要，请稍后重试。'
  } finally {
    loading.value = false
  }
}

function printSummary() {
  window.print()
}

function downloadMarkdown() {
  if (!summary.value) return
  const markdown = buildFollowUpMarkdown(summary.value)
  const safeName = String(summary.value.profileName || '档案').replace(/[\\/:*?"<>|]/g, '_')
  downloadTextFile(`复诊摘要-${safeName}.md`, markdown, 'text/markdown;charset=utf-8')
  ElMessage.success('复诊摘要已下载')
}

watch(
  () => session.profileId,
  () => load()
)

onMounted(load)
</script>

<style scoped>
.summary-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 18px;
}

.summary-title {
  margin: 0 0 6px;
  font-family: var(--f-display);
  font-size: var(--t-h1);
  font-weight: 600;
}

.summary-actions__btns {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.summary-sheet {
  border: 1px solid var(--line-2);
  border-radius: 3px;
  background: var(--card);
  padding: 26px 28px;
}

.summary-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 16px;
  border-bottom: 2px solid var(--ink);
}

.summary-head__cap {
  margin: 0 0 6px;
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.18em;
  color: var(--ink-3);
}

.summary-head h2 {
  margin: 0 0 6px;
  font-family: var(--f-display);
  font-size: calc(1.55rem * var(--fs-scale));
}

.summary-head__stamp {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 8px 12px;
  border: 1px solid var(--red);
  border-radius: 2px;
  color: var(--red-deep);
  font-size: calc(12px * var(--fs-scale));
  line-height: 1.4;
  transform: rotate(-2deg);
  white-space: nowrap;
}

.summary-head__stamp small {
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.08em;
}

.summary-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin: 16px 0 8px;
}

.summary-stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  border: 1px solid var(--line);
  border-radius: 2px;
  background: var(--paper);
}

.summary-stat .num {
  font-size: calc(1.45rem * var(--fs-scale));
  color: var(--ink);
}

.summary-stat small {
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-3);
}

.summary-sec {
  margin-top: 22px;
}

.summary-sec h2 {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0 0 10px;
  padding-bottom: 6px;
  border-bottom: 1px solid var(--line);
  font-size: calc(1.02rem * var(--fs-scale));
  font-weight: 600;
}

.summary-sec h2 .mono {
  color: var(--ink-3);
  font-size: calc(11px * var(--fs-scale));
  letter-spacing: 0.08em;
}

.summary-empty {
  font-size: calc(12.5px * var(--fs-scale));
  color: var(--ink-3);
}

.summary-table-wrap {
  overflow-x: auto;
}

.summary-table {
  width: 100%;
  border-collapse: collapse;
  font-size: calc(12.5px * var(--fs-scale));
  line-height: 1.65;
}

.summary-table th,
.summary-table td {
  padding: 7px 8px;
  border-bottom: 1px solid var(--line);
  text-align: left;
  vertical-align: top;
}

.summary-table th {
  font-size: calc(11px * var(--fs-scale));
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--ink-3);
  white-space: nowrap;
}

.summary-muted {
  color: var(--ink-3);
}

.summary-foot {
  margin-top: 22px;
  padding-top: 12px;
  border-top: 1px dashed var(--line-2);
  font-size: calc(11.5px * var(--fs-scale));
  line-height: 1.7;
  color: var(--ink-3);
}

@media (max-width: 720px) {
  .summary-sheet {
    padding: 18px 14px;
  }

  .summary-stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .summary-head {
    flex-direction: column;
  }
}

@media print {
  :global(.nav),
  :global(.tabbar),
  :global(.spectrum-strip),
  :global(.nav-restore) {
    display: none !important;
  }

  :global(.main) {
    padding: 0 !important;
  }

  .no-print,
  .summary-actions {
    display: none !important;
  }

  .summary-page {
    padding: 0 !important;
    max-width: none !important;
  }

  .summary-sheet {
    border: 0;
    padding: 0;
  }

  .summary-sec {
    break-inside: avoid;
  }
}
</style>
