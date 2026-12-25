<template>
  <div class="shell" :class="{ 'is-nav-collapsed': prefs.navCollapsed }">
    <aside
      id="app-sidebar"
      class="sidebar"
      :class="{ 'is-open': mobileNavOpen }"
      aria-label="侧边导航"
    >
      <div class="sidebar__head">
        <router-link class="brand" to="/search" aria-label="安全用药平台，去查药" @click="closeMobileNav">
          <span class="brandmark" aria-hidden="true">安</span>
          <span class="brand__txt">
            <span class="brand__name">安全用药平台</span>
            <span class="brand__en">Medication Safety</span>
          </span>
        </router-link>
        <button
          class="icon-btn sidebar__collapse"
          type="button"
          aria-label="收起导航"
          title="收起导航"
          @click="collapseNav"
        >
          <AppIcon name="arrow-left" :w="14" :h="14" />
        </button>
      </div>

      <nav class="side-nav" aria-label="主导航">
        <template v-for="item in menu" :key="item.key">
          <div v-if="item.children" class="side-group">
            <button
              class="side-parent"
              :class="{ 'is-current': groupActive(item), 'is-active': groupActive(item) }"
              type="button"
              :aria-expanded="isGroupOpen(item.key)"
              :aria-controls="`side-group-${item.key}`"
              @click="toggleGroup(item.key)"
            >
              <span class="side-parent__no mono">{{ item.no }}</span>
              <span class="side-parent__label">{{ item.label }}</span>
              <AppIcon
                name="chevron-down"
                :w="11"
                :h="11"
                class="side-parent__chev"
                :class="{ 'is-open': isGroupOpen(item.key) }"
              />
            </button>
            <div
              v-show="isGroupOpen(item.key)"
              :id="`side-group-${item.key}`"
              class="side-children"
            >
              <router-link
                v-for="child in item.children"
                :key="child.path"
                :to="child.path"
                class="side-child"
                :class="{ 'is-active': isActive(child) }"
                @click="closeMobileNav"
              >
                <span class="side-child__dot" aria-hidden="true"></span>{{ child.label }}
              </router-link>
            </div>
          </div>

          <router-link
            v-else
            :to="item.path"
            class="side-parent side-parent--link"
            :class="{ 'is-active': isActive(item) }"
            @click="closeMobileNav"
          >
            <span class="side-parent__no mono">{{ item.no }}</span>
            <span class="side-parent__label">{{ item.label }}</span>
          </router-link>
        </template>
      </nav>

      <div class="sidebar__foot">
        <p class="sidebar__cap mono">当前档案</p>
        <div ref="profileWrap" class="profile-wrap">
          <button
            class="side-profile"
            type="button"
            aria-haspopup="menu"
            :aria-expanded="profileOpen"
            @click.stop="profileOpen = !profileOpen"
          >
            <span>{{ activeProfileName }}</span>
            <AppIcon name="chevron-down" :w="11" :h="11" />
          </button>

          <div v-if="profileOpen" class="profile-pop profile-pop--side" role="menu" aria-label="切换档案">
            <p class="profile-pop__cap">当前档案</p>
            <button
              v-for="item in profiles"
              :key="item.profileId"
              class="profile-pop__row"
              :class="{ 'is-current': item.profileId === session.profileId }"
              type="button"
              role="menuitem"
              @click="chooseProfile(item)"
            >
              <span>{{ item.profileName }}</span>
              <small class="mono">{{ profileLabel(item) }}</small>
            </button>
            <p v-if="!profiles.length" class="profile-pop__empty">暂无档案</p>
            <router-link class="profile-pop__manage" to="/profile" @click="profileOpen = false">
              管理档案 →
            </router-link>
          </div>
        </div>

        <div class="side-actions">
          <button class="side-action" type="button" aria-label="打开工具面板" title="工具" @click="toolsOpen = true">
            <span class="menu-glyph" aria-hidden="true"><i></i><i></i><i></i></span>
            <span>工具</span>
          </button>
          <router-link
            v-if="auth.user?.roleCode === 'ADMIN'"
            class="side-action side-action--admin"
            to="/admin/overview"
            @click="closeMobileNav"
          >
            管理端 →
          </router-link>
        </div>
      </div>
    </aside>

    <div v-if="mobileNavOpen" class="sidebar-mask" aria-hidden="true" @click="closeMobileNav"></div>

    <div class="shell__body">
      <header class="mobile-bar">
        <button
          class="icon-btn"
          type="button"
          aria-label="打开导航"
          :aria-expanded="mobileNavOpen"
          aria-controls="app-sidebar"
          @click="mobileNavOpen = true"
        >
          <span class="menu-glyph" aria-hidden="true"><i></i><i></i><i></i></span>
        </button>
        <router-link class="mobile-brand brand" to="/search" aria-label="安全用药平台，去查药">
          <span class="brandmark" aria-hidden="true">安</span>
          <span class="brand__name">安全用药平台</span>
        </router-link>
        <button
          class="icon-btn"
          type="button"
          aria-label="打开工具面板"
          title="工具"
          @click="toolsOpen = true"
        >
          <span class="menu-glyph" aria-hidden="true"><i></i><i></i><i></i></span>
        </button>
      </header>

      <div class="spectrum-strip">
        <SpectrumBar />
      </div>

      <main class="main">
        <router-view />
      </main>
    </div>

    <button v-if="prefs.navCollapsed" class="nav-restore" type="button" @click="expandNav">
      <AppIcon name="arrow-right" :w="12" :h="12" />
      <span>显示导航</span>
    </button>

    <nav class="tabbar" aria-label="移动端导航">
      <router-link class="tabbar__item" :class="{ 'is-active': route.path === '/profile' }" to="/profile">
        <span class="tabbar__icon" aria-hidden="true">档</span>
        <span>档案</span>
      </router-link>
      <router-link
        class="tabbar__item"
        :class="{ 'is-active': ['/search', '/common-drugs', '/candidates'].includes(route.path) || route.path.startsWith('/drugs') }"
        to="/search"
      >
        <span class="tabbar__icon" aria-hidden="true">药</span>
        <span>查药</span>
      </router-link>
      <router-link
        class="tabbar__item"
        :class="{ 'is-active': ['/records', '/plans', '/follow-up'].includes(route.path) || route.path.startsWith('/result') }"
        to="/records"
      >
        <span class="tabbar__icon" aria-hidden="true">录</span>
        <span>记录</span>
      </router-link>
      <router-link class="tabbar__item" :class="{ 'is-active': route.path === '/knowledge-graph' }" to="/knowledge-graph">
        <span class="tabbar__icon" aria-hidden="true">谱</span>
        <span>图谱</span>
      </router-link>
      <router-link class="tabbar__item" :class="{ 'is-active': route.path === '/assistant' }" to="/assistant">
        <span class="tabbar__icon" aria-hidden="true">AI</span>
        <span>助手</span>
      </router-link>
    </nav>

    <ToolDrawer v-model="toolsOpen" />
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from './AppIcon.vue'
import SpectrumBar from './SpectrumBar.vue'
import ToolDrawer from './ToolDrawer.vue'
import { prefs, collapseNav, expandNav } from '../stores/prefs'
import { session, setActiveProfile } from '../stores/session'
import { auth } from '../stores/auth'
import { ElNotification } from 'element-plus'
import { getReminderSchedule, listProfiles } from '../api'
import { RELATION_LABEL } from '../utils/format'
import {
  createReminderEngine,
  describeSlot,
  notificationPermission,
  showSystemNotification
} from '../utils/medicationReminder'
import { syncNativeReminders } from '../utils/nativeReminders'
import { isNativePlatform } from '../utils/alarmBridge'

