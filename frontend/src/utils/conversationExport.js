/* 会话导出：把当前对话生成 Markdown 文本。
   只导出用户可见内容（提问、回答、提示、风险结论摘要），不包含内部工具调用明细。 */

import { riskTagText } from './risk'

const ROLE_LABELS = { user: '你', assistant: 'AI 助手' }

const EXPORT_DISCLAIMER =
  'AI 回答仅用于用药信息整理，不构成诊断或处方；风险判定以规则引擎结果和医生、药师意见为准。'

function pad(n) {
  return String(n).padStart(2, '0')
}

function formatStamp(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ` +
    `${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function conversationFileName(date = new Date()) {
  return `药安鉴对话-${date.getFullYear()}${pad(date.getMonth() + 1)}${pad(date.getDate())}` +
    `-${pad(date.getHours())}${pad(date.getMinutes())}.md`
}

export function buildConversationMarkdown(messages, { title = '', exportedAt = new Date() } = {}) {
  const lines = ['# 药安鉴 AI 助手对话记录']
  if (title) lines.push('', `会话：${title}`)
  lines.push('', `导出时间：${formatStamp(exportedAt)}`, '')

  const usable = (Array.isArray(messages) ? messages : [])
    .filter((msg) => msg && msg.content && msg.status !== 'streaming')

  if (!usable.length) {
    lines.push('（暂无可导出的消息）', '')
  }

  for (const msg of usable) {
    const role = ROLE_LABELS[msg.role] || msg.role
    lines.push(`## ${role}${msg.time ? ` · ${msg.time}` : ''}`, '', String(msg.content), '')
    if (msg.role === 'assistant' && msg.riskResult) {
      lines.push(`> 风险筛查结论：${riskTagText(msg.riskResult)}（来自平台规则引擎）`, '')
    }
    if (msg.role === 'assistant' && msg.warning) {
      lines.push(`> 提示：${msg.warning}`, '')
    }
  }

  lines.push('---', '', EXPORT_DISCLAIMER, '')
  return lines.join('\n')
}

export function downloadConversationMarkdown(messages, options = {}) {
  const markdown = buildConversationMarkdown(messages, options)
  const blob = new Blob([markdown], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = conversationFileName(options.exportedAt || new Date())
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
