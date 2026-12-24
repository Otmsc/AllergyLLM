import { describe, expect, it } from 'vitest'
import {
  buildFollowUpMarkdown,
  formatExpiry,
  parseScheduleTimes,
  planStatusText,
  roleLabel,
  slotStatusText
} from './care'

describe('用药计划与家庭照护文案（DEC-082）', () => {
  it('计划/打卡/成员角色文案映射', () => {
    expect(planStatusText('ACTIVE')).toBe('进行中')
    expect(slotStatusText('TAKEN')).toBe('已服用')
    expect(slotStatusText('MISSED')).toBe('未打卡')
    expect(roleLabel('OWNER')).toBe('档案所有者')
    expect(roleLabel('EDIT')).toBe('可编辑照护者')
    expect(roleLabel('VIEW')).toBe('只读亲属')
  })

  it('时间点解析支持中英文逗号与空格', () => {
    expect(parseScheduleTimes('08:00, 20:00')).toEqual(['08:00', '20:00'])
    expect(parseScheduleTimes('08:00，12:00、18:00')).toEqual(['08:00', '12:00', '18:00'])
    expect(parseScheduleTimes('')).toEqual([])
  })

  it('授权有效期展示', () => {
    expect(formatExpiry(null)).toBe('长期有效')
    expect(formatExpiry('2026-12-30T10:00:00', true)).toBe('已过期')
    expect(formatExpiry('2026-12-30T10:00:00')).toBe('有效期至 2026-12-30 10:00')
  })

  it('复诊摘要 Markdown 包含六大板块与免责声明', () => {
    const md = buildFollowUpMarkdown({
      profileName: '妈妈',
      relationToOwner: 'PARENT',
      generatedAt: '2026-12-23T16:00:00',
      allergyTotal: 2,
      confirmedAllergyCount: 1,
      activeMedicationCount: 1,
      activePlanCount: 1,
      allergies: [
        {
          allergenName: '青霉素类',
          reactionDesc: '皮疹',
          severityCode: 'HIGH',
          recordStatus: 'CONFIRMED',
          sourceType: 'CLINICAL_RECORD',
          confirmedDate: '2026-01-01'
        },
        {
          allergenName: '磺胺类',
          reactionDesc: '瘙痒',
          severityCode: 'LOW',
          recordStatus: 'RULED_OUT',
          sourceType: 'SELF_REPORTED',
          confirmedDate: '2025-05-01'
        }
      ],
      activeMedications: [
        {
          drugName: '阿莫西林胶囊',
          doseDesc: '0.25g',
          frequencyDesc: '每日3次',
          startDate: '2026-12-20',
          endDate: null,
          medicationStatus: 'CURRENT'
        }
      ],
      plans: [
        {
          drugName: '阿莫西林胶囊',
          doseDesc: '0.25g',
          scheduleTimes: ['08:00', '20:00'],
          startDate: '2026-12-20',
          endDate: null,
          planStatus: 'ACTIVE'
        }
      ],
      adherence: {
        days: 7,
        planned: 14,
        taken: 10,
        skipped: 1,
        missed: 2,
        pending: 1,
        adherenceRate: 77,
        items: [{ date: '2026-12-23', planned: 2, taken: 1, skipped: 0, missed: 0, pending: 1 }]
      },
      recentScreenings: [
        {
          createdAt: '2026-12-23T10:00:00',
          drugName: '阿莫西林胶囊',
          matchStatus: 'MATCHED',
          riskLevel: 'HIGH',
          matchedCount: 1,
          resultSummary: '检测到高风险关联'
        }
      ],
      recentReactions: [],
      disclaimer: '本摘要仅供就诊沟通参考，不构成诊断或用药建议。'
    })
    expect(md).toContain('# 复诊摘要 · 妈妈')
    expect(md).toContain('## 一、过敏史')
    expect(md).toContain('已排除（不参与筛查）')
    expect(md).toContain('## 三、用药计划')
    expect(md).toContain('08:00 / 20:00')
    expect(md).toContain('## 五、最近筛查')
    expect(md).toContain('高风险（命中规则）')
    expect(md).toContain('不构成诊断或用药建议')
  })
})