const route = useRoute()
const router = useRouter()
const profiles = ref([])
const toolsOpen = ref(false)
const profileOpen = ref(false)
const profileWrap = ref(null)
const mobileNavOpen = ref(false)
const openGroups = ref({ search: true, archive: true })

const menu = [
  {
    key: 'search',
    no: '01',
    label: '查药',
    children: [
      { path: '/search', label: '药品信息', match: ['/search', '/common-drugs', '/drugs', '/candidates'] },
      { path: '/scan', label: '拍照识药', match: ['/scan'] },
      { path: '/records', label: '用药记录', match: ['/records', '/result', '/plans', '/follow-up'] }
    ]
  },
  {
    key: 'archive',
    no: '02',
    label: '档案管理',
    children: [
      { path: '/profile', label: '我的档案', match: ['/profile'] },
      { path: '/family', label: '家庭照护', match: ['/family'] }
    ]
  },
  { key: 'kg', no: '03', label: '知识图谱', path: '/knowledge-graph', match: ['/knowledge-graph'] },
  { key: 'assistant', no: '04', label: 'AI 助手', path: '/assistant', match: ['/assistant'] }
]

const activeProfileName = computed(() => {
  const current = profiles.value.find((item) => item.profileId === session.profileId)
  return current?.profileName || '我的档案'
})

