import { describe, expect, it, vi, beforeEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import AdminAiQualityPanel from './AdminAiQualityPanel.vue'
import { adminGetAiStats, adminCleanupAiAudit } from '../api'
import { ElMessageBox } from 'element-plus'

vi.mock('../api', () => ({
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
  }),
  adminGetAiAuditPolicy: vi.fn().mockResolvedValue({ retentionDays: 90, cleanupEnabled: true }),
  adminCleanupAiAudit: vi.fn().mockResolvedValue({ conversations: 1, messages: 2, toolLogs: 3 })
}))

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn() },
  ElMessageBox: { confirm: vi.fn().mockResolvedValue('confirm') }
}))

describe('管理端概览 · AI 质量统计面板', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('挂载后按默认 7 天加载统计并渲染关键指标与保留策略', async () => {
    const wrapper = mount(AdminAiQualityPanel)
    await flushPromises()

    expect(adminGetAiStats).toHaveBeenCalledWith(7)
    const text = wrapper.text()
    expect(text).toContain('88.9%')
    expect(text).toContain('83.3%')
    expect(text).toContain('2400')
    expect(text).toContain('0.35')
    expect(text).toContain('知识库检索')
    expect(text).toContain('审计数据保留 90 天')
    expect(text).toContain('清理过期数据')
    wrapper.unmount()
  })

  it('切换统计窗口后重新请求对应天数', async () => {
    const wrapper = mount(AdminAiQualityPanel)
    await flushPromises()

    await wrapper.get('[data-test="stats-days"]').setValue('30')
    await flushPromises()

    expect(adminGetAiStats).toHaveBeenCalledWith(30)
    wrapper.unmount()
  })

  it('清理过期数据需二次确认，完成后调用清理接口并刷新统计', async () => {
    const wrapper = mount(AdminAiQualityPanel)
    await flushPromises()

    await wrapper.findAll('button').find((b) => b.text().includes('清理过期数据')).trigger('click')
    await flushPromises()

    expect(ElMessageBox.confirm).toHaveBeenCalled()
    expect(adminCleanupAiAudit).toHaveBeenCalledTimes(1)
    expect(adminGetAiStats).toHaveBeenCalledTimes(2)
    wrapper.unmount()
  })

  it('统计接口失败时仍显示保留策略与清理入口', async () => {
    adminGetAiStats.mockRejectedValueOnce(new Error('stats down'))
    const wrapper = mount(AdminAiQualityPanel)
    await flushPromises()

    const text = wrapper.text()
    expect(text).toContain('审计数据保留 90 天')
    expect(text).toContain('清理过期数据')
    expect(text).not.toContain('88.9%')
    wrapper.unmount()
  })
})
