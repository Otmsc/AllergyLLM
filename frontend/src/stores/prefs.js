import { reactive } from 'vue'

const KEY_NAV = 'allergy.sidebarCollapsed'

export const prefs = reactive({
  navCollapsed: localStorage.getItem(KEY_NAV) === '1'
})

export function collapseNav() {
  prefs.navCollapsed = true
  localStorage.setItem(KEY_NAV, '1')
}

export function expandNav() {
  prefs.navCollapsed = false
  localStorage.setItem(KEY_NAV, '0')
}
