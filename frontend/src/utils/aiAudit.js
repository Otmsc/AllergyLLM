/** 管理端 AI 审计展示辅助：来源/工具/证据文案与标签样式（供概览质量面板与对话详情抽屉共用） */

export const AI_SOURCE_LABELS = {
  RULE_ENGINE: '规则引擎',
  KNOWLEDGE_BASE: '知识库',
  LLM_GENERAL: '模型通用知识',
  EXTERNAL_AUGMENTED: '外部增强',
  LOCAL_TEMPLATE: '本地模板'
}

export const AI_TOOL_LABELS = {
  DRUG_LOOKUP: '药品查询',
  INGREDIENT_LOOKUP: '成分查询',
  PROFILE_ALLERGY: '个人过敏档案',
  RISK_SCREENING: '风险筛查',
  KNOWLEDGE_SEARCH: '知识库检索',
  MEDICATION_DRAFT: '用药记录草稿',
  REACTION_DRAFT: '反应记录草稿',
  WEB_SEARCH: '外部网页检索'
}

export function sourceLabel(code) {
  return AI_SOURCE_LABELS[code] || code || '未知来源'
}

export function sourceClass(code) {
  if (code === 'RULE_ENGINE' || code === 'KNOWLEDGE_BASE') return 'tag--safe'
  if (code === 'LLM_GENERAL' || code === 'EXTERNAL_AUGMENTED') return 'tag--pending'
  return 'tag--off'
}

export function toolLabel(name) {
  return AI_TOOL_LABELS[name] || name
}

export function callStatusClass(status) {
  if (status === 'SUCCESS') return 'tag--ok'
  if (status === 'FAILED') return 'tag--high'
  return 'tag--pending'
}

export function evidenceTypeLabel(type) {
  if (type === 'RULE') return '规则'
  if (type === 'EXTERNAL') return '外部'
  return '文档'
}

export function evidenceStatusLabel(item) {
  if (item.formal) return '已审核'
  if (item.reviewStatus === 'UNVERIFIED') return '未审核'
  return item.reviewStatus || '待审核'
}

export function evidenceStatusClass(item) {
  if (item.formal) return 'tag--safe'
  if (item.reviewStatus === 'UNVERIFIED') return 'tag--mid'
  return 'tag--pending'
}

export function toolQuery(row) {
  try {
    const params = JSON.parse(row.toolParamsJson || '{}')
    const parts = []
    if (params.query) parts.push(`检索词：${params.query}`)
    if (params.question) parts.push(`检索词：${params.question}`)
    if (params.keyword) parts.push(`关键词：${params.keyword}`)
    if (params.drugName) parts.push(`药品：${params.drugName}`)
    if (params.provider) parts.push(`来源：${params.provider}`)
    if (params.resultCount != null) parts.push(`结果 ${params.resultCount} 条`)
    return parts.length ? parts.join(' · ') : row.toolParamsJson || '无参数'
  } catch {
    return row.toolParamsJson || '无参数'
  }
}
