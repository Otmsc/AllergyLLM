<template>
  <Teleport to="body">
    <template v-if="modelValue">
      <div class="drawer-mask" @click.self="close"></div>
      <aside class="drawer" role="dialog" aria-modal="true" aria-labelledby="toolsTitle">
        <div class="drawer__head">
          <div>
            <h2 id="toolsTitle" class="drawer__title">工具</h2>
            <p class="drawer__sub">阅读偏好 · 账号</p>
          </div>
          <button ref="closeBtn" class="icon-btn" type="button" aria-label="关闭工具面板" @click="close">
            <AppIcon name="close" :w="16" :h="16" />
          </button>
        </div>

        <div class="drawer__body">
          <section class="drawer__group">
            <p class="drawer__group-title">阅读偏好</p>
            <div class="drawer__row">
              <span class="drawer__row-text">
                <span class="drawer__row-title">界面模式</span>
                <span class="drawer__row-desc">完整版增加比对过程演示，不改变任何结论。</span>
              </span>
              <span class="seg-pill" role="group" aria-label="界面模式">
                <button
                  type="button"
                  :class="{ 'is-active': prefs.uiMode === 'default' }"
                  :aria-pressed="prefs.uiMode === 'default'"
                  @click="setUiMode('default')"
                >
                  默认
                </button>
                <button
                  type="button"
                  :class="{ 'is-active': prefs.uiMode === 'full' }"
                  :aria-pressed="prefs.uiMode === 'full'"
                  @click="setUiMode('full')"
                >
                  完整
                </button>
              </span>
            </div>
          </section>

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
                <span class="drawer__row-desc">过敏史仅用于药品成分比对；可在本面板查看状态。</span>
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
import { ElMessageBox } from 'element-plus'
import AppIcon from './AppIcon.vue'
import { auth, clearAuth } from '../stores/auth'
import { resetSession } from '../stores/session'
import {
  prefs,
  setUiMode
} from '../stores/prefs'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue'])

const router = useRouter()
const closeBtn = ref(null)
let lastFocus = null

const roleText = computed(() =>
  auth.user?.roleCode === 'ADMIN' ? '管理员账号' : '普通用户账号'
)
const consentText = computed(() =>
  localStorage.getItem('allergy.consent.v1') === '1' ? '已同意' : '未记录'
)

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
  close()
  router.push('/login')
}

watch(
  () => props.modelValue,
  async (open) => {
    if (open) {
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
