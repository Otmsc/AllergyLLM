/* 风险等级与档案严重度的统一映射。
   判定结论只来自规则引擎返回的 riskLevel / matchStatus，这里只负责呈现。 */

export const RISK_META = {
  HIGH: {
    tone: 'red',
    label: '高风险',
    spectrum: 'red',
    stamp: '建议停用',
    icon: 'risk-octagon-lg',
    noteIcon: 'close-red',
    whyIcon: 'chevron-down-red',
    tagClass: 'tag--red',
    countClass: 'count-pill--red',
    solidClass: 'tag--red tag--solid',
    outlineClass: 'tag--red-outline',
    whyClass: 'btn--why--red',
    verdictClass: 'verdict--red'
  },
  MEDIUM: {
    tone: 'orange',
    label: '中风险',
    spectrum: 'orange',
    stamp: '需确认后使用',
    icon: 'risk-triangle-lg',
    noteIcon: 'risk-triangle',
    whyIcon: 'chevron-down-orange',
    tagClass: 'tag--orange',
    countClass: 'count-pill--orange',
    solidClass: 'tag--orange tag--solid',
    outlineClass: 'tag--orange-outline',
    whyClass: 'btn--why--orange',
    verdictClass: 'verdict--orange'
  },
  LOW: {
    tone: 'yellow',
    label: '低风险',
    spectrum: 'yellow',
    stamp: '留意观察',
    icon: 'risk-diamond',
    noteIcon: 'risk-diamond',
    whyIcon: 'chevron-down-slate',
    tagClass: 'tag--yellow',
    countClass: 'count-pill--yellow',
    solidClass: 'tag--yellow tag--solid',
    outlineClass: 'tag--yellow-outline',
    whyClass: 'btn--why--yellow',
    verdictClass: 'verdict--yellow'
  },
  UNKNOWN: {
    tone: 'gray',
    label: '未能完成筛查',
    spectrum: 'gray',
    stamp: '未完成比对',
    icon: 'risk-dashed-circle-lg',
    noteIcon: 'info-circle-slate',
    whyIcon: 'chevron-down-slate',
    tagClass: 'tag--gray',
    countClass: 'count-pill--gray-outline',
    solidClass: 'tag--gray',
    outlineClass: 'tag--gray',
    whyClass: 'btn--why--gray',
    verdictClass: 'verdict--gray'
  }
}

/**
 * 规则引擎「筛查完成但零命中」的独立状态（后端 match_status=NO_KNOWN_MATCH）。
 * 兼容旧数据：历史 MATCHED + UNKNOWN 同样视为零命中，绝不当作已发现明确匹配。
 */
export function isNoKnownMatch(screening) {
  if (!screening) return false
  if (screening.matchStatus === 'NO_KNOWN_MATCH') return true
  return screening.matchStatus === 'MATCHED' && screening.riskLevel === 'UNKNOWN'
}

export function riskMeta(screening) {
  if (!screening) return RISK_META.UNKNOWN
  if (screening.matchStatus && screening.matchStatus !== 'MATCHED') {
    return RISK_META.UNKNOWN
  }
  return RISK_META[screening.riskLevel] || RISK_META.UNKNOWN
}

/* 列表与记录里的简短标签 */
export function riskTagText(screening) {
  const meta = riskMeta(screening)
  if (meta.tone === 'gray') return '未完成筛查'
  return meta.label
}

export const SEVERITY_META = {
  HIGH: { label: '重度', tone: 'red', width: 100, sevClass: 'sev-tag--red', lvClass: 'am-lv--red', bar: 'var(--risk-high)' },
  MEDIUM: { label: '中度', tone: 'orange', width: 66, sevClass: 'sev-tag--orange', lvClass: 'am-lv--orange', bar: 'var(--risk-medium)' },
  LOW: { label: '轻度', tone: 'amber', width: 33, sevClass: 'sev-tag--amber', lvClass: 'am-lv--amber', bar: 'var(--risk-low)' },
  UNKNOWN: { label: '程度未填', tone: 'gray', width: 12, sevClass: 'sev-tag--yellow', lvClass: 'am-lv--amber', bar: 'var(--risk-unknown-line)' }
}

export function severityMeta(code) {
  return SEVERITY_META[code] || SEVERITY_META.UNKNOWN
}

export const RECORD_STATUS_TEXT = {
  CONFIRMED: '医生已确认',
  SUSPECTED: '未确认',
  RULED_OUT: '已排除'
}

export const SOURCE_TYPE_TEXT = {
  SELF_REPORTED: '自述',
  CLINICAL_RECORD: '临床记录',
  OTHER: '其他'
}

export const INGREDIENT_ROLE_TEXT = {
  ACTIVE: '有效成分',
  EXCIPIENT: '辅料'
}

export const DETAIL_STATUS_TEXT = {
  HIT: '命中',
  NO_HIT: '未命中',
  UNCERTAIN: '不确定',
  DATA_MISSING: '数据缺失'
}

export const MATCH_TYPE_TEXT = {
  DIRECT: '直接匹配',
  CROSS_REACTIVITY: '交叉反应',
  RELATED: '相关',
  UNCERTAIN: '不确定'
}

export function formatDate(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

export function shortDate(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(5, 16)
}
