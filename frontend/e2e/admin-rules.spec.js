import { test, expect } from '@playwright/test'
import { apiLogin, apiData, injectAuth, uniqueName } from './helpers'

test('管理端规则审核：筛选 → 新建待审核 → 驳回闭环', async ({ page, request }) => {
  const session = await apiLogin(request, 'admin')
  const token = session.token

  // 后端查重不区分审核状态（AdminKnowledgeService.createRule），驳回的 E2E 规则
  // 会永久占用「成分+过敏原+匹配方式」组合。先经 API 取全量规则与下拉同口径的
  // 前 50 条基础数据，算出一个空闲组合，保证本测试可重复执行。
  const ingredients = await apiData(request, 'GET', '/admin/ingredients', { token, params: { page: 1, size: 50 } })
  const allergens = await apiData(request, 'GET', '/admin/allergens', { token, params: { page: 1, size: 50 } })
  expect(ingredients.items.length).toBeGreaterThan(0)
  expect(allergens.items.length).toBeGreaterThan(0)

  const used = new Set()
  for (let p = 1; ; p++) {
    const view = await apiData(request, 'GET', '/admin/rules', { token, params: { page: p, size: 50 } })
    for (const r of view.items) used.add(`${r.ingredientId}:${r.allergenId}:${r.matchType}`)
    if (!view.items.length || p * 50 >= view.total) break
  }
  const ingredient = ingredients.items[0]
  const allergen = allergens.items.find(
    (a) => !used.has(`${ingredient.ingredientId}:${a.allergenId}:UNCERTAIN`)
  )
  expect(allergen, '前 50 条过敏原中已无空闲的 UNCERTAIN 组合，需清理隔离库 E2E 规则').toBeTruthy()

  await injectAuth(page, session)
  await page.goto('/admin/rules')

  await page.locator('#rule-status').selectOption('APPROVED')
  const note = page.locator('.admin-note').filter({ hasText: '条规则' })
  await expect(note).toBeVisible()
  const totalMatch = (await note.textContent()).match(/共 (\d+) 条规则/)
  expect(Number(totalMatch?.[1])).toBeGreaterThan(0)

  // 新建规则只进待审核队列，驳回后不参与用户端筛查，不污染 APPROVED 规则集
  const basis = uniqueName('E2E依据')
  await page.getByRole('button', { name: '新建规则' }).click()
  const modal = page.locator('.admin-modal')
  await expect(modal).toBeVisible()
  await expect.poll(() => modal.locator('#rule-ingredient option').count()).toBeGreaterThan(1)
  await expect.poll(() => modal.locator('#rule-allergen option').count()).toBeGreaterThan(1)
  await modal.locator('#rule-ingredient').selectOption(String(ingredient.ingredientId))
  await modal.locator('#rule-allergen').selectOption(String(allergen.allergenId))
  await modal.locator('#rule-match').selectOption('UNCERTAIN')
  await modal.locator('#rule-risk').selectOption('UNKNOWN')
  await modal.locator('#rule-basis').fill(basis)
  await modal.getByRole('button', { name: '提交为待审核' }).click()
  await expect(modal).toBeHidden()
  await expect(page.locator('.el-message').last()).toContainText('规则已提交')

  await page.locator('#rule-status').selectOption('PENDING')
  await page.fill('#rule-keyword', basis)
  const row = page.locator('.admin-row').filter({ hasText: basis })
  await expect(row).toBeVisible()
  await expect(row).toContainText('待审核')

  await row.getByRole('button', { name: '驳回' }).click()
  const box = page.locator('.el-message-box')
  await box.locator('input').fill('E2E 自动化测试数据，依据不足，驳回')
  await box.getByRole('button', { name: '驳回', exact: true }).click()
  await expect(page.locator('.el-message').last()).toContainText('规则已驳回')

  await page.locator('#rule-status').selectOption('REJECTED')
  const rejected = page.locator('.admin-row').filter({ hasText: basis })
  await expect(rejected).toBeVisible()
  await expect(rejected).toContainText('已驳回')
})
