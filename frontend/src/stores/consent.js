import { reactive } from 'vue'
import { getConsent } from '../api'
import { auth } from './auth'

// 评审 P0-4：同意以服务端 GET /users/me/consent 为唯一事实来源，
// localStorage 键 allergy.consent.v1 保留为离线兜底镜像（兼容旧版本）。
const MIRROR_KEY = 'allergy.consent.v1'

export const consent = reactive({
  agreed: localStorage.getItem(MIRROR_KEY) === '1',
  version: null,
  agreedAt: null,
  withdrawnAt: null,
  // 是否已与服务端同步（含同步时的账号，切换账号后需重新同步）
  synced: false,
  userId: null
})

function writeMirror(agreed) {
  if (agreed) localStorage.setItem(MIRROR_KEY, '1')
  else localStorage.removeItem(MIRROR_KEY)
}

/** 将服务端 ConsentView 应用到本地状态，并同步镜像。 */
export function applyConsentView(view) {
  if (!view) return
  consent.agreed = Boolean(view.agreed)
  consent.version = view.version ?? null
  consent.agreedAt = view.agreedAt ?? null
  consent.withdrawnAt = view.withdrawnAt ?? null
  consent.synced = true
  consent.userId = auth.user?.userId ?? null
  writeMirror(consent.agreed)
}

/**
 * 从服务端同步同意状态；失败时退回本机镜像（仅兜底展示，不视为已同步）。
 * 返回服务端 view，失败返回 null。
 */
export async function syncConsent() {
  try {
    const view = await getConsent()
    applyConsentView(view)
    return view
  } catch {
    consent.agreed = localStorage.getItem(MIRROR_KEY) === '1'
    return null
  }
}

/** 退出登录 / 注销时清空同意状态与镜像。 */
export function resetConsent() {
  consent.agreed = false
  consent.version = null
  consent.agreedAt = null
  consent.withdrawnAt = null
  consent.synced = false
  consent.userId = null
  writeMirror(false)
}

// ------------------------------ 路由分流 ------------------------------
// 只读浏览页不受同意限制；健康页（档案/记录/筛查结果/候选）需先完成单独同意。
const BROWSE_PREFIXES = ['/common-drugs', '/search', '/drugs', '/knowledge-graph']
const HEALTH_PREFIXES = ['/profile', '/records', '/candidates', '/result', '/plans', '/follow-up', '/family']

function matchPrefix(path, prefixes) {
  return prefixes.some((prefix) => path === prefix || path.startsWith(`${prefix}/`))
}

export function isBrowsePath(path) {
  return matchPrefix(String(path || ''), BROWSE_PREFIXES)
}

export function isHealthPath(path) {
  return matchPrefix(String(path || ''), HEALTH_PREFIXES)
}

/** 仅允许站内相对路径作为 redirect 目标，防开放重定向。 */
export function safeRedirectPath(value) {
  const path = String(value || '')
  if (!path.startsWith('/') || path.startsWith('//')) return ''
  return path
}