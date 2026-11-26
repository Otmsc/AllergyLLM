import { createRouter, createWebHistory } from 'vue-router'
import { auth } from '../stores/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/LoginView.vue'),
    meta: { public: true }
  },
  {
    path: '/',
    component: () => import('../components/AppLayout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('../views/HomeView.vue') },
      { path: 'profiles', name: 'profiles', component: () => import('../views/ProfilesView.vue') },
      { path: 'profiles/:id', name: 'profile-detail', component: () => import('../views/ProfileDetailView.vue') },
      { path: 'drugs', name: 'drugs', component: () => import('../views/DrugsView.vue') },
      { path: 'drugs/:id', name: 'drug-detail', component: () => import('../views/DrugDetailView.vue') },
      { path: 'screen', name: 'screen', component: () => import('../views/ScreenView.vue') },
      { path: 'screenings', name: 'screenings', component: () => import('../views/ScreeningsView.vue') },
      { path: 'screenings/:id', name: 'screening-detail', component: () => import('../views/ScreeningDetailView.vue') },
      { path: 'assistant', name: 'assistant', component: () => import('../views/AssistantView.vue') }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach((to) => {
  if (!to.meta.public && !auth.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && auth.token) {
    return { path: '/' }
  }
  return true
})

export default router
