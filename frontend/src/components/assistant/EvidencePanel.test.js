import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { ElCollapse, ElCollapseItem } from 'element-plus'
import EvidencePanel from './EvidencePanel.vue'

function mountPanel(evidence) {
  return mount(EvidencePanel, {
    props: { evidence },
    global: {
      components: { ElCollapse, ElCollapseItem }
    }
  })
}

describe('EvidencePanel', () => {
  it('展示来源名称、文档标题、片段与审核状态', () => {
    const wrapper = mountPanel([
      {
        type: 'DOCUMENT',
        title: '阿莫西林胶囊说明书',
        sourceName: '国家药品监督管理局药品说明书',
        sourceType: 'DRUG_LABEL',
        reviewStatus: 'APPROVED',
        formal: true,
        snippet: '对青霉素过敏者禁用。'
      }
    ])
    expect(wrapper.text()).toContain('阿莫西林胶囊说明书')
    expect(wrapper.text()).toContain('国家药品监督管理局药品说明书')
    expect(wrapper.text()).toContain('已审核')
    expect(wrapper.text()).toContain('对青霉素过敏者禁用。')
    expect(wrapper.text()).toContain('DRUG_LABEL')
  })

  it('未审核证据显示未审核状态码', () => {
    const wrapper = mountPanel([
      { type: 'DOCUMENT', title: '待审文档', sourceName: '来源 X', reviewStatus: 'PENDING', formal: false }
    ])
    expect(wrapper.text()).toContain('PENDING')
  })

  it('空证据列表不渲染', () => {
    const wrapper = mountPanel([])
    expect(wrapper.find('.evidence').exists()).toBe(false)
  })

  it('外部证据标注外部类型与未审核状态', () => {
    const wrapper = mountPanel([
      {
        type: 'EXTERNAL',
        title: '芒果过敏科普',
        sourceName: 'example.com',
        sourceType: 'WEB',
        reviewStatus: 'UNVERIFIED',
        formal: false,
        url: 'https://example.com/mango',
        snippet: '芒果可能含漆酚类物质。'
      }
    ])
    expect(wrapper.text()).toContain('外部')
    expect(wrapper.text()).toContain('未审核')
    expect(wrapper.find('.evidence__status.is-unverified').exists()).toBe(true)
    expect(wrapper.find('a').attributes('href')).toBe('https://example.com/mango')
  })

  it('无证据时不渲染任何提示框（v0.10.4 身份净化）', () => {
    const wrapper = mountPanel([])
    expect(wrapper.find('.evidence').exists()).toBe(false)
    expect(wrapper.find('.evidence__none').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('未经审核')
  })

  it('空证据列表无论来源均不渲染提示', () => {
    const wrapper = mountPanel([])
    expect(wrapper.find('.evidence__none').exists()).toBe(false)
    expect(wrapper.text()).toBe('')
  })
})
