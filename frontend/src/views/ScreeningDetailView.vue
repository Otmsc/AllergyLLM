<template>
  <div v-loading="loading">
    <div class="section-head">
      <div>
        <h2 class="page-title">筛查结果</h2>
        <p class="page-desc">结果由规则引擎生成，AI 解释不参与风险判定。</p>
      </div>
      <div style="display: flex; gap: 8px">
        <el-button @click="$router.push('/screen')">再次筛查</el-button>
        <el-button @click="$router.push('/screenings')">筛查记录</el-button>
      </div>
    </div>

    <template v-if="screening.screeningId">
      <div class="risk-banner" :class="RISK_CLASS[screening.riskLevel] || 'risk-unknown'">
        <div class="risk-title">{{ RISK_TEXT[screening.riskLevel] || '风险未知' }}</div>
        <div class="risk-sub">{{ screening.resultSummary }}</div>
        <div class="risk-meta">
          <span>档案：{{ screening.profileName }}</span>
          <span>药品：{{ screening.drugName || screening.inputDrugName }}</span>
          <span>命中规则：{{ screening.matchedCount }} 条</span>
          <span>筛查时间：{{ formatDateTime(screening.createdAt) }}</span>
        </div>
      </div>

      <div class="section-card">
        <div class="section-head"><h3>筛查信息</h3></div>
        <div class="detail-grid">
          <div class="detail-item">
            <div class="label">匹配状态</div>
            <div class="value">
              <el-tag :type="MATCH_STATUS_TAG[screening.matchStatus] || 'info'" size="small">
                {{ MATCH_STATUS_LABEL[screening.matchStatus] || screening.matchStatus }}
              </el-tag>
            </div>
          </div>
          <div class="detail-item"><div class="label">输入药品名</div><div class="value">{{ screening.inputDrugName }}</div></div>
          <div class="detail-item"><div class="label">标准药品名</div><div class="value">{{ screening.drugName || '—' }}</div></div>
          <div class="detail-item"><div class="label">生产企业</div><div class="value">{{ screening.manufacturer || '—' }}</div></div>
          <div class="detail-item"><div class="label">规格</div><div class="value">{{ screening.strength || '—' }}</div></div>
          <div class="detail-item"><div class="label">说明书版本</div><div class="value">{{ screening.labelVersion || '—' }}</div></div>
        </div>
      </div>

      <div v-if="screening.matchStatus === 'AMBIGUOUS'" class="section-card">
        <div class="section-head"><h3>请确认具体药品</h3></div>
        <el-alert
          type="warning"
          :closable="false"
          show-icon
          title="检测到多个同名药品，请选择具体药品后重新筛查"
          style="margin-bottom: 12px"
        />
        <el-table :data="screening.candidates" border>
          <el-table-column prop="genericName" label="通用名称" min-width="160" />
          <el-table-column prop="brandName" label="商品名称" min-width="130">
            <template #default="{ row }">{{ row.brandName || '—' }}</template>
          </el-table-column>
          <el-table-column prop="manufacturer" label="生产企业" min-width="160">
            <template #default="{ row }">{{ row.manufacturer || '—' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="120">
            <template #default="{ row }">
              <el-button text type="primary" @click="rescreen(row)">使用该药品</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="section-card">
        <div class="section-head"><h3>匹配明细</h3></div>
        <el-table v-if="screening.details && screening.details.length" :data="screening.details" border>
          <el-table-column prop="ingredientName" label="成分" min-width="130">
            <template #default="{ row }">{{ row.ingredientName || '—' }}</template>
          </el-table-column>
          <el-table-column label="角色" width="100">
            <template #default="{ row }">
              <span v-if="row.ingredientRole === 'ACTIVE'">有效成分</span>
              <span v-else-if="row.ingredientRole === 'EXCIPIENT'">辅料</span>
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column prop="allergenName" label="过敏原" min-width="120">
            <template #default="{ row }">{{ row.allergenName || '—' }}</template>
          </el-table-column>
          <el-table-column prop="allergyRecord" label="个人过敏记录" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">{{ row.allergyRecord || '—' }}</template>
          </el-table-column>
          <el-table-column label="匹配类型" width="110">
            <template #default="{ row }">{{ MATCH_TYPE_LABEL[row.matchType] || row.matchType || '—' }}</template>
          </el-table-column>
          <el-table-column prop="matchBasis" label="规则依据" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">{{ row.matchBasis || row.reason || '—' }}</template>
          </el-table-column>
          <el-table-column prop="sourceTitle" label="来源" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">{{ row.sourceTitle || '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="DETAIL_STATUS_TAG[row.matchStatus] || 'info'" size="small">
                {{ DETAIL_STATUS_LABEL[row.matchStatus] || row.matchStatus }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
        <el-alert v-else type="info" :closable="false" show-icon title="本次筛查无可展示的比对明细" />
      </div>

      <div class="section-card" style="border-style: dashed; background: #fbfefd">
        <div class="ai-panel">
          <img src="/ai-assistant.png" alt="AI 助手小医仙" />
          <div style="flex: 1">
            <div style="font-weight: 700; margin-bottom: 4px">AI 辅助解释（不构成诊断）</div>
            <div class="sub">
              AI 解释将基于本次规则结果生成通俗说明与就医提醒，不改变上方风险等级与明细。
              该能力将在阶段 5 接入；当前可先依据上方规则依据咨询医生或药师。
            </div>
          </div>
          <el-button disabled>生成解释（阶段 5）</el-button>
        </div>
      </div>

      <div class="disclaimer">
        未命中已知规则不代表确认安全，请咨询医生或药师。如出现呼吸困难、面唇肿胀等严重症状，请立即就医。
      </div>
    </template>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getScreening } from '../api'
import {
  DETAIL_STATUS_LABEL,
  DETAIL_STATUS_TAG,
  MATCH_STATUS_LABEL,
  MATCH_STATUS_TAG,
  MATCH_TYPE_LABEL,
  RISK_CLASS,
  RISK_TEXT,
  formatDateTime
} from '../utils/format'

const route = useRoute()
const router = useRouter()
const screeningId = Number(route.params.id)
const loading = ref(false)
const screening = ref({})

async function load() {
  loading.value = true
  try {
    screening.value = await getScreening(screeningId)
  } finally {
    loading.value = false
  }
}

function rescreen(candidate) {
  router.push({
    path: '/screen',
    query: { profileId: screening.value.profileId, drugId: candidate.drugId, drugName: candidate.genericName }
  })
}

onMounted(load)
</script>
