<template>
  <div v-loading="loading">
    <div class="section-head">
      <div>
        <h2 class="page-title">{{ drug.genericName || '药品详情' }}</h2>
        <p class="page-desc">{{ drug.brandName ? `商品名：${drug.brandName}` : '未收录商品名' }}</p>
      </div>
      <div style="display: flex; gap: 8px">
        <el-button @click="$router.push('/drugs')">返回查询</el-button>
        <el-button type="primary" @click="openScreen">用该药筛查</el-button>
      </div>
    </div>

    <div class="section-card">
      <div class="detail-grid">
        <div class="detail-item"><div class="label">生产企业</div><div class="value">{{ drug.manufacturer || '—' }}</div></div>
        <div class="detail-item"><div class="label">批准文号</div><div class="value">{{ drug.approvalNo || '—' }}</div></div>
        <div class="detail-item"><div class="label">剂型</div><div class="value">{{ drug.dosageForm || '—' }}</div></div>
        <div class="detail-item"><div class="label">规格</div><div class="value">{{ drug.strength || '—' }}</div></div>
        <div class="detail-item"><div class="label">说明书版本</div><div class="value">{{ drug.labelVersion || '—' }}</div></div>
        <div class="detail-item"><div class="label">地区</div><div class="value">{{ drug.regionCode || '—' }}</div></div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-head"><h3>成分信息</h3></div>
      <el-table v-if="drug.ingredients && drug.ingredients.length" :data="drug.ingredients" border>
        <el-table-column prop="name" label="成分" min-width="150" />
        <el-table-column prop="englishName" label="英文名" min-width="140">
          <template #default="{ row }">{{ row.englishName || '—' }}</template>
        </el-table-column>
        <el-table-column label="角色" width="110">
          <template #default="{ row }">
            <el-tag :type="row.role === 'ACTIVE' ? 'success' : 'info'" size="small">
              {{ row.role === 'ACTIVE' ? '有效成分' : '辅料' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="contentDesc" label="含量/配比" width="140">
          <template #default="{ row }">{{ row.contentDesc || '—' }}</template>
        </el-table-column>
      </el-table>
      <el-alert v-else type="warning" :closable="false" show-icon title="该药品暂无成分数据，无法完成规则筛查" />
    </div>

    <div class="section-card">
      <div class="section-head"><h3>知识来源</h3></div>
      <el-table v-if="drug.sources && drug.sources.length" :data="drug.sources" border>
        <el-table-column prop="documentTitle" label="文件标题" min-width="200">
          <template #default="{ row }">{{ row.documentTitle || row.sourceName }}</template>
        </el-table-column>
        <el-table-column prop="publisher" label="发布机构" min-width="150">
          <template #default="{ row }">{{ row.publisher || '—' }}</template>
        </el-table-column>
        <el-table-column label="来源类型" width="140">
          <template #default="{ row }">{{ sourceTypeLabel(row.sourceType) }}</template>
        </el-table-column>
        <el-table-column prop="documentNo" label="文件编号" width="150">
          <template #default="{ row }">{{ row.documentNo || '—' }}</template>
        </el-table-column>
        <el-table-column label="核验状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.verifiedStatus === 'VERIFIED' ? 'success' : 'info'" size="small">
              {{ row.verifiedStatus === 'VERIFIED' ? '已核验' : '待核验' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else description="暂无来源信息" :image-size="80" />
    </div>

    <el-dialog v-model="screenVisible" title="选择筛查档案" width="440px">
      <el-select v-model="selectedProfileId" placeholder="请选择健康档案" style="width: 100%">
        <el-option
          v-for="item in profiles"
          :key="item.profileId"
          :label="`${item.profileName}（${RELATION_LABEL[item.relationToOwner] || item.relationToOwner}）`"
          :value="item.profileId"
        />
      </el-select>
      <template #footer>
        <el-button @click="screenVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!selectedProfileId" @click="goScreen">开始筛查</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getDrug, listProfiles } from '../api'
import { RELATION_LABEL } from '../utils/format'

const route = useRoute()
const router = useRouter()
const drugId = Number(route.params.id)
const loading = ref(false)
const drug = ref({})
const profiles = ref([])
const screenVisible = ref(false)
const selectedProfileId = ref(null)

const SOURCE_TYPE = {
  REGULATORY_LABEL: '监管说明书',
  OFFICIAL_DATABASE: '官方数据库',
  PUBLIC_DATABASE: '公开数据库',
  MANUAL_REVIEW: '人工审核',
  OTHER: '其他'
}

function sourceTypeLabel(code) {
  return SOURCE_TYPE[code] || code || '—'
}

async function load() {
  loading.value = true
  try {
    drug.value = await getDrug(drugId)
  } finally {
    loading.value = false
  }
}

async function openScreen() {
  if (!profiles.value.length) {
    profiles.value = await listProfiles()
  }
  screenVisible.value = true
}

function goScreen() {
  router.push({
    path: '/screen',
    query: { profileId: selectedProfileId.value, drugId, drugName: drug.value.genericName }
  })
}

onMounted(load)
</script>
