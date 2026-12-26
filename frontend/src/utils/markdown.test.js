import { describe, expect, it } from 'vitest'
import { renderMarkdown, renderLegalMarkdown, splitParagraphs, stripReasoning } from './markdown'

describe('markdown 渲染', () => {
  it('渲染加粗与列表', () => {
    const html = renderMarkdown('**高风险**\n- 成分 A\n- 成分 B')
    expect(html).toContain('<strong>高风险</strong>')
    expect(html).toContain('<li>成分 A</li>')
  })

  it('消毒脚本与事件属性（XSS 防护）', () => {
    const html = renderMarkdown('<script>alert(1)</script><img src=x onerror=alert(2)>正常内容')
    expect(html).not.toContain('<script')
    expect(html).not.toContain('onerror')
    expect(html).toContain('正常内容')
  })

  it('消毒 javascript: 链接', () => {
    const html = renderMarkdown('[点我](javascript:alert(1))')
    expect(html).not.toContain('javascript:')
  })

  it('空输入返回空字符串', () => {
    expect(renderMarkdown(null)).toBe('')
    expect(renderMarkdown('')).toBe('')
  })

  it('DEC-107：隐藏 <think> 思考过程，只渲染最终回答', () => {
    const raw = '<think>先分析症状，再组织语言。\n用户可能对青霉素过敏。</think>\n\n建议尽快到皮肤科就诊。'
    expect(stripReasoning(raw)).toBe('建议尽快到皮肤科就诊。')
    const html = renderMarkdown(raw)
    expect(html).not.toContain('先分析症状')
    expect(html).not.toContain('青霉素过敏')
    expect(html).toContain('建议尽快到皮肤科就诊')
  })

  it('DEC-107：流式未闭合的思考块后续内容先隐藏', () => {
    expect(stripReasoning('正在思考…<think>还没想完，暂时不应展示')).toBe('正在思考…')
    expect(stripReasoning('正常内容</think>继续')).toBe('正常内容继续')
    expect(stripReasoning('普通回答没有思考标签')).toBe('普通回答没有思考标签')
  })
})

describe('renderLegalMarkdown（法律文档）', () => {
  it('放行标题与表格', () => {
    const html = renderLegalMarkdown('# 标题\n\n## 小节\n\n| A | B |\n| --- | --- |\n| 1 | 2 |')
    expect(html).toContain('<h1>标题</h1>')
    expect(html).toContain('<h2>小节</h2>')
    expect(html).toContain('<table>')
    expect(html).toContain('<td>1</td>')
  })

  it('仍消毒脚本与事件属性', () => {
    const html = renderLegalMarkdown('<script>alert(1)</script><img src=x onerror=alert(2)>正文')
    expect(html).not.toContain('<script')
    expect(html).not.toContain('onerror')
    expect(html).toContain('正文')
  })
})

describe('splitParagraphs', () => {
  it('按换行切分并去除空段', () => {
    expect(splitParagraphs('第一段\n\n第二段\n')).toEqual(['第一段', '第二段'])
  })

  it('空输入返回空数组', () => {
    expect(splitParagraphs(null)).toEqual([])
  })
})
