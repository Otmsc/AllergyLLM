import { describe, expect, it } from 'vitest'
import { renderMarkdown, splitParagraphs } from './markdown'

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
})

describe('splitParagraphs', () => {
  it('按换行切分并去除空段', () => {
    expect(splitParagraphs('第一段\n\n第二段\n')).toEqual(['第一段', '第二段'])
  })

  it('空输入返回空数组', () => {
    expect(splitParagraphs(null)).toEqual([])
  })
})
