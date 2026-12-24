<template>
  <div class="page page--wide">
    <p class="admin-eyebrow">Admin / Users</p>
    <h1 class="admin-title">用户 <em>账号管理</em></h1>

    <form class="admin-toolbar" @submit.prevent="applyFilter">
      <div class="field">
        <label class="field__label" for="user-keyword">用户名 / 手机号 / 邮箱</label>
        <input id="user-keyword" v-model.trim="keyword" class="input" type="search" placeholder="输入关键词" />
      </div>
      <div class="field">
        <label class="field__label" for="user-role">角色</label>
        <select id="user-role" v-model="roleCode" class="input">
          <option value="">全部</option>
          <option value="ADMIN">管理员</option>
          <option value="USER">普通用户</option>
        </select>
      </div>
      <div class="field">
        <label class="field__label" for="user-status">状态</label>
        <select id="user-status" v-model="accountStatus" class="input">
          <option value="">全部</option>
          <option :value="1">启用</option>
          <option :value="0">停用</option>
        </select>
      </div>
      <div class="admin-toolbar__spacer" />
      <button class="btn btn--ghost btn--sm" type="button" :disabled="loading" @click="reset">重置</button>
    </form>

    <div v-if="loading" class="admin-empty">正在加载用户…</div>
    <div v-else-if="error" class="admin-empty">{{ error }}</div>
    <div v-else-if="!rows.length" class="admin-empty">没有符合条件的用户。</div>

    <template v-else>
      <p class="admin-note">共 {{ total }} 个账号 · 第 {{ page }} / {{ totalPages }} 页</p>
      <div class="admin-table">
        <div class="admin-row admin-row--head" :style="gridStyle">
          <span>用户名</span>
          <span>角色</span>
          <span>联系方式</span>
          <span>状态</span>
          <span>最近登录</span>
          <span>操作</span>
        </div>
        <div v-for="user in rows" :key="user.userId" class="admin-row" :style="gridStyle">
          <span>
            <span class="admin-row__main">{{ user.username }}</span>
            <span class="admin-row__sub mono">#{{ user.userId }}</span>
          </span>
          <span>
            <span class="tag" :class="user.roleCode === 'ADMIN' ? 'tag--pending' : 'tag--off'">
              {{ roleLabel(user.roleCode) }}
            </span>
          </span>
          <span>
            <span class="admin-row__main">{{ user.phone || '—' }}</span>
            <span class="admin-row__sub">{{ user.email || '未填写邮箱' }}</span>
          </span>
          <span>
            <span class="tag" :class="user.accountStatus === 1 ? 'tag--ok' : 'tag--off'">
              {{ user.accountStatus === 1 ? '启用' : '停用' }}
            </span>
          </span>
          <span class="admin-row__mono">{{ formatDateTime(user.lastLoginAt) }}</span>
          <span class="admin-row__actions">
            <button class="btn btn--ghost btn--xs" type="button" @click="openMedications(user)">用药记录</button>
            <button class="btn btn--ghost btn--xs" type="button" @click="openConversations(user)">AI 对话</button>
            <button
              v-if="user.accountStatus === 1"
              class="btn btn--danger btn--xs"
              type="button"
              :disabled="busyId === user.userId"
              @click="changeStatus(user, 0)"
            >
              停用
            </button>
            <button
              v-else
              class="btn btn--ghost btn--xs"
              type="button"
              :disabled="busyId === user.userId"
              @click="changeStatus(user, 1)"
            >
              启用
            </button>
          </span>
        </div>
      </div>

      <div class="admin-pager">
        <button class="btn btn--ghost btn--sm" :disabled="loading || page <= 1" @click="goPage(page - 1)">上一页</button>
        <span class="admin-pager__info">{{ page }} / {{ totalPages }}</span>
        <button class="btn btn--ghost btn--sm" :disabled="loading || page >= totalPages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>

    <AdminUserMedicationsDialog v-model="medicationsOpen" :user="activeUser" />
    <AdminUserConversationsDialog v-model="conversationsOpen" :user="activeUser" />
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminListUsers, adminUpdateUserStatus } from '../../api'
import { formatDateTime } from '../../utils/format'
import { debounce } from '../../utils/debounce'
import AdminUserMedicationsDialog from '../../components/AdminUserMedicationsDialog.vue'
import AdminUserConversationsDialog from '../../components/AdminUserConversationsDialog.vue'

const gridStyle = {
  gridTemplateColumns: 'minmax(125px, 1.05fr) 76px minmax(140px, 1.25fr) 66px 132px minmax(228px, 1.5fr)'
}

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const keyword = ref('')
const roleCode = ref('')
const accountStatus = ref('')
const applied = ref({ keyword: '', roleCode: '', accountStatus: '' })
const loading = ref(false)
const error = ref('')
const busyId = ref(null)
const activeUser = ref(null)
const medicationsOpen = ref(false)
const conversationsOpen = ref(false)

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

function roleLabel(code) {
  return code === 'ADMIN' ? '管理员' : '普通用户'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const resp = await adminListUsers({
      keyword: applied.value.keyword || undefined,
      roleCode: applied.value.roleCode || undefined,
      accountStatus: applied.value.accountStatus === '' ? undefined : applied.value.accountStatus,
      page: page.value,
      size: pageSize
    })
    rows.value = resp?.items ?? []
    total.value = resp?.total ?? 0
  } catch (e) {
    error.value = e?.response?.data?.message || '用户列表加载失败'
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

const debouncedApply = debounce(applyFilter, 300)

watch([keyword, roleCode, accountStatus], ([kw], [oldKw]) => {
  if (kw === oldKw || !kw) {
    debouncedApply.cancel()
    applyFilter()
    return
  }
  debouncedApply()
})

function applyFilter() {
  debouncedApply.cancel()
  page.value = 1
  applied.value = { keyword: keyword.value, roleCode: roleCode.value, accountStatus: accountStatus.value }
  load()
}

function reset() {
  keyword.value = ''
  roleCode.value = ''
  accountStatus.value = ''
}

function goPage(target) {
  if (loading.value || target < 1 || target > totalPages.value || target === page.value) return
  page.value = target
  load()
}

function openMedications(user) {
  activeUser.value = user
  medicationsOpen.value = true
}

function openConversations(user) {
  activeUser.value = user
  conversationsOpen.value = true
}

async function changeStatus(user, nextStatus) {
  const action = nextStatus === 0 ? '停用' : '启用'
  try {
    if (nextStatus === 0) {
      await ElMessageBox.confirm(
        `停用后 ${user.username} 将无法登录，确定继续？`,
        '停用账号',
        { confirmButtonText: '停用', cancelButtonText: '取消', type: 'warning' }
      )
    }
    busyId.value = user.userId
    await adminUpdateUserStatus(user.userId, nextStatus)
    ElMessage.success(`${action}成功`)
    await load()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      // 错误提示由请求拦截器统一展示
    }
  } finally {
    busyId.value = null
  }
}

onMounted(load)
</script>
