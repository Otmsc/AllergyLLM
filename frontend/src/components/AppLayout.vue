<template>
  <div class="app-shell">
    <header class="app-header">
      <div class="brand" @click="$router.push('/')">
        <div class="brand-logo">药</div>
        <div>
          <div class="brand-name">药安筛查</div>
          <div class="brand-sub">药物过敏风险智能筛查平台</div>
        </div>
      </div>
      <nav class="nav">
        <router-link v-for="item in menu" :key="item.path" :to="item.path" class="nav-item">
          {{ item.label }}
        </router-link>
      </nav>
      <el-dropdown @command="onCommand">
        <span class="user-chip">
          <el-icon><UserFilled /></el-icon>
          {{ auth.user?.username || '用户' }}
        </span>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item disabled>{{ auth.user?.roleCode === 'ADMIN' ? '管理员' : '普通用户' }}</el-dropdown-item>
            <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </header>
    <main class="app-main">
      <router-view />
    </main>
    <footer class="app-footer">
      本平台结果基于知识库规则匹配，仅供辅助参考，不构成诊断或用药建议。如有不适请及时就医。
    </footer>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { auth, clearAuth } from '../stores/auth'

const router = useRouter()
const menu = [
  { path: '/', label: '首页' },
  { path: '/profiles', label: '健康档案' },
  { path: '/drugs', label: '药品查询' },
  { path: '/screen', label: '发起筛查' },
  { path: '/screenings', label: '筛查记录' },
  { path: '/assistant', label: 'AI 助手' }
]

async function onCommand(command) {
  if (command !== 'logout') return
  try {
    await ElMessageBox.confirm('确定要退出登录吗？', '提示', { type: 'warning' })
    clearAuth()
    router.push('/login')
  } catch {
    /* 用户取消 */
  }
}
</script>
