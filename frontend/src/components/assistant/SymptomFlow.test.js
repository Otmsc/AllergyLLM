// DEC-106 症状追问卡片与症状分析结果卡片
import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ClarifyCard from './ClarifyCard.vue'
import SymptomResultCard from './SymptomResultCard.vue'
import { composeDrugSymptomPrompt, takeAssistantDraft, saveAssistantDraft } from '../../utils/symptomPrompt'

const clarify = () => ({
  clarifyId: 31,
  intro: '为了判断是否与这个药有关，先确认几个问题',
  round: 1,
  maxRounds: 2,
  allowSkip: true,
  questions: [
    {
      id: 'q1_1', text: '多久出现的？', multi: false,
      options: [
        { id: 'o1', label: '服药后 30 分钟内' },
        { id: 'o2', label: '半小时到 2 小时' },
        { id: 'unknown', label: '不知道 / 说不清' }
      ]
    },
    {
      id: 'q1_2', text: '还有哪些表现？', multi: true,
      options: [
        { id: 'a1', label: '有点痒' },
        { id: 'a2', label: '嘴唇肿' },
        { id: 'none', label: '以上都没有' },
        { id: 'unknown', label: '不知道 / 说不清' }
      ]
    }
  ]
})

function pick(wrapper, label) {
  return wrapper.findAll('button').find((b) => b.text() === label)
}

describe('ClarifyCard', () => {
  it('展示题目与「不知道 / 说不清」选项、可跳过', () => {
    const wrapper = mount(ClarifyCard, { props: { clarify: clarify() } })
    expect(wrapper.text()).toContain('第 1 / 2 轮')
    expect(wrapper.text()).toContain('多久出现的？')
    expect(wrapper.findAll('button').filter((b) => b.text() === '不知道 / 说不清')).toHaveLength(2)
    expect(wrapper.text()).toContain('跳过，直接分析')
  })

  it('未作答时提交按钮禁用；单选与多选提交结构化答案', async () => {
    const wrapper = mount(ClarifyCard, { props: { clarify: clarify() } })
    const submit = () => wrapper.findAll('button').find((b) => b.text() === '提交并继续分析')
    expect(submit().attributes('disabled')).toBeDefined()

    await pick(wrapper, '服药后 30 分钟内').trigger('click')
    await pick(wrapper, '有点痒').trigger('click')
    await pick(wrapper, '嘴唇肿').trigger('click')
    expect(submit().attributes('disabled')).toBeUndefined()

    await submit().trigger('click')
    const emitted = wrapper.emitted('submit')
    expect(emitted).toHaveLength(1)
    expect(emitted[0][0]).toEqual([
      { questionId: 'q1_1', optionId: 'o1' },
      { questionId: 'q1_2', optionId: 'a1' },
      { questionId: 'q1_2', optionId: 'a2' }
    ])
  })

  it('单选题再点同一项可取消；只选「不知道」也能提交', async () => {
    const wrapper = mount(ClarifyCard, { props: { clarify: clarify() } })
    const submit = () => wrapper.findAll('button').find((b) => b.text() === '提交并继续分析')
    await pick(wrapper, '半小时到 2 小时').trigger('click')
    expect(submit().attributes('disabled')).toBeUndefined()
    await pick(wrapper, '半小时到 2 小时').trigger('click')
    expect(submit().attributes('disabled')).toBeDefined()

    await pick(wrapper, '不知道 / 说不清').trigger('click')
    await submit().trigger('click')
    expect(wrapper.emitted('submit')[0][0]).toEqual([{ questionId: 'q1_1', optionId: 'unknown' }])
  })

  it('DEC-107：「以上都没有」与具体症状互斥，单独选没有也能提交', async () => {
    const submitBtn = (w) => w.findAll('button').find((b) => b.text() === '提交并继续分析')
    const lastUnknown = (w) => w.findAll('button').filter((b) => b.text() === '不知道 / 说不清').pop()

    // 先选症状，再选「以上都没有」→ 清空具体症状
    const first = mount(ClarifyCard, { props: { clarify: clarify() } })
    await pick(first, '有点痒').trigger('click')
    await pick(first, '以上都没有').trigger('click')
    await submitBtn(first).trigger('click')
    expect(first.emitted('submit')[0][0]).toEqual([{ questionId: 'q1_2', optionId: 'none' }])

    // 选「以上都没有」后再选具体症状 → 清空「没有」
    const second = mount(ClarifyCard, { props: { clarify: clarify() } })
    await pick(second, '以上都没有').trigger('click')
    await pick(second, '嘴唇肿').trigger('click')
    await submitBtn(second).trigger('click')
    expect(second.emitted('submit')[0][0]).toEqual([{ questionId: 'q1_2', optionId: 'a2' }])

    // 多选里「不知道」同样与具体选项互斥
    const third = mount(ClarifyCard, { props: { clarify: clarify() } })
    await pick(third, '有点痒').trigger('click')
    await lastUnknown(third).trigger('click')
    await submitBtn(third).trigger('click')
    expect(third.emitted('submit')[0][0]).toEqual([{ questionId: 'q1_2', optionId: 'unknown' }])
  })

  it('点击跳过直接抛出 skip', async () => {
    const wrapper = mount(ClarifyCard, { props: { clarify: clarify() } })
    await wrapper.findAll('button').find((b) => b.text() === '跳过，直接分析').trigger('click')
    expect(wrapper.emitted('skip')).toHaveLength(1)
  })
})

