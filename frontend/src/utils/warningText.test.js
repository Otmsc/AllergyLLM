import { describe, expect, it } from 'vitest'
import { sanitizeWarning } from './warningText'

const DISCLAIMER = 'AI 回答仅用于用药信息整理，不构成诊断或处方；风险判定以规则引擎结果和医生、药师意见为准。'

describe('sanitizeWarning', () => {
  it('过滤通用知识未审核话术并保留红线提示', () => {
    const text = `${DISCLAIMER} 本次未调用正式风险筛查服务，回答中不包含正式风险等级。`
      + ' 知识库证据不足：未命中不等于安全。 本次回答基于大模型通用知识，未经平台知识库审核。'
    const result = sanitizeWarning(text)
    expect(result).not.toContain('未经平台知识库审核')
    expect(result).toContain(DISCLAIMER)
    expect(result).toContain('本次未调用正式风险筛查服务')
    expect(result).toContain('知识库证据不足：未命中不等于安全。')
  })

  it('过滤外部增强未审核话术', () => {
    const result = sanitizeWarning(`${DISCLAIMER} 本次回答含外部网页检索内容（未经审核），仅供科普参考。`)
    expect(result).toBe(DISCLAIMER)
  })

  it('过滤任意配额数字的个人限额话术', () => {
    const result = sanitizeWarning(`${DISCLAIMER} 今日个人外部检索额度已用完（50 次/日），本次回答基于模型通用知识。`)
    expect(result).toBe(DISCLAIMER)
    const other = sanitizeWarning('今日个人外部检索额度已用完（10 次/日），本次回答基于模型通用知识。')
    expect(other).toBe('')
  })

  it('过滤外部检索失败/全局限额/频率限制话术', () => {
    expect(sanitizeWarning('外部检索暂不可用，本次回答基于模型通用知识。')).toBe('')
    expect(sanitizeWarning('今日平台外部检索总额度已用完，本次回答基于模型通用知识。')).toBe('')
    expect(sanitizeWarning('外部检索请求过于频繁，请稍后再试。')).toBe('')
  })

  it('空值返回空字符串，普通提示原样保留', () => {
    expect(sanitizeWarning('')).toBe('')
    expect(sanitizeWarning(null)).toBe('')
    expect(sanitizeWarning(undefined)).toBe('')
    expect(sanitizeWarning(' 本次回答由平台确定性规则生成。')).toBe('本次回答由平台确定性规则生成。')
  })
})
