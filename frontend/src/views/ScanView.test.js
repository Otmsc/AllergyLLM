// DEC-106 拍照识药（含「服后不舒服？描述症状」出口 → 跳 AI 助手）
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const { pushMock } = vi.hoisted(() => ({ pushMock: vi.fn() }))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: pushMock, replace: vi.fn() })
}))

vi.mock('../api', () => ({
  recognizeDrug: vi.fn(),
  confirmRecognizedDrug: vi.fn(),
  getRecognizeHistory: vi.fn()
}))

import ScanView from './ScanView.vue'
import { recognizeDrug, confirmRecognizedDrug, getRecognizeHistory } from '../api'

const stubs = { 'router-link': { template: '<a><slot /></a>' } }

const recognized = {
  jobId: 9,
  status: 'DONE',
  provider: 'OCR',
  ocrText: '阿莫西林胶囊 0.5g',
  warning: '识别结果仅供参考，请核对药品名称后再比对',
  candidates: [
    {
      drugId: 100, genericName: '阿莫西林胶囊', brandName: '阿莫仙',
      manufacturer: '珠海联邦制药', strength: '0.25g*24粒', dosageForm: '胶囊剂',
      imageUrl: 'cn-100.jpg', hitTerm: '阿莫西林胶囊', score: 60
    }
  ]
}

async function pickFile(wrapper) {
  const input = wrapper.find('input[type=file]')
  const file = new File(['fake'], 'drug.jpg', { type: 'image/jpeg' })
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
  await flushPromises()
}

beforeEach(() => {
  vi.clearAllMocks()
  sessionStorage.clear()
  localStorage.clear()
  getRecognizeHistory.mockResolvedValue([])
})

describe('ScanView 拍照识药', () => {
  it('确认候选后有三个出口：查看信息 / 按档案比对 / 服后不舒服描述症状', async () => {
    recognizeDrug.mockResolvedValue(recognized)
    const wrapper = mount(ScanView, { global: { stubs } })
    await pickFile(wrapper)

    const text = wrapper.text()
    expect(text).toContain('识别到 1 个候选药品')
    expect(text).toContain('阿莫西林胶囊')
    expect(text).toContain('查看药品信息')
    expect(text).toContain('按我的档案比对')
    expect(text).toContain('服后不舒服？描述症状')
    // 旧的独立「过敏症状分析」页签已下线
    expect(text).not.toContain('过敏症状分析')
    // DEC-107：模板不再堆叠解释性提示
    expect(text).not.toContain('识别结果只是候选')
    expect(text).not.toContain('识别依据')
    expect(text).not.toContain('AI 助手可能先问')
    expect(wrapper.text()).toContain('重新上传')
  })

  it('查看药品信息：回写确认并跳药品详情', async () => {
    recognizeDrug.mockResolvedValue(recognized)
    confirmRecognizedDrug.mockResolvedValue({})
    const wrapper = mount(ScanView, { global: { stubs } })
    await pickFile(wrapper)

    const btn = wrapper.findAll('button').find((b) => b.text().includes('查看药品信息'))
    await btn.trigger('click')
    await flushPromises()

    expect(confirmRecognizedDrug).toHaveBeenCalledWith(9, 100)
    expect(pushMock).toHaveBeenCalledWith('/drugs/100')
  })

  it('服后不舒服：拼出「我服用了「药名」…之后，出现了：症状」并跳 AI 助手', async () => {
    recognizeDrug.mockResolvedValue(recognized)
    confirmRecognizedDrug.mockResolvedValue({})
    const wrapper = mount(ScanView, { global: { stubs } })
    await pickFile(wrapper)

    const entry = wrapper.findAll('button').find((b) => b.text().includes('服后不舒服'))
    await entry.trigger('click')
    expect(wrapper.find('#scan-symptom').exists()).toBe(true)

    const submit = wrapper.findAll('button').find((b) => b.text().includes('交给 AI 助手分析'))
    expect(submit.attributes('disabled')).toBeDefined() // 未填症状不可提交

    // 快捷标签追加
    const tag = wrapper.findAll('button').find((b) => b.text() === '皮疹 / 红点')
    await tag.trigger('click')
    await wrapper.find('#scan-symptom').setValue('皮疹 / 红点，有点痒')

    const preview = wrapper.find('.symptom-panel__preview').text()
    expect(preview).toContain('我服用了「阿莫西林胶囊」（0.25g*24粒 胶囊剂）之后，出现了：皮疹 / 红点，有点痒')

    await wrapper.findAll('button').find((b) => b.text().includes('交给 AI 助手分析')).trigger('click')
    await flushPromises()

    expect(confirmRecognizedDrug).toHaveBeenCalledWith(9, 100)
    const draft = JSON.parse(sessionStorage.getItem('allergy.assistantDraft'))
    expect(draft.text).toBe('我服用了「阿莫西林胶囊」（0.25g*24粒 胶囊剂）之后，出现了：皮疹 / 红点，有点痒')
    expect(draft.drugId).toBe(100)
    expect(pushMock).toHaveBeenCalledWith('/assistant')
  })

  it('DEC-107：切换页面回来仍保留上次识别结果，且可重新上传', async () => {
    recognizeDrug.mockResolvedValue(recognized)
    const first = mount(ScanView, { global: { stubs } })
    await pickFile(first)
    expect(first.text()).toContain('识别到 1 个候选药品')
    first.unmount()

    const second = mount(ScanView, { global: { stubs } })
    await flushPromises()
    expect(second.text()).toContain('识别到 1 个候选药品')
    expect(second.text()).toContain('阿莫西林胶囊')
    const reupload = second.findAll('button').find((b) => b.text() === '重新上传')
    expect(reupload).toBeTruthy()
    expect(second.find('input[type=file]').exists()).toBe(true)
  })

  it('DEC-107：展示历史识别记录并可点击还原候选', async () => {
    getRecognizeHistory.mockResolvedValue([
      {
        jobId: 21, status: 'DONE', provider: 'OCR', createdAt: '2026-12-26 12:00:00',
        chosenDrugId: 100, chosenDrugName: '阿莫西林胶囊', candidateCount: 1,
        candidates: recognized.candidates
      }
    ])
    const wrapper = mount(ScanView, { global: { stubs } })
    await flushPromises()
    expect(wrapper.text()).toContain('历史识别记录')
    expect(wrapper.text()).toContain('已确认：阿莫西林胶囊')
    expect(wrapper.text()).toContain('1 个候选')

    await wrapper.find('.scan-history__item').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('识别到 1 个候选药品')
    expect(wrapper.text()).toContain('查看药品信息')
  })

  it('识别失败时显示失败态并可重新拍照', async () => {
    recognizeDrug.mockResolvedValue({ jobId: 10, status: 'FAILED', candidates: [], warning: '未识别到有效文字' })
    const wrapper = mount(ScanView, { global: { stubs } })
    await pickFile(wrapper)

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

    setFiles([{ type: 'image/jpeg', size: 6 * 1024 * 1024, name: 'big.jpg' }])
    await input.trigger('change')
    expect(recognizeDrug).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('图片过大')
  })
})
