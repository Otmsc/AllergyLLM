import { describe, expect, it, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import AdminUserMedicationsDialog from './AdminUserMedicationsDialog.vue'
import AdminUserConversationsDialog from './AdminUserConversationsDialog.vue'
import AdminUsersView from '../views/admin/AdminUsersView.vue'
import {
  adminListMedications,
  adminListAiConversations,
  adminListAiMessages,
  adminListUsers
} from '../api'

const { MEDICATION_ROW, CONVERSATION_ROW } = vi.hoisted(() => ({
  MEDICATION_ROW: {
    medicationId: 11, profileId: 3, profileName: '主档案', drugName: '阿莫西林胶囊',
    doseDesc: '0.25g', frequencyDesc: '每日3次', startDate: '2026-12-01', endDate: null,
    medicationStatus: 'CURRENT', createdAt: '2026-12-01 08:00:00',
    reactionCount: 1, highestSeverity: 'HIGH', latestReactionAt: '2026-12-02 09:00:00', latestSymptom: '皮疹'
  },
  CONVERSATION_ROW: {
    conversationId: 5, userId: 7, title: '阿莫西林过敏', messageCount: 4, recordStatus: 1,
    createdAt: '2026-12-01 10:00:00', updatedAt: '2026-12-01 10:05:00'
  }
}))

vi.mock('../api', () => ({
  adminListMedications: vi.fn().mockResolvedValue({ total: 1, items: [MEDICATION_ROW] }),
  adminListAiConversations: vi.fn().mockResolvedValue({ total: 1, items: [CONVERSATION_ROW] }),
  adminListAiMessages: vi.fn().mockResolvedValue({ items: [] }),
  adminListAiToolAudit: vi.fn().mockResolvedValue({ items: [] }),
  adminListUsers: vi.fn().mockResolvedValue({
    total: 1,
    items: [{ userId: 7, username: 'user1', roleCode: 'USER', phone: '13800000000', email: '', accountStatus: 1, lastLoginAt: null }]
  }),
  adminUpdateUserStatus: vi.fn().mockResolvedValue({})
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn() },
  ElMessageBox: { confirm: vi.fn().mockResolvedValue('confirm') }
}))

const stubs = {
  'el-dialog': { template: '<div class="dialog-stub"><slot /></div>' },
  'el-drawer': { template: '<div class="drawer-stub"><slot /></div>' }
}

describe('用户管理 · 用药记录弹窗', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('打开时按 userId 分页加载并渲染用药记录', async () => {
    const wrapper = mount(AdminUserMedicationsDialog, {
      props: { modelValue: false, user: { userId: 7, username: 'user1' } },
      global: { stubs }
    })
    await wrapper.setProps({ modelValue: true })
    await flushPromises()

    expect(adminListMedications).toHaveBeenCalledWith({ userId: 7, page: 1, size: 10 })
    const text = wrapper.text()
    expect(text).toContain('user1（#7）')
    expect(text).toContain('阿莫西林胶囊')
    expect(text).toContain('主档案')
    expect(text).toContain('共 1 条')
    expect(text).toContain('1 / 1')
    wrapper.unmount()
  })

  it('点击下一页按第二页重新请求', async () => {
    adminListMedications
      .mockResolvedValueOnce({ total: 23, items: [MEDICATION_ROW] })
      .mockResolvedValueOnce({ total: 23, items: [] })
    const wrapper = mount(AdminUserMedicationsDialog, {
      props: { modelValue: true, user: { userId: 7, username: 'user1' } },
      global: { stubs }
    })
    await flushPromises()

    const next = wrapper.findAll('button').find((b) => b.text() === '下一页')
    await next.trigger('click')
    await flushPromises()

    expect(adminListMedications).toHaveBeenLastCalledWith({ userId: 7, page: 2, size: 10 })
    wrapper.unmount()
  })
})

describe('用户管理 · AI 对话弹窗', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    adminListAiConversations.mockResolvedValue({ total: 1, items: [CONVERSATION_ROW] })
  })

  it('打开时按 userId 分页加载会话，并可进入会话消息抽屉', async () => {
    const wrapper = mount(AdminUserConversationsDialog, {
      props: { modelValue: true, user: { userId: 7, username: 'user1' } },
      global: { stubs }
    })
    await flushPromises()

    expect(adminListAiConversations).toHaveBeenCalledWith({ userId: 7, page: 1, size: 10 })
    expect(wrapper.text()).toContain('user1（#7）')
    expect(wrapper.text()).toContain('共 1 个会话')
    expect(wrapper.text()).toContain('阿莫西林过敏')
    expect(wrapper.text()).toContain('进行中')

    const viewBtn = wrapper.findAll('button').find((b) => b.text() === '查看消息')
    await viewBtn.trigger('click')
    await flushPromises()

    expect(adminListAiMessages).toHaveBeenCalledWith(5, { page: 1, size: 200 })
    expect(wrapper.text()).toContain('会话 5')
    wrapper.unmount()
  })
})

describe('用户管理页行操作', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('每行保留停用按钮并新增用药记录 / AI 对话按钮，点击后打开对应弹窗', async () => {
    const wrapper = mount(AdminUsersView, {
      global: {
        stubs: {
          AdminUserMedicationsDialog: {
            name: 'AdminUserMedicationsDialog',
            props: ['modelValue', 'user'],
            template: '<div class="med-dialog-stub" />'
          },
          AdminUserConversationsDialog: {
            name: 'AdminUserConversationsDialog',
            props: ['modelValue', 'user'],
            template: '<div class="conv-dialog-stub" />'
          }
        }
      }
    })
    await flushPromises()

    const text = wrapper.text()
    expect(text).toContain('user1')
    expect(text).toContain('用药记录')
    expect(text).toContain('AI 对话')
    expect(text).toContain('停用')

    const medBtn = wrapper.findAll('button').find((b) => b.text() === '用药记录')
    await medBtn.trigger('click')
    const medDialog = wrapper.findComponent({ name: 'AdminUserMedicationsDialog' })
    expect(medDialog.props('modelValue')).toBe(true)
    expect(medDialog.props('user')).toMatchObject({ userId: 7, username: 'user1' })

    const convBtn = wrapper.findAll('button').find((b) => b.text() === 'AI 对话')
    await convBtn.trigger('click')
    const convDialog = wrapper.findComponent({ name: 'AdminUserConversationsDialog' })
    expect(convDialog.props('modelValue')).toBe(true)
    expect(convDialog.props('user')).toMatchObject({ userId: 7 })
    wrapper.unmount()
  })
})
