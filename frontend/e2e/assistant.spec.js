import { test, expect } from '@playwright/test'
import { apiLogin, injectAuth } from './helpers'

test('SSE 科普问答 → 证据卡 → 多轮追问 → 历史会话清理（真实 DeepSeek）', async ({ page, request }) => {
  // 两次真实 DeepSeek 往返 + UI 操作，整体超时放宽到 5 分钟（断言不放宽）
  test.setTimeout(300_000)
  const session = await apiLogin(request, 'user')
  await injectAuth(page, session, { profileId: 1 })
  await page.goto('/assistant')

  // 意图路由是确定性规则（AgentOrchestrator.prepare）：含药品实体的问题走 DRUG_LOOKUP，
  // 不产生证据卡。选无药品实体、且在 RAG 语义评测集中有金标文档的科普问题，
  // 确定性路由到 KNOWLEDGE_SEARCH，保证证据卡断言可重复。
  await page.fill('#ai-question', '牛奶过敏和乳糖不耐受是一回事吗')
  await page.getByRole('button', { name: '发送', exact: true }).click()
  await expect(page.locator('.chat__id')).toContainText('CONVERSATION')

  const firstAi = page.locator('.msg--ai').first()
  await expect(firstAi.getByRole('button', { name: '重新生成' })).toBeVisible({ timeout: 120_000 })
  const answerText = await firstAi.locator('.msg__markdown').innerText()
  expect(answerText.length).toBeGreaterThan(50)
  await expect(firstAi.locator('.evidence')).toBeVisible()
  const convText = await page.locator('.chat__id').innerText()

  await page.fill('#ai-question-chat', '那酸奶呢？')
  await page.getByRole('button', { name: '发送', exact: true }).click()
  const secondAi = page.locator('.msg--ai').nth(1)
  await expect(secondAi.getByRole('button', { name: '重新生成' })).toBeVisible({ timeout: 120_000 })
  expect(await page.locator('.chat__id').innerText()).toBe(convText)

  await page.getByRole('button', { name: '历史', exact: true }).click()
  const items = page.locator('.history__item')
  await expect(items.first()).toBeVisible()
  const before = await items.count()
  await page.locator('.history__del').first().click()
  await page.locator('.el-message-box').getByRole('button', { name: '删除', exact: true }).click()
  await expect(items).toHaveCount(before - 1)
})

test('话题门禁：无关问题确定性拒答，不调模型不出证据', async ({ page, request }) => {
  const session = await apiLogin(request, 'user')
  await injectAuth(page, session, { profileId: 1 })
  await page.goto('/assistant')

  await page.fill('#ai-question', '今天股市行情怎么样？')
  await page.getByRole('button', { name: '发送', exact: true }).click()
  const ai = page.locator('.msg--ai').first()
  await expect(ai.locator('.msg__markdown')).toContainText('服务范围内', { timeout: 30_000 })
  await expect(ai.locator('.evidence')).toHaveCount(0)
})
