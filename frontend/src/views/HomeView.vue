<template>
  <div>
    <div class="section-card home-hero">
      <div>
        <h2>你好，{{ auth.user?.username || '用户' }}</h2>
        <p class="sub">
          当前可访问健康档案 <strong>{{ profileCount }}</strong> 个。
          建议先完善档案与过敏记录，再对候选药品发起筛查。
        </p>
        <div style="display: flex; gap: 10px; flex-wrap: wrap; margin-top: 8px">
          <el-button type="primary" @click="$router.push('/screen')">立即发起筛查</el-button>
          <el-button @click="$router.push('/profiles')">管理健康档案</el-button>
        </div>
      </div>
      <img src="/ai-assistant.png" alt="AI 助手小医仙" class="home-hero-img" />
    </div>

    <div class="quick-grid" style="margin-bottom: 18px">
      <div v-for="item in quickActions" :key="item.path" class="quick-card" @click="$router.push(item.path)">
        <div class="quick-icon">
          <el-icon><component :is="item.icon" /></el-icon>
        </div>
        <strong>{{ item.title }}</strong>
        <p class="muted" style="margin: 4px 0 0">{{ item.desc }}</p>
      </div>
    </div>

    <div class="section-card">
      <div class="ai-panel">
        <img src="/ai-assistant.png" alt="AI 助手小医仙" />
        <div style="flex: 1">
          <div style="font-weight: 700; margin-bottom: 4px">AI 助手 · 小医仙</div>
          <div class="sub">
            AI 仅对规则结果提供通俗解释与就医提醒，不参与风险等级判定，也不给出具体用药剂量。
            解释功能将在后续阶段接入。
          </div>
        </div>
        <el-button text type="primary" @click="$router.push('/assistant')">了解更多</el-button>
      </div>
    </div>

    <div class="disclaimer">
      风险等级由规则引擎依据已审核（APPROVED）规则计算：命中多条时取最高级别；未命中已知规则会显示为“未知”，
      不代表确认安全。本平台结果不构成诊断或用药建议。
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { auth } from '../stores/auth'
import { listProfiles } from '../api'

const profileCount = ref(0)

const quickActions = [
  { path: '/profiles', title: '健康档案', desc: '本人与家属档案、过敏记录维护', icon: 'User' },
  { path: '/drugs', title: '药品查询', desc: '按通用名、商品名或别名检索', icon: 'Search' },
  { path: '/screen', title: '发起筛查', desc: '选择档案与药品，生成可追溯结果', icon: 'FirstAidKit' },
  { path: '/screenings', title: '筛查记录', desc: '查看历史结果与规则依据快照', icon: 'Document' }
]

onMounted(async () => {
  try {
    const profiles = await listProfiles()
    profileCount.value = profiles.length
  } catch {
    profileCount.value = 0
  }
})
</script>

<style scoped>
.home-hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  background: linear-gradient(135deg, #f2fbf8, #ffffff 60%);
}

.home-hero h2 {
  margin: 0 0 6px;
  font-size: 24px;
}

.home-hero-img {
  width: 132px;
  height: 132px;
  object-fit: cover;
  border-radius: 20px;
  border: 1px solid var(--card-border);
  background: #fff;
}

@media (max-width: 700px) {
  .home-hero-img {
    display: none;
  }
}
</style>
