// DEC-104 拍照识药 + 过敏症状分析页面
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

vi.mock('vue-router', () => ({
  useRoute: () => ({ path: '/scan', query: {} }),
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() })
}))

vi.mock('../api', () => ({
  recognizeDrug: vi.fn(),
  confirmRecognizedDrug: vi.fn(),
  analyzeSymptom: vi.fn()
}))

import ScanView from './ScanView.vue'
import { recognizeDrug, confirmRecognizedDrug, analyzeSymptom } from '../api'

const stubs = { 'router-link': { template: '<a><slot /></a>' } }

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ScanView 拍照识药', () => {
  it('上传图片后展示候选药品，并可确认后跳转', async () => {
    recognizeDrug.mockResolvedValue({
      jobId: 9,
          status: 'DONE',
          provider: 'OCR',
          ocrText: '阿莫西林胶囊 0.25g',
          warning: '识别结果仅供参考，请核对药品名称后再比对',
          candidates: [
            {
              drugId: 100, genericName: '阿莫西林胶囊', brandName: '阿莫仙',
              manufacturer: '珠海联邦制药', strength: '0.25g', dosageForm: '胶囊',
              imageUrl: 'cn-100.jpg', hitTerm: '阿莫西林胶囊', score: 60
            }
      ]
    })
    confirmRecognizedDrug.mockResolvedValue({})

    const wrapper = mount(ScanView, { global: { stubs } })
    const input = wrapper.find('input[type=file]')
    const file = new File(['fake'], 'drug.jpg', { type: 'image/jpeg' })
    Object.defineProperty(input.element, 'files', { value: [file] })
    await input.trigger('change')
    await flushPromises()

    expect(recognizeDrug).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('识别到 1 个候选药品')
    expect(wrapper.text()).toContain('阿莫西林胶囊')
    expect(wrapper.text()).toContain('命中「阿莫西林胶囊」')
    expect(wrapper.text()).toContain('识别结果仅供参考')

    const detailBtn = wrapper.findAll('button').find((b) => b.text().includes('查看药品信息'))
    await detailBtn.trigger('click')
    await flushPromises()
    expect(confirmRecognizedDrug).toHaveBeenCalledWith(9, 100)
  })

  it('识别失败时显示失败态并可重新拍照', async () => {
    recognizeDrug.mockResolvedValue({ jobId: 10, status: 'FAILED', candidates: [], warning: '未识别到有效文字' })
    const wrapper = mount(ScanView, { global: { stubs } })
    const input = wrapper.find('input[type=file]')
    const file = new File(['fake'], 'drug.jpg', { type: 'image/jpeg' })
    Object.defineProperty(input.element, 'files', { value: [file] })
    await input.trigger('change')
    await flushPromises()

    expect(wrapper.text()).toContain('未能识别出药品')
    expect(wrapper.text()).toContain('未识别到有效文字')
  })

  it('拒绝非图片格式与超大文件', async () => {
    const wrapper = mount(ScanView, { global: { stubs } })
    const input = wrapper.find('input[type=file]')
    const setFiles = (files) => {
      Object.defineProperty(input.element, 'files', { value: files, configurable: true })
    }
    setFiles([new File(['x'], 'a.pdf', { type: 'application/pdf' })])
    await input.trigger('change')
    expect(recognizeDrug).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('仅支持 JPG / PNG / WebP')

    // 伪造超大文件
    const bigFile = { type: 'image/jpeg', size: 6 * 1024 * 1024, name: 'big.jpg' }
    setFiles([bigFile])
    await input.trigger('change')
    expect(recognizeDrug).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('图片过大')
  })
})

describe('ScanView 过敏症状分析', () => {
  it('紧急症状返回红色警示并展示就医建议', async () => {
    analyzeSymptom.mockResolvedValue({
      analysisId: 5,
      triageLevel: 'EMERGENCY',
      triageReason: '描述中出现：呼吸困难、嘴唇肿',
      suspectedTriggers: [{ allergenName: '青霉素类', confidence: 0.5, basis: '来自你的过敏档案' }],
      suspectedDrugs: [{ drugName: '阿莫西林胶囊', confidence: 0.5, basis: '近期用药记录' }],
      advice: { department: '急诊科', urgency: '立即就医（拨打 120）', selfCare: ['立即拨打 120'], redFlags: ['呼吸困难'] },
      missingInfo: ['症状出现时间'],
      disclaimer: '不构成诊断或处方',
      llmUsed: false
    })
    const wrapper = mount(ScanView, { global: { stubs } })
    // 切到症状页签
    const tab = wrapper.findAll('button').find((b) => b.text() === '过敏症状分析')
    await tab.trigger('click')

    await wrapper.find('#symptomText').setValue('呼吸困难，嘴唇肿')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(analyzeSymptom).toHaveBeenCalledWith({ symptomText: '呼吸困难，嘴唇肿' })
    expect(wrapper.find('.triage--emergency').exists()).toBe(true)
    expect(wrapper.text()).toContain('立即就医 · 紧急')
    expect(wrapper.text()).toContain('青霉素类')
    expect(wrapper.text()).toContain('立即拨打 120')
    expect(wrapper.text()).toContain('不构成诊断或处方')
  })

  it('快捷症状标签可追加到输入框', async () => {
    const wrapper = mount(ScanView, { global: { stubs } })
    await wrapper.findAll('button').find((b) => b.text() === '过敏症状分析').trigger('click')
    const tag = wrapper.findAll('button').find((b) => b.text() === '皮疹瘙痒')
    await tag.trigger('click')
    await tag.trigger('click')
    expect(wrapper.find('#symptomText').element.value).toBe('皮疹瘙痒')
  })
})
