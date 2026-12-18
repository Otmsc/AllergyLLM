<template>
  <Teleport to="body">
    <template v-if="modelValue">
      <div class="drawer-mask" @click.self="close"></div>
      <aside class="drawer" role="dialog" aria-modal="true" aria-labelledby="toolsTitle">
        <div class="drawer__head">
          <div>
            <h2 id="toolsTitle" class="drawer__title">工具</h2>
            <p class="drawer__sub">账号</p>
          </div>
          <button ref="closeBtn" class="icon-btn" type="button" aria-label="关闭工具面板" @click="close">
            <AppIcon name="close" :w="16" :h="16" />
          </button>
        </div>

        <div class="drawer__body">
          <section class="drawer__group">
            <p class="drawer__group-title">账号</p>
            <div class="drawer__row" style="cursor: default">
              <span class="drawer__row-text">
                <span class="drawer__row-title">{{ auth.user?.username || '当前用户' }}</span>
                <span class="drawer__row-desc">{{ roleText }}</span>
              </span>
            </div>
            <div class="drawer__row" style="cursor: default">
              <span class="drawer__row-text">
                <span class="drawer__row-title">敏感信息单独同意</span>
                <span class="drawer__row-desc">过敏史仅用于药品成分比对；状态以服务端为准，可在下方撤回。</span>
              </span>
              <span class="mono" style="font-size: 11px; color: var(--ink-3)">{{ consentText }}</span>
            </div>
            <button class="drawer__row" type="button" @click="logout">
              <span class="drawer__row-text">
                <span class="drawer__row-title" style="color: var(--risk-high)">退出登录</span>
                <span class="drawer__row-desc">退出后本机不再保留登录凭证。</span>
              </span>
            </button>
          </section>

          <section class="drawer__group">
            <p class="drawer__group-title">隐私与数据</p>
            <button class="drawer__row" type="button" :disabled="!isAgreed || busy" @click="withdraw">
              <span class="drawer__row-text">
                <span class="drawer__row-title">撤回同意</span>
                <span class="drawer__row-desc">撤回后停止新的健康数据写入与档案外发，需二次确认。</span>
              </span>
            </button>
            <button class="drawer__row" type="button" :disabled="busy" @click="exportData">
              <span class="drawer__row-text">
                <span class="drawer__row-title">导出我的数据</span>
                <span class="drawer__row-desc">下载档案、过敏、用药、反应、筛查与同意记录（JSON）。</span>
              </span>
            </button>
            <button class="drawer__row" type="button" :disabled="busy" @click="deleteAccount">
              <span class="drawer__row-text">
                <span class="drawer__row-title" style="color: var(--risk-high)">注销账号</span>
                <span class="drawer__row-desc">立即删除健康数据并匿名化账号，两次确认后不可恢复。</span>
              </span>
            </button>
          </section>

          <p class="tiny" style="margin-top: 20px">
            药安鉴为用药信息辅助工具，不提供诊断、处方与治疗建议，不替代医师或药师。
          </p>
        </div>
      </aside>
    </template>
  </Teleport>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from './AppIcon.vue'
import { auth, clearAuth } from '../stores/auth'
import { resetSession } from '../stores/session'
import { consent, applyConsentView, syncConsent, resetConsent } from '../stores/consent'
import { withdrawConsent, exportMyData, deleteMyAccount } from '../api'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue'])

const router = useRouter()
const closeBtn = ref(null)
const busy = ref(false)
let lastFocus = null

const roleText = computed(() =>
  auth.user?.roleCode === 'ADMIN' ? '管理员账号' : '普通用户账号'
)
// 同意状态以服务端为准；未同步时退回本机镜像兜底
const isAgreed = computed(() =>
  consent.synced ? consent.agreed : localStorage.getItem('allergy.consent.v1') === '1'
)
const consentText = computed(() => {
  if (consent.synced) {
    if (consent.agreed) return `已同意 · ${consent.version || 'v2.0'}`
    if (consent.withdrawnAt) return '已撤回'
    return '未同意'
  }
  return localStorage.getItem('allergy.consent.v1') === '1' ? '已同意' : '未记录'
})

function close() {
  emit('update:modelValue', false)
}

function onKeydown(event) {
  if (event.key === 'Escape') close()
}

async function logout() {
  try {
    await ElMessageBox.confirm('确定要退出登录吗？', '退出登录', {
      type: 'warning',
      confirmButtonText: '退出',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  clearAuth()
  resetSession()
  resetConsent()
  close()
  router.push('/login')
}

async function withdraw() {
  if (busy.value) return
  try {
    await ElMessageBox.confirm(
      '撤回同意后将停止新的健康数据写入，并不再把你的档案外发给第三方处理者；撤回前已完成的处理不受影响。确定撤回吗？',
      '撤回同意',
      { type: 'warning', confirmButtonText: '撤回', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  busy.value = true
  try {
    const view = await withdrawConsent()
    applyConsentView(view)
    ElMessage.success('已撤回同意')
  } catch {
    // 错误提示由 http 拦截器统一弹出
  } finally {
    busy.value = false
  }
}

async function exportData() {
  if (busy.value) return
  busy.value = true
  try {
    const data = await exportMyData()
    const blob = new Blob([JSON.stringify(data ?? {}, null, 2)], { type: 'application/json' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `药安鉴-个人数据-${new Date().toISOString().slice(0, 10)}.json`
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
    ElMessage.success('已导出个人数据')
  } catch {
    // 错误提示由 http 拦截器统一弹出
  } finally {
    busy.value = false
  }
}

async function deleteAccount() {
  if (busy.value) return
  try {
    await ElMessageBox.confirm(
      '注销将立即删除你的全部健康数据（档案、过敏、用药、反应、筛查）并匿名化账号，此操作不可恢复。确定继续吗？',
      '注销账号',
      { type: 'warning', confirmButtonText: '继续', cancelButtonText: '取消' }
    )
    await ElMessageBox.confirm(
      '最后确认：注销后账号无法找回，所有健康数据将被删除。确定注销账号吗？',
      '再次确认注销',
      { type: 'warning', confirmButtonText: '确认注销', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  busy.value = true
  try {
    await deleteMyAccount()
    clearAuth()
    resetSession()
    resetConsent()
    close()
    ElMessage.success('账号已注销')
    router.push('/login')
  } catch {
    // 错误提示由 http 拦截器统一弹出
  } finally {
    busy.value = false
  }
}

watch(
  () => props.modelValue,
  async (open) => {
    if (open) {
      // 打开面板时以服务端为准刷新同意状态（localStorage 仅兜底）
      syncConsent()
      lastFocus = document.activeElement
      document.addEventListener('keydown', onKeydown)
      await nextTick()
      closeBtn.value?.focus()
    } else {
      document.removeEventListener('keydown', onKeydown)
      if (lastFocus && typeof lastFocus.focus === 'function') {
        lastFocus.focus()
      }
      lastFocus = null
    }
  }
)

onBeforeUnmount(() => {
  document.removeEventListener('keydown', onKeydown)
})
</script>

<style scoped>
.drawer__row:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.drawer__row:disabled:hover {
  color: var(--ink);
}
</style>
