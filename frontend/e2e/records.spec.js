import { test, expect } from '@playwright/test'
import { apiLogin, injectAuth, uniqueName } from './helpers'

test('用药记录与反应日志：录入 → 展示 → 删除', async ({ page, request }) => {
  const session = await apiLogin(request, 'user')
  await injectAuth(page, session, { profileId: 1 })
  await page.goto('/records')

  const medName = uniqueName('E2E药')
  await page.getByRole('button', { name: '＋ 新增用药记录' }).click()
  let dlg = page.getByRole('dialog')
  await dlg.locator('#medDrugName').fill(medName)
  await dlg.locator('#medDose').fill('每次 1 片')
  await dlg.locator('#medStatus').selectOption('CURRENT')
  await dlg.getByRole('button', { name: '保存', exact: true }).click()
  const medRow = page.locator('.rec-row').filter({ hasText: medName })
  await expect(medRow).toBeVisible()

  await page.getByRole('button', { name: '＋ 记录一次反应' }).click()
  dlg = page.getByRole('dialog')
  await dlg.locator('#reactionSymptom').fill('E2E症状：轻微皮疹')
  await dlg.locator('#reactionDrug').fill(medName)
  await dlg.locator('.sev-pick__opt').filter({ hasText: '轻度' }).click()
  await dlg.getByRole('button', { name: '保存', exact: true }).click()
  const rxRow = page.locator('.rec-row--reaction').filter({ hasText: 'E2E症状' })
  await expect(rxRow).toBeVisible()

  await rxRow.getByRole('button', { name: '删除' }).click()
  await page.locator('.el-message-box').getByRole('button', { name: '删除', exact: true }).click()
  await expect(page.locator('.el-message').last()).toContainText('已删除反应日志')
  await expect(rxRow).toHaveCount(0)

  await medRow.getByRole('button', { name: '删除' }).click()
  await page.locator('.el-message-box').getByRole('button', { name: '删除', exact: true }).click()
  await expect(page.locator('.el-message').last()).toContainText('已删除用药记录')
  await expect(medRow).toHaveCount(0)
})
