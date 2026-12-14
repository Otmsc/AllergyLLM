import { test, expect } from '@playwright/test'
import { ACCOUNTS, apiLogin, loginViaUi } from './helpers'

test('错误密码：弹后端文案并停留登录页（BUG-053 回归）', async ({ page }) => {
  await page.goto('/login')
  await page.fill('#username', ACCOUNTS.user.username)
  await page.fill('#password', 'wrong-password-e2e')
  await page.check('.login-sheet .check input')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page.locator('.el-message')).toContainText('用户名或密码错误')
  await expect(page).toHaveURL(/\/login/)
})

test('user 登录跳转档案页', async ({ page }) => {
  await loginViaUi(page, 'user')
  await page.waitForURL('**/profile')
  await expect(page.locator('.filehead')).toBeVisible()
})

test('admin 登录跳转管理总览', async ({ page }) => {
  await loginViaUi(page, 'admin')
  await page.waitForURL('**/admin/overview')
  await expect(page.locator('.admin-title')).toBeVisible()
})

test('未登录访问受保护页：重定向登录页并携带 redirect', async ({ page }) => {
  await page.goto('/records')
  await page.waitForURL(/\/login\?redirect=/)
  // Vue Router 不对 query 中的斜杠做百分号编码，用 URL 解析断言语义而非编码形式
  const url = new URL(page.url())
  expect(url.pathname).toBe('/login')
  expect(url.searchParams.get('redirect')).toBe('/records')
})

test('失效 token：清态跳回登录页（DEC-055 回归）', async ({ page, request }) => {
  const session = await apiLogin(request, 'user')
  // 不能用 injectAuth（addInitScript 每次导航都会重新注入，401 清态后又被写回）。
  // 先加载同源文档，再一次性写入失效 token，随后导航触发 401 清态。
  await page.goto('/login')
  await page.evaluate((user) => {
    localStorage.setItem('allergy_token', 'invalid-token-e2e')
    localStorage.setItem('allergy_user', JSON.stringify(user))
    localStorage.setItem('allergy.consent.v1', '1')
    localStorage.setItem('allergy.activeProfileId', '1')
  }, session.user)
  await page.goto('/profile')
  await page.waitForURL(/\/login/)
  const token = await page.evaluate(() => localStorage.getItem('allergy_token'))
  expect(token).toBeNull()
})