describe('SymptomResultCard', () => {
  const analysis = {
    triageLevel: 'ROUTINE',
    triageReason: '未出现呼吸困难、喉头水肿、意识模糊等紧急表现，按非紧急处理',
    suspectedDrugs: [{ drugName: '阿莫西林胶囊', likelihood: '可能', basis: '服药后出现' }],
    suspectedTriggers: [{ allergenName: '青霉素类', likelihood: '较可能', basis: '档案中有记录' }],
    advice: {
      department: '皮肤科', urgency: '数日内就诊',
      selfCare: ['记录皮疹出现时间'], redFlags: ['呼吸困难']
    },
    missingInfo: ['症状出现时间'],
    limitations: [
      { missing: '服药与症状出现的时间间隔', impact: '无法判断是否为速发型反应', suggestion: '下次服药后记录服药时间' }
    ],
    disclaimer: '不构成诊断或处方'
  }

  it('渲染分诊级别、定性档位、信息不足说明与免责声明', () => {
    const wrapper = mount(SymptomResultCard, { props: { analysis } })
    const text = wrapper.text()
    expect(text).toContain('可先观察，必要时门诊')
    expect(text).toContain('阿莫西林胶囊')
    expect(text).toContain('可能')
    expect(text).toContain('较可能')
    // 不再出现百分比
    expect(text).not.toMatch(/\d+%/)
    // 信息不足说明三要素
    expect(text).toContain('信息不足说明')
    expect(text).toContain('缺少：服药与症状出现的时间间隔')
    expect(text).toContain('影响：无法判断是否为速发型反应')
    expect(text).toContain('建议：下次服药后记录服药时间')
    expect(text).toContain('不构成诊断或处方')
  })

  it('紧急级别显示立即就医', () => {
    const wrapper = mount(SymptomResultCard, {
      props: { analysis: { ...analysis, triageLevel: 'EMERGENCY' } }
    })
    expect(wrapper.text()).toContain('立即就医 · 紧急')
    expect(wrapper.find('.sym--emergency').exists()).toBe(true)
  })
})

describe('symptomPrompt', () => {
  it('拼接药品与症状；末尾句号清理；超长截断在 500 内', () => {
    expect(composeDrugSymptomPrompt({ genericName: '阿莫西林胶囊', strength: '0.25g', dosageForm: '胶囊' }, '脸上起红豆。'))
      .toBe('我服用了「阿莫西林胶囊」（0.25g 胶囊）之后，出现了：脸上起红豆')
    expect(composeDrugSymptomPrompt({ genericName: '阿莫西林胶囊' }, '起疹子')).toBe('我服用了「阿莫西林胶囊」之后，出现了：起疹子')
    expect(composeDrugSymptomPrompt({ genericName: '药' }, '症'.repeat(600)).length).toBeLessThanOrEqual(500)
  })

  it('草稿存入后取用一次即清除', () => {
    saveAssistantDraft({ text: '我服用了「阿莫西林胶囊」之后，出现了：脸上起红豆', drugId: 100 })
    expect(takeAssistantDraft()).toEqual({ text: '我服用了「阿莫西林胶囊」之后，出现了：脸上起红豆', drugId: 100 })
    expect(takeAssistantDraft()).toBeNull()
  })
})
