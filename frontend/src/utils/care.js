/* 用药计划 / 家庭照护 / 复诊摘要 的统一展示文案与导出工具（DEC-082） */

export const PLAN_STATUS_TEXT = {
  ACTIVE: '进行中',
  STOPPED: '已停用',
  COMPLETED: '已完成'
}

export const SLOT_STATUS_TEXT = {
  TAKEN: '已服用',
  SKIPPED: '已跳过',
  PENDING: '待服用',
  MISSED: '未打卡'
}

export const CAREGIVER_ROLE_TEXT = {
  OWNER: '档案所有者',
  EDIT: '可编辑照护者',
  VIEW: '只读亲属'
}

export const FAMILY_EXPIRY_OPTIONS = [
  { value: 0, label: '长期有效' },
  { value: 168, label: '7 天' },
  { value: 672, label: '28 天' },
  { value: 2160, label: '90 天' }
]

export const ACTIVITY_CATEGORIES = [
  { value: 'ALL', label: '全部' },
  { value: 'ALLERGY', label: '过敏' },
  { value: 'MEDICATION', label: '用药' },
  { value: 'REACTION', label: '反应' },
  { value: 'PLAN', label: '计划' },
  { value: 'SCREENING', label: '筛查' },
  { value: 'FAMILY', label: '家庭' }
]

const SEVERITY_TEXT = { HIGH: '重度', MEDIUM: '中度', LOW: '轻度', UNKNOWN: '程度未填' }
const RECORD_STATUS_TEXT = { CONFIRMED: '已确认', SUSPECTED: '疑似', RULED_OUT: '已排除' }
const SOURCE_TEXT = { SELF_REPORTED: '自述', CLINICAL_RECORD: '临床记录', OTHER: '其他' }
const RISK_TEXT = { HIGH: '高风险', MEDIUM: '中风险', LOW: '低风险', UNKNOWN: '未命中/数据不足' }
const MATCH_TEXT = {
  MATCHED: '命中规则',
  NO_KNOWN_MATCH: '未命中已知规则',
  AMBIGUOUS: '药品存在歧义',
  NOT_FOUND: '未找到药品',
  INCOMPLETE: '成分数据缺失'
}

export function roleLabel(role) {
  return CAREGIVER_ROLE_TEXT[role] || role || '成员'
}

export function slotStatusText(status) {
  return SLOT_STATUS_TEXT[status] || status || '未记录'
}

export function slotTagClass(status) {
  if (status === 'TAKEN') return 'tag--safe'
  if (status === 'MISSED') return 'tag--high'
  if (status === 'PENDING') return 'tag--mid'
  return 'tag--unknown'
}

export function planStatusText(status) {
  return PLAN_STATUS_TEXT[status] || status || '状态未知'
}

export function planTagClass(status) {
  if (status === 'ACTIVE') return 'tag--mid'
  if (status === 'COMPLETED') return 'tag--safe'
  return 'tag--unknown'
}

