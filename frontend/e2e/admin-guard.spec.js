import { test, expect } from '@playwright/test'
import { apiLogin, injectAuth } from './helpers'

test('普通用户访问 /admin 被重定向到档案页', async ({ page, request }) => {
  const session = await apiLogin(request, 'user')
  await injectAuth(page, session, { profileId: 1 })
  await page.goto('/admin')
  await page.waitForURL('**/profile')
})

test('未登录访问管理页：重定向登录页', async ({ page }) => {
  await page.goto('/admin/users')
  await page.waitForURL(/\/login\?redirect=/)
})

test('管理员可进入总览页', async ({ page, request }) => {
  const session = await apiLogin(request, 'admin')
  await injectAuth(page, session)
  await page.goto('/admin/overview')
  await expect(page.locator('.admin-title')).toBeVisible()
})
