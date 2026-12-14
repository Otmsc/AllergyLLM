import { test, expect } from '@playwright/test'
import { apiLogin, apiData, injectAuth, agentChatViaApi } from './helpers'

test('管理端会话审计：真实问答种数据 → 用户名过滤 → 消息/证据/工具审计', async ({ page, request }) => {
  test.setTimeout(240_000)
  const user = await apiLogin(request, 'user')
  // 与 assistant.spec.js 同口径：无药品实体的科普问题确定性走 KNOWLEDGE_SEARCH，
  // 审计抽屉才有「检索到的知识」证据区。
  const chat = await agentChatViaApi(request, user.token, '牛奶过敏和乳糖不耐受是一回事吗')
  expect(chat.conversationId).toBeTruthy()
  expect(chat.answer.length).toBeGreaterThan(0)

  try {
    const admin = await apiLogin(request, 'admin')
    await injectAuth(page, admin)
    await page.goto('/admin/conversations')

    await expect(page.locator('.admin-note').filter({ hasText: '审计数据保留' })).toBeVisible()

    await page.fill('#audit-username', 'user')
    const row = page.locator('.admin-row').filter({ hasText: new RegExp(`ID ${chat.conversationId}(?!\\d)`) })
    await expect(row).toBeVisible()
    await row.getByRole('button', { name: '查看' }).click()

    const drawer = page.locator('.el-drawer')
    await expect(drawer.locator('.audit-msg').first()).toBeVisible()
    expect(await drawer.locator('.audit-msg').count()).toBeGreaterThanOrEqual(2)
    await expect(drawer.locator('.audit-evidence__cap')).toContainText('检索到的知识')
    await expect(drawer.locator('.audit-tools__cap')).toContainText('工具调用审计')
    expect(await drawer.locator('.audit-tools__row').count()).toBeGreaterThanOrEqual(1)
  } finally {
    if (chat.conversationId) {
      await apiData(request, 'DELETE', `/ai/conversations/${chat.conversationId}`, { token: user.token })
    }
  }
})
