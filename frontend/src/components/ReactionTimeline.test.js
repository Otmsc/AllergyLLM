import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ReactionTimeline from './ReactionTimeline.vue'

const items = [
  {
    reactionId: 1,
    occurredAt: '2026-12-01T10:30',
    drugName: '阿莫西林胶囊',
    symptomDesc: '全身皮疹',
    severityCode: 'HIGH',
    outcomeDesc: '停药后缓解',
    reportSource: 'USER',
    recordStatus: 'CONFIRMED'
  },
  {
    reactionId: 2,
    occurredAt: '2026-11-20T09:00',
    drugName: '',
    symptomDesc: '',
    severityCode: 'LOW',
    reportSource: 'FAMILY'
  }
]

describe('ReactionTimeline', () => {
  it('按条目渲染时间、药品、症状与严重度色标', () => {
    const wrapper = mount(ReactionTimeline, { props: { items } })
    const rows = wrapper.findAll('.rtimeline__item')
    expect(rows).toHaveLength(2)
    expect(rows[0].text()).toContain('2026-12-01 10:30')
    expect(rows[0].text()).toContain('阿莫西林胶囊')
    expect(rows[0].text()).toContain('全身皮疹')
    expect(rows[0].text()).toContain('重度')
    expect(rows[0].text()).toContain('医生已确认')
    expect(rows[0].find('.rtimeline__dot--high').exists()).toBe(true)
    expect(rows[1].find('.rtimeline__dot--safe').exists()).toBe(true)
  })

  it('缺字段时显示占位文案而不是空白', () => {
    const wrapper = mount(ReactionTimeline, { props: { items } })
    const second = wrapper.findAll('.rtimeline__item')[1]
    expect(second.text()).toContain('未关联药品')
    expect(second.text()).toContain('未记录具体反应')
    expect(second.text()).toContain('来源：家属')
  })

  it('canEdit 时点击编辑/删除向父组件发事件，只读时不渲染操作', () => {
    const editable = mount(ReactionTimeline, { props: { items, canEdit: true } })
    const ops = editable.findAll('.rtimeline__op')
    expect(ops.length).toBe(4)
    ops[0].trigger('click')
    ops[1].trigger('click')
    expect(editable.emitted('edit')[0][0].reactionId).toBe(1)
    expect(editable.emitted('remove')[0][0].reactionId).toBe(1)

    const readonly = mount(ReactionTimeline, { props: { items, canEdit: false } })
    expect(readonly.find('.rtimeline__ops').exists()).toBe(false)
  })
})
