import { test, expect } from '@playwright/test'
import { APP_ORIGIN, apiData, apiLogin, injectAuth, uniqueName } from './helpers'

test('新建档案 → 切换 → 添加过敏原（BUG-056 回归）', async ({ page, request }) => {
  const session = await apiLogin(request, 'user')
  await injectAuth(page, session, { profileId: 1 })
  await page.goto('/profile')

  const name = uniqueName('E2E档案')
  await page.getByRole('button', { name: '＋ 新建档案' }).click()
  const dialog = page.locator('.el-dialog').filter({ hasText: '新建档案' })
  await dialog.locator('input[placeholder="例如：妈妈的过敏档案"]').fill(name)
  await dialog.locator('select').selectOption('PARENT')
  await dialog.getByRole('button', { name: '创建', exact: true }).click()
  await expect(dialog).toBeHidden()

  const opt = page.locator('.profiles__opt').filter({ hasText: name })
  await expect(opt).toBeVisible()
  await opt.click()
  await expect(page.locator('.filehead h1')).toContainText(name)

  await page.getByRole('button', { name: '＋ 新增过敏原' }).click()
  const drawer = page.locator('.allergen-drawer')
  await drawer.locator('input[placeholder="搜索过敏原，如 青霉素 / 磺胺 / 乳糖"]').fill('磺胺')
  await drawer.locator('.allergen-opt').filter({ hasText: '磺胺' }).first().click()
  await drawer.locator('.chip').filter({ hasText: '皮疹' }).click()
  await drawer.locator('.sev-pick__opt').filter({ hasText: '中度' }).click()
  await drawer.getByRole('button', { name: '保存这条记录' }).click()
  await expect(page.locator('.allerg__nm').filter({ hasText: '磺胺' })).toBeVisible()

  // 清理：删除本次创建的档案
  const data = await apiData(request, 'GET', '/profiles', { token: session.token })
  const list = Array.isArray(data) ? data : (data.items || [])
  const created = list.find((p) => p.profileName === name)
  expect(created).toBeTruthy()
  await apiData(request, 'DELETE', `/profiles/${created.profileId}`, { token: session.token })
})

test('家属邀请全链路：生成 → 复制 → 接受 → 备注 → 改权限 → 移除（BUG-057/059 回归）', async ({ page, request, context }) => {
  await context.grantPermissions(['clipboard-read', 'clipboard-write'], { origin: APP_ORIGIN })
  const user = await apiLogin(request, 'user')
  const admin = await apiLogin(request, 'admin')

  const name = uniqueName('E2E邀请')
  const created = await apiData(request, 'POST', '/profiles', {
    token: user.token,
    data: { profileName: name, relationToOwner: 'OTHER', isDefault: 0 }
  })
  const profileId = created.profileId ?? created
  expect(profileId).toBeTruthy()

  await injectAuth(page, user, { profileId })
  await page.goto('/profile')
  await expect(page.locator('.filehead h1')).toContainText(name)

  await page.getByRole('button', { name: '＋ 生成邀请码' }).click()
  const drawer = page.locator('.el-drawer').filter({ hasText: '生成家属邀请码' })
  await drawer.getByRole('button', { name: '生成邀请码', exact: true }).click()
  const codeInput = drawer.locator('textarea.invite-code')
  await expect(codeInput).toBeVisible()
  const code = await codeInput.inputValue()
  expect(code.length).toBeGreaterThan(8)

  await drawer.getByRole('button', { name: '复制邀请码' }).click()
  await expect(page.locator('.el-message').last()).toContainText('邀请码已复制')
  const clipboard = await page.evaluate(() => navigator.clipboard.readText())
  expect(clipboard).toBe(code)

  await apiData(request, 'POST', '/family/accept', { token: admin.token, data: { inviteCode: code } })
  await page.reload()
  const memberRow = page.locator('.member-row').filter({ hasText: 'admin' })
  await expect(memberRow).toBeVisible()

  await memberRow.getByRole('button', { name: '备注' }).click()
  const remarkBox = page.locator('.el-message-box')
  await remarkBox.locator('input').fill('E2E备注')
  await remarkBox.getByRole('button', { name: '保存', exact: true }).click()
  await expect(page.locator('.member-remark')).toContainText('E2E备注')

  await memberRow.locator('select').selectOption('EDIT')
  await expect(page.locator('.el-message').last()).toContainText('已更新家属权限')

  await memberRow.getByRole('button', { name: '移除', exact: true }).click()
  await page.locator('.el-message-box').getByRole('button', { name: '移除', exact: true }).click()
  await expect(page.locator('.el-message').last()).toContainText('已移除')
  await expect(memberRow).toContainText('已撤销')

  await apiData(request, 'DELETE', `/profiles/${profileId}`, { token: user.token })
})
