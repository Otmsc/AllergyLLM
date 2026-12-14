import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import RiskResultCard from './RiskResultCard.vue'

function details(riskState, riskLevel, hits = [], unknownInfo = null) {
  return {
    drugId: 1,
    drugName: '阿莫西林胶囊',
    engineMatchStatus: 'MATCHED',
    riskLevel,
    matchedCount: hits.length,
    resultSummary: '命中青霉素类过敏规则',
    riskState,
    riskStateText: '已发现明确匹配，存在过敏风险',
    nextStep: '建议暂停用药并咨询医生或药师',
    unknownInfo,
    hits
  }
}

describe('RiskResultCard', () => {
  it('渲染药品名与高风险状态（明确匹配）', () => {
    const wrapper = mount(RiskResultCard, {
      props: {
        details: details('CONFIRMED_MATCH', 'HIGH', [
          {
            ingredientName: '阿莫西林',
            allergenName: '青霉素类',
            matchType: 'DIRECT',
            matchBasis: '结构同源',
            sourceTitle: '药典规则',
            reason: '成分与过敏原在已审核规则中匹配'
          }
        ])
      }
    })
    expect(wrapper.text()).toContain('阿莫西林胶囊')
    expect(wrapper.text()).toContain('已发现明确匹配')
    expect(wrapper.text()).toContain('阿莫西林')
    expect(wrapper.text()).toContain('青霉素类')
    expect(wrapper.text()).toContain('直接对应')
    expect(wrapper.text()).toContain('规则引擎')
    expect(wrapper.classes()).toContain('risk-card--high')
  })

  it('交叉反应渲染为需进一步核实（中风险）', () => {
    const wrapper = mount(RiskResultCard, {
      props: {
        details: details('NEEDS_VERIFICATION', 'MEDIUM', [
          { ingredientName: '头孢克肟', allergenName: '青霉素类', matchType: 'CROSS_REACTIVITY' }
        ])
      }
    })
    expect(wrapper.text()).toContain('需进一步核实')
    expect(wrapper.text()).toContain('交叉反应')
    expect(wrapper.classes()).toContain('risk-card--medium')
  })

  it('未命中必须提示「≠安全」', () => {
    const wrapper = mount(RiskResultCard, {
      props: { details: details('NO_KNOWN_MATCH', 'UNKNOWN', []) }
    })
    expect(wrapper.text()).toContain('未发现已知匹配')
    expect(wrapper.text()).toContain('≠安全')
    expect(wrapper.classes()).toContain('risk-card--safe')
  })

  it('信息不足渲染灰色卡片', () => {
    const wrapper = mount(RiskResultCard, {
      props: { details: details('INSUFFICIENT_INFO', 'UNKNOWN', [], '缺少成分数据') }
    })
    expect(wrapper.text()).toContain('信息不足')
    expect(wrapper.text()).toContain('缺少成分数据')
    expect(wrapper.classes()).toContain('risk-card--unknown')
  })

  it('无数据时不渲染', () => {
    const wrapper = mount(RiskResultCard, { props: { details: null, result: null } })
    expect(wrapper.find('.risk-card').exists()).toBe(false)
  })
})
