import { describe, expect, it, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import AdminConversationsView from './AdminConversationsView.vue'
import { adminGetAiStats } from '../../api'

vi.mock('../../api', () => ({
  adminListAiConversations: vi.fn().mockResolvedValue({ items: [], total: 0 }),
  adminListAiMessages: vi.fn().mockResolvedValue({ items: [] }),
  adminListAiToolAudit: vi.fn().mockResolvedValue({ items: [] }),
  adminGetAiAuditPolicy: vi.fn().mockResolvedValue({ retentionDays: 90, cleanupEnabled: true }),
  adminCleanupAiAudit: vi.fn().mockResolvedValue({}),
  adminGetAiStats: vi.fn().mockResolvedValue({
    days: 7,
    tools: {
      total: 10, success: 8, failed: 1, denied: 1,
      successRate: 8 / 9, avgDurationMs: 120,
      perTool: [
        { toolName: 'KNOWLEDGE_SEARCH', total: 6, success: 5, failed: 1, denied: 0, avgDurationMs: 150 },
        { toolName: 'DRUG_LOOKUP', total: 4, success: 3, failed: 0, denied: 1, avgDurationMs: 75 }
      ]
    },
    completion: { conversations: 6, completed: 5, completionRate: 5 / 6 },
    llm: {
      calls: 12, promptTokens: 100000, completionTokens: 50000, totalTokens: 150000,
      estimatedCostYuan: 0.35, p50ElapsedMs: 800, p95ElapsedMs: 2400,
      p50FirstTokenMs: 300, p95FirstTokenMs: 900, perPurpose: []
    }
  })
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn() },
  ElMessageBox: { confirm: vi.fn().mockResolvedValue('confirm') }
}))

function mountView() {
  return mount(AdminConversationsView, {
    global: { stubs: { 'el-drawer': true } }
  })
}

describe('管理端 AI 质量统计带', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('挂载后按默认 7 天加载统计并渲染关键指标', async () => {
    const wrapper = mountView()
    await flushPromises()

    expect(adminGetAiStats).toHaveBeenCalledWith(7)
    const text = wrapper.text()
    expect(text).toContain('88.9%')
    expect(text).toContain('83.3%')
    expect(text).toContain('2400')
    expect(text).toContain('0.35')
    expect(text).toContain('知识库检索')
    wrapper.unmount()
  })

  it('切换统计窗口后重新请求对应天数', async () => {
    const wrapper = mountView()
    await flushPromises()

    await wrapper.get('[data-test="stats-days"]').setValue('30')
    await flushPromises()

    expect(adminGetAiStats).toHaveBeenCalledWith(30)
    wrapper.unmount()
  })

  it('统计接口失败时不阻塞会话列表', async () => {
    adminGetAiStats.mockRejectedValueOnce(new Error('stats down'))
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('没有符合条件的 AI 会话')
    wrapper.unmount()
  })
})