function isActive(item) {
  return (item.match || []).some((path) => route.path === path || route.path.startsWith(`${path}/`))
}

function groupActive(group) {
  return (group.children || []).some((child) => isActive(child))
}

function isGroupOpen(key) {
  return Boolean(openGroups.value[key])
}

function toggleGroup(key) {
  openGroups.value[key] = !openGroups.value[key]
}

function closeMobileNav() {
  mobileNavOpen.value = false
}

function profileLabel(item) {
  if (item.permission === 'OWNER') {
    return item.isDefault === 1 ? '主档案' : RELATION_LABEL[item.relationToOwner] || '档案'
  }
  return item.permission === 'EDIT' ? '共享·可编辑' : '共享·只读'
}

async function loadProfiles() {
  try {
    profiles.value = (await listProfiles()) || []
    if (!profiles.value.length) {
      setActiveProfile(null)
      return
    }
    const exists = profiles.value.some((item) => item.profileId === session.profileId)
    if (!exists) {
      const preferred = profiles.value.find((item) => item.isDefault === 1) || profiles.value[0]
      setActiveProfile(preferred.profileId)
    }
  } catch {
    /* 401 由拦截器统一处理；其他错误保留空态即可 */
  }
}

function chooseProfile(item) {
  profileOpen.value = false
  if (!item || item.profileId === session.profileId) return
  setActiveProfile(item.profileId)
  if (route.path !== '/profile') {
    router.push('/profile')
  }
}

function onDocumentClick(event) {
  if (!profileOpen.value) return
  if (profileWrap.value && !profileWrap.value.contains(event.target)) {
    profileOpen.value = false
  }
}

function onKeydown(event) {
  if (event.key === 'Escape') {
    mobileNavOpen.value = false
    profileOpen.value = false
  }
}

function onProfilesChanged() {
  loadProfiles()
}

// ---------------- DEC-105：用药提醒（Web 端系统通知 + 页内提示） ----------------
// 只在用户端布局里运行：有激活档案时每 30s 拉一次未来提醒点，到点弹系统通知；
// 浏览器未授权 / 不支持通知时降级为页内提示条。标签页关闭后不再提醒（由安卓端本地通知承担）。
let reminderEngine = null

function onReminderFire(slot) {
  const title = `该吃药了 · ${slot.drugName}`
  const body = describeSlot(slot)
  const goPlans = () => router.push({ path: '/records', query: { tab: 'plans' } })
  const system = showSystemNotification(slot, goPlans)
  if (system) return
  ElNotification({
    title,
    message: `${body}${notificationPermission() === 'denied' ? '（系统通知被拒绝，已改为页内提醒）' : ''}`,
    type: 'warning',
    duration: 0,
    onClick: goPlans
  })
}

