import { test, expect } from '@playwright/test'
import { apiLogin, injectAuth, uniqueName } from './helpers'

test('管理端药品：防抖搜索 → 新增 → 编辑停用 → 成分关联查看', async ({ page, request }) => {
  const session = await apiLogin(request, 'admin')
  await injectAuth(page, session)
  await page.goto('/admin/drugs')

  await page.fill('#drug-keyword', '阿莫西林')
  await expect(page.locator('.admin-row').filter({ hasText: '阿莫西林' }).first()).toBeVisible()

  const name = uniqueName('E2E药')
  await page.getByRole('button', { name: '新增药品' }).click()
  let modal = page.locator('.admin-modal')
  await modal.locator('#drug-generic').fill(name)
  await modal.locator('#drug-form').fill('片剂')
  await modal.locator('#drug-manufacturer').fill('E2E厂商')
  await modal.getByRole('button', { name: '保存', exact: true }).click()
  await expect(page.locator('.el-message').last()).toContainText('药品已新增')

  await page.fill('#drug-keyword', name)
  const row = page.locator('.admin-row').filter({ hasText: name })
  await expect(row).toBeVisible()
  await row.getByRole('button', { name: '编辑' }).click()
  modal = page.locator('.admin-modal')
  await modal.locator('#drug-manufacturer').fill('E2E厂商改')
  await modal.locator('#drug-status').selectOption('0')
  await modal.getByRole('button', { name: '保存', exact: true }).click()
  await expect(page.locator('.el-message').last()).toContainText('药品已更新')
  await expect(row).toContainText('E2E厂商改')
  await expect(row).toContainText('停用')

  await page.fill('#drug-keyword', '阿莫西林')
  const amox = page.locator('.admin-row').filter({ hasText: '阿莫西林' }).first()
  await expect(amox).toBeVisible()
  await amox.getByRole('button', { name: '成分' }).click()
  modal = page.locator('.admin-modal')
  await expect(modal.locator('.admin-row').first()).toBeVisible()
  expect(await modal.locator('.admin-row').count()).toBeGreaterThanOrEqual(2)
  await modal.locator('.admin-modal__close').click()
  await expect(modal).toBeHidden()
})
