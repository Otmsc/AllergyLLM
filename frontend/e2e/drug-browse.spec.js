import { test, expect } from '@playwright/test'
import { apiLogin, injectAuth } from './helpers'

test('常见药品：真实图片加载（BUG-050 回归）→ 详情 → 本地防抖筛选', async ({ page, request }) => {
  const session = await apiLogin(request, 'user')
  await injectAuth(page, session, { profileId: 1 })
  await page.goto('/common-drugs')
  await expect(page.locator('.ledger-row--link').first()).toBeVisible()

  // 至少一张已加载且非占位图的真实药品图（懒加载，轮询等待）
  await expect.poll(async () => page.evaluate(() =>
    [...document.querySelectorAll('img.drug-thumb')]
      .filter((i) => i.naturalWidth > 0 && !i.src.includes('drug-placeholder.svg')).length
  ), { timeout: 15_000 }).toBeGreaterThan(0)

  await page.locator('.ledger-row--link').first().click()
  await page.waitForURL(/\/drugs\/\d+/)
  await expect(page.locator('.detail-title')).not.toBeEmpty()
  await expect.poll(async () => page.evaluate(() => {
    const img = document.querySelector('.drug-photo img')
    return img ? img.naturalWidth : 0
  }), { timeout: 15_000 }).toBeGreaterThan(0)
  await expect(page.getByText('说明书信息').first()).toBeVisible()

  await page.goto('/common-drugs')
  await page.locator('input[placeholder="在本地药库内再筛一次..."]').fill('阿莫西林')
  await expect(page.locator('.ledger-row--link').first()).toContainText('阿莫西林')
})
