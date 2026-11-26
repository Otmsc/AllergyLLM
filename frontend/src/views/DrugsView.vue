<template>
  <div>
    <h2 class="page-title">药品查询</h2>
    <p class="page-desc">按通用名、商品名或别名检索药品，查看成分与知识来源。</p>

    <div class="section-card">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          placeholder="输入药品名称，如：阿莫西林 / 阿莫仙"
          clearable
          style="max-width: 360px"
          @keyup.enter="search(1)"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-button type="primary" :loading="loading" @click="search(1)">搜索</el-button>
      </div>

      <template v-if="searched">
        <el-table v-loading="loading" :data="rows" border style="width: 100%" @row-click="goDetail">
          <el-table-column prop="genericName" label="通用名称" min-width="160" />
          <el-table-column prop="brandName" label="商品名称" min-width="120">
            <template #default="{ row }">{{ row.brandName || '—' }}</template>
          </el-table-column>
          <el-table-column prop="manufacturer" label="生产企业" min-width="160">
            <template #default="{ row }">{{ row.manufacturer || '—' }}</template>
          </el-table-column>
          <el-table-column prop="dosageForm" label="剂型" width="100" />
          <el-table-column prop="strength" label="规格" width="110" />
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button text type="primary" @click.stop="goDetail(row)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!loading && !rows.length" description="未找到匹配药品，请更换关键词" :image-size="90" />
        <div v-if="total > 0" style="display: flex; justify-content: flex-end; margin-top: 14px">
          <el-pagination
            layout="total, prev, pager, next"
            :total="total"
            :page-size="size"
            :current-page="page"
            @current-change="search"
          />
        </div>
      </template>
      <el-empty v-else description="输入关键词开始检索" :image-size="90" />
    </div>

    <div class="disclaimer">
      药品信息来自本地知识库样例数据，仅用于课程设计演示；实际用药请以药品说明书和医生、药师意见为准。
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Search } from '@element-plus/icons-vue'
import { searchDrugs } from '../api'

const router = useRouter()
const route = useRoute()
const keyword = ref(route.query.keyword ? String(route.query.keyword) : '')
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const loading = ref(false)
const searched = ref(false)

async function search(pageNo = 1) {
  const kw = keyword.value.trim()
  if (!kw) {
    rows.value = []
    total.value = 0
    searched.value = false
    return
  }
  page.value = pageNo
  loading.value = true
  try {
    const data = await searchDrugs(kw, page.value, size.value)
    rows.value = data.items || []
    total.value = data.total || 0
    searched.value = true
  } finally {
    loading.value = false
  }
}

function goDetail(row) {
  router.push(`/drugs/${row.drugId}`)
}

onMounted(() => {
  if (keyword.value) {
    search(1)
  }
})
</script>
