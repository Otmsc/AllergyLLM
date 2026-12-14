import { describe, expect, it } from 'vitest'
import { buildConversationMarkdown, conversationFileName } from './conversationExport'

const messages = [
  { role: 'user', content: '阿莫西林胶囊有哪些成分？', time: '14:01', status: 'done' },
  {
    role: 'assistant',
    content: '主要成分为阿莫西林。',
    time: '14:01',
    status: 'done',
    warning: '知识库证据不足：未命中不等于安全。',
    riskResult: { riskLevel: 'HIGH', matchStatus: 'MATCHED' },
    toolCalls: [{ toolName: 'DRUG_LOOKUP', status: 'SUCCESS' }]
  }
]

describe('conversationExport', () => {
  it('导出包含标题、双方消息、风险结论与免责脚注', () => {
    const md = buildConversationMarkdown(messages, {
      title: '用药咨询',
      exportedAt: new Date(2026, 11, 5, 14, 30)
    })
    expect(md).toContain('# 药安鉴 AI 助手对话记录')
    expect(md).toContain('会话：用药咨询')
    expect(md).toContain('导出时间：2026-12-05 14:30')
    expect(md).toContain('## 你 · 14:01')
    expect(md).toContain('## AI 助手 · 14:01')
    expect(md).toContain('主要成分为阿莫西林。')
    expect(md).toContain('风险筛查结论：高风险（来自平台规则引擎）')
    expect(md).toContain('> 提示：知识库证据不足')
    expect(md).toContain('不构成诊断或处方')
  })

  it('不导出内部工具调用明细，跳过生成中的消息', () => {
    const md = buildConversationMarkdown([
      ...messages,
      { role: 'assistant', content: '正在生成', status: 'streaming' }
    ])
    expect(md).not.toContain('DRUG_LOOKUP')
    expect(md).not.toContain('正在生成')
  })

  it('空会话导出仍含标题与免责，并如实说明暂无消息', () => {
    const md = buildConversationMarkdown([])
    expect(md).toContain('（暂无可导出的消息）')
    expect(md).toContain('不构成诊断或处方')
  })

  it('文件名带日期时间且为 .md', () => {
    expect(conversationFileName(new Date(2026, 11, 5, 9, 5))).toBe('药安鉴对话-20261205-0905.md')
  })
})
