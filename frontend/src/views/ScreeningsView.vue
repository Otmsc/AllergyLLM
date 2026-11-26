<template>
  <div>
    <h2 class="page-title">筛查记录</h2>
    <p class="page-desc">按健康档案查看历史筛查结果与规则依据快照。</p>

    <div class="section-card">
      <div class="toolbar">
        <el-select v-model="profileId" placeholder="选择健康档案" style="width: 260px" :loading="profileLoading" @change="load(1)">
          <el-option
            v-for="item in profiles"
            :key="item.profileId"
            :label="`${item.profileName}（${RELATION_LABEL[item.relationToOwner] || item.relationToOwner}）`"
            :value="item.profileId"
          />
        </el-select>
        <el-button @click="$router.push('/screen')">发起新筛查</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border style="width: 100%" @row-click="goDetail">
        <el-table-column label="筛查时间" min-width="170">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="药品" min-width="180">
          <template #default="{ row }">{{ row.drugName || row.inputDrugName }}</template>
        </el-table-column>
        <el-table-column label="匹配状态" width="130">
          <template #default="{ row }">
            <el-tag :type="MATCH_STATUS_TAG[row.matchStatus] || 'info'" size="small">
              {{ MATCH_STATUS_LABEL[row.matchStatus] || row.matchStatus }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="风险等级" width="110">
          <template #default="{ row }">
            <el-tag :type="RISK_TAG[row.riskLevel] || 'info'" size="small">
              {{ row.riskLevel === 'UNKNOWN' ? '未知' : SEVERITY_LABEL[row.riskLevel] || row.riskLevel }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="matchedCount" label="命中条数" width="100" />
        <el-table-column prop="resultSummary" label="结果摘要" min-width="260" show-overflow-tooltip />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click.stop="goDetail(row)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && profileId && !rows.length" description="该档案暂无筛查记录" :image-size="90" />
      <el-empty v-if="!profileId" description="请先选择健康档案" :image-size="90" />

      <div v-if="total > 0" style="display: flex; justify-content: flex-end; margin-top: 14px">
        <el-pagination
          layout="total, prev, pager, next"
          :total="total"
          :page-size="size"
          :current-page="page"
          @current-change="load"
        />
      </div>
    </div>

    <div class="disclaimer">
      历史结果保留当时的药品与依据快照，知识库后续更新不会改变历史记录；如需最新判定请重新筛查。
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listProfiles, listScreenings } from '../api'
import {
  MATCH_STATUS_LABEL,
  MATCH_STATUS_TAG,
  RELATION_LABEL,
  RISK_TAG,
  SEVERITY_LABEL,
  formatDateTime
} from '../utils/format'

const router = useRouter()
const profiles = ref([])
const profileId = ref(null)
const profileLoading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)

async function loadProfiles() {
  profileLoading.value = true
  try {
    profiles.value = await listProfiles()
    if (profiles.value.length) {
      profileId.value = profiles.value[0].profileId
      await load(1)
    }
  } finally {
    profileLoading.value = false
  }
}

async function load(pageNo = 1) {
  if (!profileId.value) return
  page.value = pageNo
  loading.value = true
  try {
    const data = await listScreenings(profileId.value, page.value, size.value)
    rows.value = data.items || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function goDetail(row) {
  router.push(`/screenings/${row.screeningId}`)
}

onMounted(loadProfiles)
</script>
