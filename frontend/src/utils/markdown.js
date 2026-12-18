import { marked } from 'marked'
import DOMPurify from 'dompurify'

/**
 * AI 回答 Markdown 渲染：marked 解析 + DOMPurify 消毒，
 * 防止模型输出中的脚本/事件属性注入（XSS 防护）。
 */
export function renderMarkdown(text) {
  const source = String(text || '')
  const html = marked.parse(source, { async: false, breaks: true })
  return DOMPurify.sanitize(html, {
    ALLOWED_TAGS: ['p', 'br', 'strong', 'em', 'b', 'i', 'ul', 'ol', 'li', 'code', 'pre', 'blockquote', 'h3', 'h4', 'a', 'span'],
    ALLOWED_ATTR: ['href', 'title']
  })
}

/**
 * 法律文档 Markdown 渲染：在 AI 渲染基础上额外放行标题（h1/h2）、表格与分隔线，
 * 仍经 DOMPurify 消毒。用于 LegalView 渲染 ?raw 导入的本地 md 正文。
 */
export function renderLegalMarkdown(text) {
  const source = String(text || '')
  const html = marked.parse(source, { async: false, breaks: false })
  return DOMPurify.sanitize(html, {
    ALLOWED_TAGS: [
      'p', 'br', 'strong', 'em', 'b', 'i', 'ul', 'ol', 'li', 'code', 'pre',
      'blockquote', 'h1', 'h2', 'h3', 'h4', 'a', 'span', 'hr',
      'table', 'thead', 'tbody', 'tr', 'th', 'td'
    ],
    ALLOWED_ATTR: ['href', 'title']
  })
}

/** 纯文本段落切分（用于未启用 Markdown 的场景，保留换行结构）。 */
export function splitParagraphs(text) {
  return String(text || '')
    .split(/\n+/)
    .map((item) => item.trim())
    .filter(Boolean)
}
