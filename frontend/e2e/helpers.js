import { expect } from '@playwright/test'

export const API_BASE = (process.env.E2E_API_TARGET || 'http://127.0.0.1:8082') + '/api'
export const APP_ORIGIN = 'http://127.0.0.1:5174'

// 隔离库测试账号（口径同仓库既有脚本，仅种入 3307 隔离库）
export const ACCOUNTS = {
  user: { username: 'user', password: '123456' },
  admin: { username: 'admin', password: '123456' }
}

export function uniqueName(prefix) {
  return `${prefix}${Date.now().toString(36)}${Math.floor(Math.random() * 10000)}`
}

export async function apiLogin(request, role = 'user') {
  const res = await request.post(`${API_BASE}/auth/login`, { data: ACCOUNTS[role] })
  expect(res.status()).toBe(200)
  const body = await res.json()
  expect(body.code).toBe(0)
  return { token: body.data.token, user: body.data.user }
}

export async function apiJson(request, method, path, { token, data, params } = {}) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {}
  const res = await request.fetch(`${API_BASE}${path}`, { method, headers, data, params })
  let body = null
  try { body = await res.json() } catch { /* 非 JSON 响应 */ }
  return { status: res.status(), body }
}

export async function apiData(request, method, path, opts = {}) {
  const { status, body } = await apiJson(request, method, path, opts)
  expect(status).toBe(200)
  expect(body?.code).toBe(0)
  return body.data
}

// 直接注入登录态（localStorage 键与 stores/auth.js、stores/session.js 一致）
// 评审 P0-4：同意以服务端为准，注入时同步服务端同意状态，避免镜像与服务端不一致。
export async function injectAuth(page, session, { profileId, consent = true } = {}) {
  const headers = { Authorization: `Bearer ${session.token}` }
  if (consent) {
    await page.request.post(`${API_BASE}/users/me/consent`, { headers, data: { version: 'v2.0' } })
  } else {
    await page.request.post(`${API_BASE}/users/me/consent/withdraw`, { headers })
  }
  const payload = { token: session.token, user: session.user, profileId, consent }
  await page.addInitScript((p) => {
    localStorage.setItem('allergy_token', p.token)
    localStorage.setItem('allergy_user', JSON.stringify(p.user))
    if (p.consent) localStorage.setItem('allergy.consent.v1', '1')
    else localStorage.removeItem('allergy.consent.v1')
    if (p.profileId != null) localStorage.setItem('allergy.activeProfileId', String(p.profileId))
  }, payload)
}

export async function loginViaUi(page, role = 'user', { consent = true } = {}) {
  // 先以 API 登录设置服务端同意状态，保证 UI 登录后跳转分流确定（P0-4）
  const res = await page.request.post(`${API_BASE}/auth/login`, { data: ACCOUNTS[role] })
  const body = await res.json()
  const token = body?.data?.token
  if (token) {
    const headers = { Authorization: `Bearer ${token}` }
    if (consent) {
      await page.request.post(`${API_BASE}/users/me/consent`, { headers, data: { version: 'v2.0' } })
    } else {
      await page.request.post(`${API_BASE}/users/me/consent/withdraw`, { headers })
    }
  }
  if (consent) {
    await page.addInitScript(() => localStorage.setItem('allergy.consent.v1', '1'))
  }
  await page.goto('/login')
  await page.fill('#username', ACCOUNTS[role].username)
  await page.fill('#password', ACCOUNTS[role].password)
  await page.check('.login-sheet .check input')
  await page.getByRole('button', { name: '登录', exact: true }).click()
}

// 以 API 方式完成一次真实 Agent SSE 问答（用于给管理端审计页种数据）
export async function agentChatViaApi(request, token, message, conversationId) {
  const payload = { message }
  if (conversationId) payload.conversationId = conversationId
  const res = await request.post(`${API_BASE}/ai/agent/chat/stream`, {
    data: payload,
    headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
    timeout: 120_000
  })
  expect(res.status()).toBe(200)
  const text = await res.text()
  const events = []
  for (const block of text.split('\n\n')) {
    let event = 'message'
    const dataLines = []
    for (const line of block.split('\n')) {
      if (line.startsWith('event:')) event = line.slice(6).trim()
      else if (line.startsWith('data:')) dataLines.push(line.slice(5).trim())
    }
    if (!dataLines.length) continue
    let data = dataLines.join('\n')
    try { data = JSON.parse(data) } catch { /* 纯文本 */ }
    events.push({ event, data })
  }
  const meta = events.find((e) => e.event === 'meta')?.data || null
  const done = events.find((e) => e.event === 'done')?.data || null
  const answer = events
    .filter((e) => e.event === 'delta')
    .map((e) => (typeof e.data === 'object' ? e.data.text : e.data))
    .join('')
  return { events, meta, done, answer, conversationId: meta?.conversationId }
}
