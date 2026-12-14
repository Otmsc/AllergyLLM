import { test, expect } from '@playwright/test'
import { apiLogin, injectAuth } from './helpers'

test('查药 → 候选 → 筛查：规则引擎高风险结论权威展示', async ({ page, request }) => {
  const session = await apiLogin(request, 'user')
  await injectAuth(page, session, { profileId: 1 })
  await page.goto('/search')

  await page.fill('#drugKeyword', '阿莫西林')
  const suggest = page.locator('.rx-suggest__row').first()
  await expect(suggest).toBeVisible()
  await suggest.click()
  await page.waitForURL(/\/candidates\?keyword=/)

  const cand = page.locator('.cand-row').first()
  await expect(cand).toBeVisible()
  await cand.click()
  await page.waitForURL(/\/result\/\d+/)

  await expect(page.locator('.verdict__cap')).toHaveText('VERDICT · 筛查结论')
  await expect(page.locator('.stamp')).toHaveText('高风险')
  await expect(page.locator('#ai-note')).toContainText('仅解释 · 不判定')
})
