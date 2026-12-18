import { test, expect } from '@playwright/test'
import { loginViaUi } from './helpers'

test('首次登录进入协议页：勾选后同意建档', async ({ page }) => {
  await loginViaUi(page, 'user', { consent: false })
  await page.waitForURL(/\/consent/)
  const agreeBtn = page.getByRole('button', { name: '同意并开始建档' })
  await expect(agreeBtn).toBeDisabled()
  await page.check('.sign .check input')
  await expect(agreeBtn).toBeEnabled()
  await agreeBtn.click()
  await page.waitForURL('**/profile')
  const consent = await page.evaluate(() => localStorage.getItem('allergy.consent.v1'))
  expect(consent).toBe('1')
})

test('协议页选择暂不建档：进入只读药库浏览，不写同意标记', async ({ page }) => {
  await loginViaUi(page, 'user', { consent: false })
  await page.waitForURL(/\/consent/)
  await page.getByRole('button', { name: '暂不建档，先看看' }).click()
  await page.waitForURL('**/common-drugs')
  const consent = await page.evaluate(() => localStorage.getItem('allergy.consent.v1'))
  expect(consent).toBeNull()
})