function syncReminderEngine() {
  const profileId = session.profileId
  if (reminderEngine) {
    reminderEngine.stop()
    reminderEngine = null
  }
  if (!auth.user || !profileId) return
  reminderEngine = createReminderEngine({
    fetchSlots: () => getReminderSchedule(profileId, 7),
    onFire: onReminderFire
  })
  reminderEngine.start()
}

// 安卓端：把未来 7 天提醒点排成系统本地通知（App 关闭后仍生效）；计划变更由事件触发重排
async function syncNativeReminderSchedule() {
  if (!isNativePlatform() || !auth.user || !session.profileId) return
  try {
    const slots = await getReminderSchedule(session.profileId, 7)
    await syncNativeReminders(slots)
  } catch {
    /* 通知排程失败不打断主流程 */
  }
}

onMounted(() => {
  loadProfiles()
  syncReminderEngine()
  syncNativeReminderSchedule()
  window.addEventListener('medication-plans-changed', syncNativeReminderSchedule)
  window.addEventListener('profiles-changed', onProfilesChanged)
  document.addEventListener('click', onDocumentClick)
  document.addEventListener('keydown', onKeydown)
})

onBeforeUnmount(() => {
  if (reminderEngine) {
    reminderEngine.stop()
    reminderEngine = null
  }
  window.removeEventListener('profiles-changed', onProfilesChanged)
  document.removeEventListener('click', onDocumentClick)
  document.removeEventListener('keydown', onKeydown)
  window.removeEventListener('medication-plans-changed', syncNativeReminderSchedule)
})

watch(() => session.profileId, () => {
  syncReminderEngine()
  syncNativeReminderSchedule()
})

watch(
  () => route.path,
  () => {
    mobileNavOpen.value = false
    profileOpen.value = false
    for (const item of menu) {
      if (item.children && groupActive(item)) {
        openGroups.value[item.key] = true
      }
    }
  }
)
</script>

<style scoped>
.shell {
  --sidebar-w: 248px;
  display: block;
  min-height: 100vh;
}

.sidebar {
  position: fixed;
  top: 0;
  bottom: 0;
  left: 0;
  z-index: 70;
  display: flex;
  flex-direction: column;
  width: var(--sidebar-w);
  background: var(--paper);
  border-right: 1px solid var(--line);
}

.sidebar__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
  flex: none;
  height: 84px;
  padding: 0 8px 0 14px;
  border-bottom: 1px solid var(--line);
}

.sidebar__head .brand {
  gap: 7px;
  min-width: 0;
}

.sidebar__head .brandmark {
  width: 38px;
  height: 38px;
  font-size: calc(15px * var(--fs-scale));
}

.sidebar__head .brand__name {
  font-size: calc(14px * var(--fs-scale));
  letter-spacing: 0.03em;
  white-space: nowrap;
}

.sidebar__head .brand__en {
  display: none;
}

.sidebar__collapse {
  flex: none;
  width: 34px;
  height: 46px;
}

.side-nav {
  flex: 1;
  overflow-y: auto;
  padding: 14px 12px;
}

.side-group + .side-group,
.side-group + .side-parent--link,
.side-parent--link + .side-group,
.side-parent--link + .side-parent--link {
  margin-top: 6px;
}

.side-parent {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  height: 56px;
  padding: 0 12px;
  border: 0;
  border-radius: 2px;
  background: none;
  color: var(--ink-2);
  font-family: var(--f-sans);
  font-size: calc(13.5px * var(--fs-scale));
  letter-spacing: 0.02em;
  text-align: left;
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease), background-color var(--dur-fast) var(--ease);
}

.side-parent:hover {
  background: var(--paper-2);
  color: var(--ink);
}

