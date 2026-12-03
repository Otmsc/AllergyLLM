import { reactive } from 'vue'

const KEY_MODE = 'allergy.uiMode'
const KEY_NAV = 'allergy.navCollapsed'

function readMode() {
  return localStorage.getItem(KEY_MODE) === 'full' ? 'full' : 'default'
}

export const prefs = reactive({
  uiMode: readMode(),
  navCollapsed: localStorage.getItem(KEY_NAV) === '1'
})

export function setUiMode(mode) {
  prefs.uiMode = mode === 'full' ? 'full' : 'default'
  localStorage.setItem(KEY_MODE, prefs.uiMode)
}

export function toggleUiMode() {
  setUiMode(prefs.uiMode === 'full' ? 'default' : 'full')
}

export function collapseNav() {
  prefs.navCollapsed = true
  localStorage.setItem(KEY_NAV, '1')
}

export function expandNav() {
  prefs.navCollapsed = false
  localStorage.setItem(KEY_NAV, '0')
}
