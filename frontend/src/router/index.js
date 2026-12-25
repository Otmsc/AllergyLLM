import { createRouter, createWebHistory } from 'vue-router'
import { auth } from '../stores/auth'
import { consent, syncConsent, isHealthPath } from '../stores/consent'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/LoginView.vue'),
    meta: { public: true }
  },
  {
    path: '/consent',
    name: 'consent',
    component: () => import('../views/ConsentView.vue')
  },
  {
    path: '/legal/terms',
    name: 'legal-terms',
    component: () => import('../views/LegalView.vue'),
    meta: { public: true, doc: 'terms' }
  },
  {
    path: '/legal/privacy',
    name: 'legal-privacy',
    component: () => import('../views/LegalView.vue'),
    meta: { public: true, doc: 'privacy' }
  },
  {
    path: '/legal/sensitive',
    name: 'legal-sensitive',
    component: () => import('../views/LegalView.vue'),
    meta: { public: true, doc: 'sensitive' }
  },
  {
    path: '/admin',
    component: () => import('../components/AdminLayout.vue'),
    meta: { requiresAdmin: true },
    redirect: '/admin/overview',
    children: [
      { path: 'overview', name: 'admin-overview', component: () => import('../views/admin/AdminOverviewView.vue') },
      { path: 'users', name: 'admin-users', component: () => import('../views/admin/AdminUsersView.vue') },
      { path: 'drugs', name: 'admin-drugs', component: () => import('../views/admin/AdminDrugsView.vue') },
      { path: 'reference/drugs', redirect: '/admin/reference?tab=drugs' },
      { path: 'rules', name: 'admin-rules', component: () => import('../views/admin/AdminRulesView.vue') },
      { path: 'reference', name: 'admin-reference', component: () => import('../views/admin/AdminReferenceView.vue') },
      { path: 'governance', name: 'admin-governance', component: () => import('../views/admin/AdminGovernanceView.vue') },
      { path: 'medications', redirect: '/admin/users' },
      { path: 'conversations', redirect: '/admin/users' }
    ]
  },
  {
    path: '/',
    component: () => import('../components/AppLayout.vue'),
    redirect: '/profile',
    children: [
      { path: 'profile', name: 'profile', component: () => import('../views/ProfileView.vue') },
      { path: 'search', name: 'search', component: () => import('../views/SearchView.vue') },
      { path: 'scan', name: 'scan', component: () => import('../views/ScanView.vue') },
      { path: 'assistant', name: 'assistant', component: () => import('../views/AssistantView.vue') },
      { path: 'drugs/:id', name: 'drug-detail', component: () => import('../views/DrugDetailView.vue') },
      { path: 'candidates', name: 'candidates', component: () => import('../views/CandidatesView.vue') },
      { path: 'result/:id', name: 'result', component: () => import('../views/ResultView.vue') },
      { path: 'records', name: 'records', component: () => import('../views/RecordsView.vue') },
      { path: 'follow-up', name: 'follow-up', component: () => import('../views/FollowUpSummaryView.vue') },
      { path: 'family', name: 'family', component: () => import('../views/FamilyCareView.vue') },
      { path: 'knowledge-graph', name: 'knowledge-graph', component: () => import('../views/KnowledgeGraphView.vue') }
    ]
  },
  // 常见药品并入药品信息（/search?tab=common），用药计划并入用药记录（/records?tab=plans）
  { path: '/common-drugs', redirect: (to) => ({ path: '/search', query: { ...to.query, tab: 'common' } }) },
  { path: '/plans', redirect: (to) => ({ path: '/records', query: { ...to.query, tab: 'plans' } }) },
  // 旧版路径保留重定向，避免书签失效
  { path: '/profiles/:pathMatch(.*)*', redirect: '/profile' },
  { path: '/profiles', redirect: '/profile' },
  { path: '/drugs', redirect: (to) => ({ path: '/search', query: { ...to.query, tab: 'common' } }) },
  { path: '/screen', redirect: '/search' },
  { path: '/screenings', redirect: '/records' },
  {
    path: '/screenings/:id',
    redirect: (to) => `/result/${to.params.id}`
  },
  { path: '/home', redirect: '/profile' },
  { path: '/:pathMatch(.*)*', redirect: '/profile' }
]
const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach(async (to) => {
  if (!to.meta.public && !auth.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && auth.user?.roleCode !== 'ADMIN') {
    return { path: '/profile' }
  }
  if (to.path === '/login' && auth.token) {
    return { path: auth.user?.roleCode === 'ADMIN' ? '/admin/overview' : '/profile' }
  }
  // 健康页需先完成敏感个人信息单独同意；浏览页（查药/药库/详情）不受限（评审 P0-4）
  if (auth.token && isHealthPath(to.path)) {
    const uid = auth.user?.userId ?? null
    if (!consent.synced || consent.userId !== uid) {
      await syncConsent()
    }
    if (!consent.agreed) {
      return { path: '/consent', query: { redirect: to.fullPath } }
    }
  }
  return true
})

export default router
