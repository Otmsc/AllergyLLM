<template>
  <div class="page page--wide">
    <p class="admin-eyebrow">Admin / Overview</p>
    <h1 class="admin-title">管理端 <em>数据概览</em></h1>
    <p class="admin-sub">
      统计直接读取当前数据库。规则只有审核为 APPROVED 后才会参与用户端药物过敏筛查。
    </p>

    <div v-if="loading" class="admin-empty">正在加载统计数据…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>

    <template v-else>
      <div class="stat-grid">
        <div v-for="item in cards" :key="item.key" class="stat-cell" :class="{ 'stat-cell--accent': item.accent }">
          <p class="stat-cell__label">{{ item.label }}</p>
          <p class="stat-cell__value">{{ format(item.value) }}</p>
          <p class="stat-cell__note">{{ item.note }}</p>
        </div>
      </div>

      <div class="admin-chart-grid">
        <AdminStatPie title="规则审核分布" subtitle="仅 APPROVED 规则参与筛查" :items="rulePieItems" />
        <AdminStatPie title="筛查风险分布" subtitle="按筛查记录风险级别统计" :items="riskPieItems" />
        <AdminStatPie title="用户账号状态" subtitle="启用与停用账号占比" :items="userPieItems" />
      </div>

      <div class="admin-link-grid">
        <router-link v-for="link in links" :key="link.path" class="admin-link" :to="link.path">
          <p class="admin-link__title">{{ link.title }}</p>
          <p class="admin-link__desc">{{ link.desc }}</p>
        </router-link>
      </div>

      <p class="admin-note">
        当前待审核规则 {{ format(stats.pendingRuleCount) }} 条；未审核规则不会进入筛查结果。
      </p>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { adminGetStats } from '../../api'
import AdminStatPie from '../../components/AdminStatPie.vue'

const stats = ref({
  userCount: 0,
  activeUserCount: 0,
  profileCount: 0,
  drugCount: 0,
  ingredientCount: 0,
  allergenCount: 0,
  pendingRuleCount: 0,
  approvedRuleCount: 0,
  rejectedRuleCount: 0,
  screeningCount: 0,
  highRiskScreeningCount: 0,
  mediumRiskScreeningCount: 0,
  lowRiskScreeningCount: 0,
  unknownRiskScreeningCount: 0
})
const loading = ref(true)
const error = ref('')

const cards = computed(() => [
  { key: 'users', label: '用户总数', value: stats.value.userCount, note: `启用 ${format(stats.value.activeUserCount)} 个` },
  { key: 'profiles', label: '健康档案', value: stats.value.profileCount, note: '含本人与家属档案' },
  { key: 'drugs', label: '药品', value: stats.value.drugCount, note: '本地药库' },
  { key: 'ingredients', label: '成分', value: stats.value.ingredientCount, note: '有效成分与辅料' },
  { key: 'allergens', label: '过敏原', value: stats.value.allergenCount, note: '标准过敏原' },
  { key: 'pending', label: '待审核规则', value: stats.value.pendingRuleCount, note: '不参与筛查', accent: true },
  { key: 'approved', label: '已通过规则', value: stats.value.approvedRuleCount, note: '参与筛查' },
  { key: 'screenings', label: '筛查记录', value: stats.value.screeningCount, note: '全部用户' },
  { key: 'high', label: '高风险筛查', value: stats.value.highRiskScreeningCount, note: 'risk_level=HIGH', accent: true }
])

// 与 BLISTER 设计令牌一致的风险配色
const COLORS = { high: '#B32E24', amber: '#A96F16', safe: '#2F4B3F', unknown: '#8A8477' }

const rulePieItems = computed(() => [
  { name: '待审核', value: stats.value.pendingRuleCount, color: COLORS.amber },
  { name: '已通过', value: stats.value.approvedRuleCount, color: COLORS.safe },
  { name: '已驳回', value: stats.value.rejectedRuleCount, color: COLORS.high }
])

const riskPieItems = computed(() => [
  { name: '高风险', value: stats.value.highRiskScreeningCount, color: COLORS.high },
  { name: '中风险', value: stats.value.mediumRiskScreeningCount, color: COLORS.amber },
  { name: '低风险', value: stats.value.lowRiskScreeningCount, color: COLORS.safe },
  { name: '未知', value: stats.value.unknownRiskScreeningCount, color: COLORS.unknown }
])

const userPieItems = computed(() => [
  { name: '启用', value: stats.value.activeUserCount, color: COLORS.safe },
  {
    name: '停用',
    value: Math.max(stats.value.userCount - stats.value.activeUserCount, 0),
    color: COLORS.unknown
  }
])

const links = [
  { path: '/admin/users', title: '用户管理', desc: '查看账号、启用或停用用户。' },
  { path: '/admin/drugs', title: '药品与成分', desc: '新增药品、维护药品与成分的关联。' },
  { path: '/admin/rules', title: '规则审核', desc: '新建成分-过敏原规则并审核。' },
  { path: '/admin/medications', title: '用药记录', desc: '跨档案查看用药与反应记录。' },
  { path: '/admin/reference', title: '基础数据', desc: '查看成分与过敏原标准数据。' }
]

function format(value) {
  return Number(value || 0).toLocaleString('zh-CN')
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    stats.value = (await adminGetStats()) || stats.value
  } catch (e) {
    error.value = e?.response?.data?.message || '统计加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>
