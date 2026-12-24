export const RISK_TEXT = {
  HIGH: '检测到高风险关联',
  MEDIUM: '检测到中风险关联',
  LOW: '检测到低风险关联',
  UNKNOWN: '未命中已知规则 / 数据不足'
}

export const RISK_CLASS = {
  HIGH: 'risk-high',
  MEDIUM: 'risk-medium',
  LOW: 'risk-low',
  UNKNOWN: 'risk-unknown'
}

export const RISK_TAG = {
  HIGH: 'danger',
  MEDIUM: 'warning',
  LOW: 'success',
  UNKNOWN: 'info'
}

export const RELATION_LABEL = {
  SELF: '本人',
  PARENT: '父母',
  CHILD: '子女',
  SPOUSE: '配偶',
  OTHER: '其他'
}

export const MATCH_STATUS_LABEL = {
  MATCHED: '已匹配药品',
  NO_KNOWN_MATCH: '未命中已知规则',
  AMBIGUOUS: '药品存在歧义',
  NOT_FOUND: '未找到药品',
  INCOMPLETE: '成分数据缺失'
}

export const MATCH_STATUS_TAG = {
  MATCHED: 'success',
  NO_KNOWN_MATCH: 'info',
  AMBIGUOUS: 'warning',
  NOT_FOUND: 'info',
  INCOMPLETE: 'warning'
}

export const SEVERITY_LABEL = {
  LOW: '低',
  MEDIUM: '中',
  HIGH: '高',
  UNKNOWN: '未知'
}

export const RECORD_STATUS_LABEL = {
  CONFIRMED: '已确认',
  SUSPECTED: '疑似',
  RULED_OUT: '已排除'
}

export const SOURCE_TYPE_LABEL = {
  SELF_REPORTED: '本人自述',
  CLINICAL_RECORD: '临床记录',
  OTHER: '其他'
}

export const MATCH_TYPE_LABEL = {
  DIRECT: '直接匹配',
  CROSS_REACTIVITY: '交叉反应',
  RELATED: '相关',
  UNCERTAIN: '不确定'
}

export const DETAIL_STATUS_LABEL = {
  HIT: '命中',
  NO_HIT: '未命中',
  UNCERTAIN: '不确定',
  DATA_MISSING: '数据缺失'
}

export const DETAIL_STATUS_TAG = {
  HIT: 'danger',
  NO_HIT: 'info',
  UNCERTAIN: 'warning',
  DATA_MISSING: 'warning'
}

export function formatDateTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 19)
}
