<template>
  <div class="admin-shell">
    <header class="admin-nav">
      <div class="admin-nav__inner">
        <router-link class="brand" to="/admin/overview" aria-label="安全用药平台管理端">
          <span class="brandmark" aria-hidden="true">安</span>
          <span class="brand__txt">
            <span class="brand__name">安全用药平台</span>
            <span class="brand__en"> Admin Console</span>
          </span>
        </router-link>

        <nav class="admin-nav__links" aria-label="管理端导航">
          <router-link
            v-for="item in menu"
            :key="item.path"
            :to="item.path"
            class="admin-nav__link"
            :class="{ 'is-active': route.path === item.path }"
          >
            <span class="num">{{ item.no }}</span>{{ item.label }}
          </router-link>
        </nav>

        <div class="admin-nav__right">
          <span class="admin-nav__user mono">{{ auth.user?.username }} · 管理员</span>
          <router-link class="btn btn--ghost btn--sm" to="/profile">返回用户端</router-link>
        </div>
      </div>
    </header>

    <main class="admin-main">
      <router-view />
    </main>
  </div>
</template>

<script setup>
import { useRoute } from 'vue-router'
import { auth } from '../stores/auth'

const route = useRoute()

const menu = [
  { path: '/admin/overview', label: '概览', no: '01' },
  { path: '/admin/users', label: '用户', no: '02' },
  { path: '/admin/rules', label: '规则审核', no: '03' },
  { path: '/admin/reference', label: '基础数据', no: '04' },
  { path: '/admin/governance', label: '知识治理', no: '05' }
]
</script>

<style scoped>
.admin-shell {
  min-height: 100vh;
}

.admin-nav {
  position: sticky;
  top: 0;
  z-index: 30;
  border-bottom: 1px solid var(--line-2);
  background: var(--paper);
}

.admin-nav__inner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px 28px;
  width: 100%;
  max-width: var(--container);
  margin: 0 auto;
  min-height: 78px;
  padding: 0 24px;
}

.admin-nav__links {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.admin-nav__link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 48px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 2px;
  font-size: calc(13.5px * var(--fs-scale));
  color: var(--ink-2);
  transition: color var(--dur-fast) var(--ease), background-color var(--dur-fast) var(--ease),
    border-color var(--dur-fast) var(--ease);
}

.admin-nav__link .num {
  font-size: calc(9px * var(--fs-scale));
  color: var(--ink-3);
}

.admin-nav__link:hover {
  border-color: transparent;
  background: var(--paper-2);
  color: var(--ink);
}

.admin-nav__link.is-active {
  position: relative;
  border-color: transparent;
  background: var(--paper-2);
  color: var(--ink);
  font-size: calc(14.5px * var(--fs-scale));
  font-weight: 600;
}

.admin-nav__link.is-active::before {
  content: "";
  position: absolute;
  left: 0;
  top: 7px;
  bottom: 7px;
  width: 3px;
  background: var(--red);
}

.admin-nav__link.is-active .num {
  color: var(--red);
  opacity: 1;
}

.admin-nav__right {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-left: auto;
}

.admin-nav__user {
  font-size: calc(10.5px * var(--fs-scale));
  letter-spacing: 0.04em;
  color: var(--ink-3);
}

.admin-main {
  padding-bottom: 64px;
}

@media (max-width: 900px) {
  .admin-nav__user {
    display: none;
  }
}
</style>