.side-parent.is-current {
  color: var(--ink);
  font-weight: 600;
}

.side-parent.is-current .side-parent__no {
  color: var(--red);
}

/* 选中态：浅纸底 + 左侧红条（药案/BLISTER 版面语言） */
.side-parent.is-active,
.side-parent--link.is-active {
  position: relative;
  background: var(--paper-2);
  color: var(--ink);
  font-weight: 600;
}

.side-parent.is-active::before,
.side-parent--link.is-active::before {
  content: "";
  position: absolute;
  left: 0;
  top: 6px;
  bottom: 6px;
  width: 3px;
  background: var(--red);
}

.side-parent.is-active .side-parent__no,
.side-parent--link.is-active .side-parent__no {
  color: var(--red);
  opacity: 1;
}

.side-parent.is-active .side-parent__chev {
  opacity: 0.75;
}

.side-parent--link {
  text-decoration: none;
}

.side-parent__no {
  flex: none;
  width: 18px;
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.04em;
  color: var(--ink-3);
}

.side-parent__label {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
}

.side-parent__chev {
  flex: none;
  opacity: 0.55;
  transform: rotate(-90deg);
  transition: transform var(--dur-fast) var(--ease);
}

.side-parent__chev.is-open {
  transform: rotate(0);
}

.side-children {
  margin: 2px 0 4px 18px;
  padding-left: 10px;
  border-left: 1px solid var(--line);
}

.side-child {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 48px;
  padding: 0 11px;
  border-radius: 2px;
  color: var(--ink-2);
  font-size: calc(13px * var(--fs-scale));
  text-decoration: none;
  transition: color var(--dur-fast) var(--ease), background-color var(--dur-fast) var(--ease);
}

.side-child:hover {
  background: var(--paper-2);
  color: var(--ink);
}

.side-child__dot {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--line-2);
  flex: none;
}

.side-child.is-active {
  position: relative;
  background: var(--paper-2);
  color: var(--ink);
  font-weight: 600;
}

.side-child.is-active::before {
  content: "";
  position: absolute;
  left: 0;
  top: 7px;
  bottom: 7px;
  width: 3px;
  background: var(--red);
}

.side-child.is-active .side-child__dot {
  background: var(--red);
}

.sidebar__foot {
  flex: none;
  padding: 12px;
  border-top: 1px solid var(--line);
  background: var(--paper);
}

.sidebar__cap {
  margin: 0 0 6px 2px;
  font-family: var(--f-mono);
  font-size: calc(9px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
}

.profile-wrap {
  position: relative;
}

.side-profile {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 7px;
  width: 100%;
  height: 48px;
  padding: 0 12px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: var(--card);
  color: var(--ink-2);
  font-family: var(--f-sans);
  font-size: calc(12px * var(--fs-scale));
  cursor: pointer;
}

.side-profile span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.side-profile:hover {
  border-color: var(--ink);
  color: var(--ink);
}

.profile-pop--side {
  top: auto;
  right: auto;
  bottom: calc(100% + 6px);
  left: 0;
  width: 100%;
  min-width: 208px;
}

.side-actions {
  display: flex;
  gap: 6px;
  margin-top: 8px;
}

.side-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  flex: 1;
  height: 44px;
  padding: 0 6px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  background: none;
  color: var(--ink-2);
  font-family: var(--f-mono);
  font-size: calc(10px * var(--fs-scale));
  letter-spacing: 0.02em;
  cursor: pointer;
  text-decoration: none;
}

.side-action:hover {
  border-color: var(--ink);
  color: var(--ink);
}

.side-action--admin {
  color: var(--red);
  border-color: rgba(192, 57, 43, 0.35);
}

.side-action .menu-glyph {
  width: 14px;
  gap: 2px;
}

.shell__body {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  min-width: 0;
  margin-left: var(--sidebar-w);
}

.shell__body .main {
  flex: 1;
}

