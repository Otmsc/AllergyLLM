<template>
  <div class="shell" :class="{ 'is-nav-collapsed': prefs.navCollapsed }">
    <header v-if="!prefs.navCollapsed" class="nav">
      <div class="nav__inner">
        <div class="nav__left">
          <router-link class="brand" to="/search" aria-label="药安鉴，去查药">
            <span class="brandmark" aria-hidden="true">安</span>
            <span class="brand__txt">
              <span class="brand__name">药安鉴</span>
              <span class="brand__en">Drug Allergy Check</span>
            </span>
          </router-link>

        </div>

        <nav class="nav__links" aria-label="主导航">
          <router-link
            v-for="item in menu"
            :key="item.path"
            :to="item.path"
            class="nav__link"
            :class="{ 'is-active': isActive(item) }"
          >
            <span class="nav__label">
              <span class="num">{{ item.no }}</span>{{ item.label }}
            </span>
          </router-link>
        </nav>

        <div class="nav__right">
          <router-link v-if="auth.user?.roleCode === 'ADMIN'" class="admin-entry" to="/admin/overview">
            管理端
          </router-link>
          <div ref="profileWrap" class="profile-wrap">
            <button
              class="nav__identity"
              type="button"
              aria-haspopup="menu"
              :aria-expanded="profileOpen"
              @click.stop="profileOpen = !profileOpen"
            >
              <span>{{ activeProfileName }}</span>
              <AppIcon name="chevron-down" :w="11" :h="11" />
            </button>

            <div v-if="profileOpen" class="profile-pop" role="menu" aria-label="切换档案">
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

          <button class="icon-btn" type="button" aria-label="打开工具面板" title="工具" @click="toolsOpen = true">
            <span class="menu-glyph" aria-hidden="true"><i></i><i></i><i></i></span>
          </button>

          <button class="icon-btn nav-collapse" type="button" aria-label="收起导航" title="收起导航" @click="collapseNav">
            <AppIcon name="arrow-left" :w="14" :h="14" />
          </button>
        </div>
      </div>
    </header>

    <div v-if="!prefs.navCollapsed" class="spectrum-strip">
      <SpectrumBar />
    </div>

    <main class="main">
      <router-view />
    </main>

    <button v-if="prefs.navCollapsed" class="nav-restore" type="button" @click="expandNav">
      <AppIcon name="arrow-right" :w="12" :h="12" />
      <span>显示导航</span>
    </button>

    <nav class="tabbar" aria-label="移动端导航">
      <router-link class="tabbar__item" :class="{ 'is-active': route.path === '/profile' }" to="/profile">
        <span class="tabbar__icon" aria-hidden="true">档</span>
        <span>档案</span>
      </router-link>
      <router-link class="tabbar__item" :class="{ 'is-active': route.path === '/search' || route.path === '/candidates' }" to="/search">
        <span class="tabbar__icon" aria-hidden="true">药</span>
        <span>查药</span>
      </router-link>
      <router-link class="tabbar__item" :class="{ 'is-active': route.path === '/common-drugs' || route.path.startsWith('/drugs') }" to="/common-drugs">
        <span class="tabbar__icon" aria-hidden="true">库</span>
        <span>药库</span>
      </router-link>
      <router-link class="tabbar__item" :class="{ 'is-active': route.path === '/records' || route.path.startsWith('/result') }" to="/records">
        <span class="tabbar__icon" aria-hidden="true">录</span>
        <span>记录</span>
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
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from './AppIcon.vue'
import SpectrumBar from './SpectrumBar.vue'
import ToolDrawer from './ToolDrawer.vue'
import { prefs, collapseNav, expandNav } from '../stores/prefs'
import { session, setActiveProfile } from '../stores/session'
import { auth } from '../stores/auth'
import { listProfiles } from '../api'
import { RELATION_LABEL } from '../utils/format'

const route = useRoute()
const router = useRouter()
const profiles = ref([])
const toolsOpen = ref(false)
const profileOpen = ref(false)
const profileWrap = ref(null)

const menu = [
  { path: '/search', label: '查药', no: '01', match: ['/search', '/candidates'] },
  { path: '/profile', label: '我的档案', no: '02', match: ['/profile'] },
  { path: '/records', label: '用药记录', no: '03', match: ['/records', '/result'] },
  { path: '/common-drugs', label: '常见药品', no: '04', match: ['/common-drugs', '/drugs'] },
  { path: '/assistant', label: 'AI 助手', no: '05', match: ['/assistant'] }
]

const activeProfileName = computed(() => {
  const current = profiles.value.find((item) => item.profileId === session.profileId)
  return current?.profileName || '我的档案'
})

function isActive(item) {
  return item.match.some((path) => route.path === path || route.path.startsWith(`${path}/`))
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

function onProfilesChanged() {
  loadProfiles()
}

onMounted(() => {
  loadProfiles()
  window.addEventListener('profiles-changed', onProfilesChanged)
  document.addEventListener('click', onDocumentClick)
})

onBeforeUnmount(() => {
  window.removeEventListener('profiles-changed', onProfilesChanged)
  document.removeEventListener('click', onDocumentClick)
})
</script>

<style scoped>
.profile-wrap {
  position: relative;
}

.admin-entry {
  display: inline-flex;
  align-items: center;
  height: 30px;
  padding: 0 10px;
  border: 1px solid var(--line-2);
  border-radius: 2px;
  font-family: var(--f-mono);
  font-size: 10.5px;
  letter-spacing: 0.06em;
  color: var(--ink-2);
}

.admin-entry:hover {
  border-color: var(--ink);
  color: var(--ink);
}

.profile-pop {
  position: absolute;
  top: 44px;
  right: 0;
  z-index: 40;
  width: 236px;
  padding: 8px;
  background: var(--card);
  border: 1px solid var(--ink);
  border-radius: 2px;
}

.profile-pop__cap {
  padding: 6px 8px 8px;
  border-bottom: 1px solid var(--line);
  font-family: var(--f-mono);
  font-size: 9.5px;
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
  font-size: 12.5px;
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
  font-size: 9.5px;
  color: var(--ink-3);
}

.profile-pop__empty {
  padding: 14px 8px;
  font-size: 11.5px;
  color: var(--ink-3);
}

.profile-pop__manage {
  display: block;
  padding: 10px 8px 4px;
  font-family: var(--f-mono);
  font-size: 10.5px;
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
  font-size: 10px;
  font-family: var(--f-display);
  line-height: 1;
}

.shell.is-nav-collapsed .main {
  padding-top: 24px;
}

/* 导航增加到 5 项后，中等宽度下压缩间距，避免与品牌、账号区重叠 */
@media (min-width: 768px) and (max-width: 1120px) {
  .nav__link {
    padding: 0 9px;
    font-size: 13px;
  }

  .nav__link .num,
  .brand__en {
    display: none;
  }
}

@media (max-width: 767px) {
  .shell.is-nav-collapsed .main {
    padding-top: 12px;
  }

  .nav-collapse {
    display: none;
  }

  .nav-restore {
    top: 12px;
    left: 12px;
  }
}
</style>
