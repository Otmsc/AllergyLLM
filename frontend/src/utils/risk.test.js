import { describe, expect, it } from 'vitest'
import { isNoKnownMatch, riskMeta, riskTagText, RECORD_STATUS_TEXT } from './risk'

describe('risk helpers · NO_KNOWN_MATCH 口径', () => {
  it('零命中状态 NO_KNOWN_MATCH 识别为未命中已知规则且不判为已完成命中', () => {
    const screening = { matchStatus: 'NO_KNOWN_MATCH', riskLevel: 'UNKNOWN', matchedCount: 0 }
    expect(isNoKnownMatch(screening)).toBe(true)
    expect(riskMeta(screening)).toEqual(expect.objectContaining({ tone: 'gray' }))
    expect(riskTagText(screening)).not.toContain('高风险')
  })

  it('兼容历史数据 MATCHED + UNKNOWN 仍按零命中处理', () => {
    expect(isNoKnownMatch({ matchStatus: 'MATCHED', riskLevel: 'UNKNOWN' })).toBe(true)
  })

  it('真实命中 MATCHED + HIGH 不再被当作零命中', () => {
    const hit = { matchStatus: 'MATCHED', riskLevel: 'HIGH', matchedCount: 1 }
    expect(isNoKnownMatch(hit)).toBe(false)
    expect(riskMeta(hit).label).toBe('高风险')
  })

  it('已排除过敏原 RULED_OUT 有独立标签', () => {
    expect(RECORD_STATUS_TEXT.RULED_OUT).toBe('已排除')
  })
})