.shell.is-nav-collapsed .sidebar {
  display: none;
}

.shell.is-nav-collapsed .shell__body {
  margin-left: 0;
}

.mobile-bar {
  display: none;
}

.sidebar-mask {
  display: none;
}

.profile-pop {
  position: absolute;
  z-index: 80;
  padding: 8px;
  background: var(--card);
  border: 1px solid var(--ink);
  border-radius: 2px;
}

.profile-pop__cap {
  padding: 6px 8px 8px;
  border-bottom: 1px solid var(--line);
  font-family: var(--f-mono);
  font-size: calc(9.5px * var(--fs-scale));
  letter-spacing: 0.12em;
  color: var(--ink-3);
  text-transform: uppercase;
}

.profile-pop__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  width: 100%;
  min-height: 36px;
  margin-top: 3px;
  padding: 0 8px;
  border: 1px solid transparent;
  border-radius: 1px;
  background: none;
  color: var(--ink-2);
  font-size: calc(12.5px * var(--fs-scale));
  text-align: left;
  cursor: pointer;
}

.profile-pop__row:hover {
  background: var(--paper-2);
  color: var(--ink);
}

.profile-pop__row.is-current {
  border-color: var(--line-2);
  background: var(--paper-2);
  color: var(--ink);
  font-weight: 600;
}

.profile-pop__row small {
  font-size: calc(9.5px * var(--fs-scale));
  color: var(--ink-3);
}

.profile-pop__empty {
  padding: 14px 8px;
  font-size: calc(11.5px * var(--fs-scale));
  color: var(--ink-3);
}

.profile-pop__manage {
  display: block;
  padding: 10px 8px 4px;
  font-family: var(--f-mono);
  font-size: calc(10.5px * var(--fs-scale));
  color: var(--red);
}

.menu-glyph {
  display: flex;
  flex-direction: column;
  gap: 3px;
  width: 18px;
}

.menu-glyph i {
  display: block;
  height: 1.5px;
  background: currentColor;
}

.menu-glyph i:nth-child(2) {
  width: 13px;
}

.tabbar__icon {
  display: grid;
  place-items: center;
  width: 22px;
  height: 22px;
  border: 1px solid currentColor;
  border-radius: 2px;
  font-size: calc(10px * var(--fs-scale));
  font-family: var(--f-display);
  line-height: 1;
}

@media (max-width: 900px) {
  .shell__body,
  .shell.is-nav-collapsed .shell__body {
    margin-left: 0;
  }

  .sidebar,
  .shell.is-nav-collapsed .sidebar {
    display: flex;
    width: var(--sidebar-w);
    max-width: 84vw;
    transform: translateX(-100%);
    transition: transform 0.24s var(--ease);
  }

  .sidebar.is-open,
  .shell.is-nav-collapsed .sidebar.is-open {
    transform: translateX(0);
    box-shadow: 8px 0 30px rgba(25, 30, 27, 0.2);
  }

  .sidebar-mask {
    position: fixed;
    inset: 0;
    z-index: 65;
    display: block;
    background: rgba(25, 30, 27, 0.42);
  }

  .sidebar__collapse {
    display: none;
  }

  .mobile-bar {
    position: sticky;
    top: 0;
    z-index: 30;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    height: 52px;
    padding: 0 12px;
    background: rgba(242, 239, 230, 0.96);
    border-bottom: 1px solid var(--line);
  }

  .mobile-brand {
    gap: 8px;
    color: var(--ink);
    text-decoration: none;
  }

  .mobile-brand .brandmark {
    width: 28px;
    height: 28px;
    font-size: calc(15px * var(--fs-scale));
  }

  .mobile-brand .brand__name {
    font-size: calc(15px * var(--fs-scale));
  }

  .nav-restore {
    display: none;
  }
}

@media (max-width: 767px) {
  .tabbar__icon {
    width: 21px;
    height: 21px;
  }
}
</style>
