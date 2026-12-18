import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ConfirmCard from './ConfirmCard.vue'

describe('ConfirmCard', () => {
  it('展示待确认用药记录内容并触发确认事件', async () => {
    const wrapper = mount(ConfirmCard, {
      props: {
        toolCalls: [
          {
            toolName: 'MEDICATION_DRAFT',
            status: 'SUCCESS',
            data: {
              drugName: '阿莫西林胶囊',
              doseDesc: '每次 0.5g',
              frequencyDesc: '每日两次',
              startDate: '2026-12-01',
              medicationStatus: 'CURRENT',
              confirmRequired: true
            }
          }
        ]
      },
      global: { stubs: { 'el-button': { template: '<button @click="$emit(\'click\')"><slot /></button>' } } }
    })
    expect(wrapper.text()).toContain('待确认记录')
    expect(wrapper.text()).toContain('阿莫西林胶囊')
    expect(wrapper.text()).toContain('每次 0.5g')
    expect(wrapper.text()).toContain('每日两次')

    await wrapper.find('button').trigger('click')
    expect(wrapper.emitted('confirm')).toBeTruthy()
  })

  it('提示整句确认、草稿保留 30 分钟与放弃方式', () => {
    const wrapper = mount(ConfirmCard, {
      props: {
        toolCalls: [{ toolName: 'MEDICATION_DRAFT', status: 'SUCCESS', data: { drugName: '阿莫西林胶囊' } }]
      },
      global: { stubs: { 'el-button': true } }
    })
    expect(wrapper.text()).toContain('整句回复「确认」')
    expect(wrapper.text()).toContain('30 分钟')
    expect(wrapper.text()).toContain('不记录')
    expect(wrapper.text()).toContain('回复其他内容不会写入')
  })

  it('展示待确认过敏反应记录', () => {
    const wrapper = mount(ConfirmCard, {
      props: {
        toolCalls: [
          {
            toolName: 'REACTION_DRAFT',
            status: 'SUCCESS',
            data: { symptomDesc: '全身起皮疹', drugName: '阿莫西林胶囊', severityCode: 'MEDIUM' }
          }
        ]
      }
    })
    expect(wrapper.text()).toContain('全身起皮疹')
    expect(wrapper.text()).toContain('MEDIUM')
  })

  it('展示已写入成功结果', () => {
    const wrapper = mount(ConfirmCard, {
      props: {
        toolCalls: [
          { toolName: 'MEDICATION_WRITE', status: 'SUCCESS', data: { pendingId: 3, status: 'EXECUTED' } }
        ]
      },
      global: { stubs: { 'router-link': { template: '<a><slot /></a>' } } }
    })
    expect(wrapper.text()).toContain('已写入')
    expect(wrapper.text()).toContain('记录页')
  })

  it('展示写入失败原因', () => {
    const wrapper = mount(ConfirmCard, {
      props: {
        toolCalls: [
          { toolName: 'MEDICATION_WRITE', status: 'DENIED', errorMessage: '无权访问该资源' }
        ]
      }
    })
    expect(wrapper.text()).toContain('写入未完成')
    expect(wrapper.text()).toContain('无权访问该资源')
  })

  it('无草稿/写入调用时不渲染', () => {
    const wrapper = mount(ConfirmCard, { props: { toolCalls: [] } })
    expect(wrapper.find('.confirm-card').exists()).toBe(false)
  })
})