export function formatDateTimeText(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

export function formatExpiry(expiresAt, expired = false) {
  if (expired) return '已过期'
  if (!expiresAt) return '长期有效'
  return `有效期至 ${formatDateTimeText(expiresAt)}`
}

export function parseScheduleTimes(text) {
  return String(text || '')
    .split(/[,，、\s]+/)
    .map((item) => item.trim())
    .filter(Boolean)
}

function cell(value) {
  return String(value == null || value === '' ? '—' : value).replace(/\|/g, '\\|')
}

function table(headers, rows) {
  if (!rows.length) return '（暂无记录）\n'
  const head = `| ${headers.join(' | ')} |`
  const sep = `| ${headers.map(() => '---').join(' | ')} |`
  const body = rows.map((row) => `| ${row.map(cell).join(' | ')} |`)
  return [head, sep, ...body].join('\n') + '\n'
}

/** 把复诊摘要 JSON 转成可下载的 Markdown 文本（不含任何诊断推断）。 */
export function buildFollowUpMarkdown(summary) {
  if (!summary) return ''
  const lines = []
  lines.push(`# 复诊摘要 · ${summary.profileName || '健康档案'}`)
  lines.push('')
  lines.push(`- 生成时间：${formatDateTimeText(summary.generatedAt)}`)
  lines.push(`- 档案关系：${summary.relationToOwner || '—'}`)
  lines.push(`- 过敏记录：${summary.allergyTotal ?? 0} 条（已确认 ${summary.confirmedAllergyCount ?? 0} 条）`)
  lines.push(`- 当前用药：${summary.activeMedicationCount ?? 0} 种；进行中计划：${summary.activePlanCount ?? 0} 个`)
  lines.push(`- 近 ${summary.adherence?.days ?? 7} 天打卡：已服 ${summary.adherence?.taken ?? 0} / 应服 ${summary.adherence?.planned ?? 0}（依从率 ${summary.adherence?.adherenceRate ?? 0}%）`)
  lines.push('')

  lines.push('## 一、过敏史')
  lines.push(
    table(
      ['过敏原', '反应表现', '严重程度', '记录状态', '来源', '确认日期'],
      (summary.allergies || []).map((item) => [
        item.allergenName,
        item.reactionDesc,
        SEVERITY_TEXT[item.severityCode] || item.severityCode,
        `${RECORD_STATUS_TEXT[item.recordStatus] || item.recordStatus || '—'}${item.recordStatus === 'RULED_OUT' ? '（不参与筛查）' : ''}`,
        SOURCE_TEXT[item.sourceType] || item.sourceType,
        item.confirmedDate
      ])
    )
  )

  lines.push('## 二、当前用药')
  lines.push(
    table(
      ['药品', '剂量', '频次', '开始日期', '结束日期', '状态'],
      (summary.activeMedications || []).map((item) => [
        item.drugName,
        item.doseDesc,
        item.frequencyDesc,
        item.startDate,
        item.endDate || '未填',
        item.medicationStatus === 'CURRENT' ? '正在服用' : item.medicationStatus
      ])
    )
  )

  lines.push('## 三、用药计划')
  lines.push(
    table(
      ['药品', '剂量', '每日时间点', '开始日期', '结束日期', '状态'],
      (summary.plans || []).map((item) => [
        item.drugName,
        item.doseDesc,
        (item.scheduleTimes || []).join(' / '),
        item.startDate,
        item.endDate || '长期',
        PLAN_STATUS_TEXT[item.planStatus] || item.planStatus
      ])
    )
  )

  lines.push('## 四、近 7 天用药打卡')
  lines.push(
    table(
      ['日期', '应服', '已服', '跳过', '未打卡', '待服'],
      (summary.adherence?.items || []).map((item) => [
        item.date,
        item.planned,
        item.taken,
        item.skipped,
        item.missed,
        item.pending
      ])
    )
  )

  lines.push('## 五、最近筛查')
  lines.push(
    table(
      ['日期', '药品', '结论', '命中条数', '说明'],
      (summary.recentScreenings || []).map((item) => [
        formatDateTimeText(item.createdAt),
        item.drugName,
        item.matchStatus === 'MATCHED'
          ? `${RISK_TEXT[item.riskLevel] || item.riskLevel}（${MATCH_TEXT.MATCHED}）`
          : MATCH_TEXT[item.matchStatus] || item.matchStatus,
        item.matchedCount,
        item.resultSummary
      ])
    )
  )

  lines.push('## 六、近期反应')
  lines.push(
    table(
      ['发生时间', '药品', '症状描述', '严重程度', '转归'],
      (summary.recentReactions || []).map((item) => [
        formatDateTimeText(item.occurredAt),
        item.drugName,
        item.symptomDesc,
        SEVERITY_TEXT[item.severityCode] || item.severityCode,
        item.outcomeDesc
      ])
    )
  )

  lines.push('---')
  lines.push(summary.disclaimer || '本摘要仅供就诊沟通参考，不构成诊断、处方或用药调整建议。')
  lines.push('')
  return lines.join('\n')
}

/** 浏览器端下载文本文件（.ics / .md），非安全上下文也可用。 */
export function downloadTextFile(filename, content, mime = 'text/plain;charset=utf-8') {
  const blob = new Blob([content], { type: mime })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
