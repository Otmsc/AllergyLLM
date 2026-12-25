// DEC-103：把筛查证据包 / AI 助手消息 / 知识关系归一为证据抽屉所需的统一结构

export const EVIDENCE_LEVEL_LABEL = {
  A: 'A · 说明书明确',
  B: 'B · 权威数据库',
  C: 'C · 文献/综述',
  D: 'D · 专家意见'
}

export const SOURCE_VERIFIED_LABEL = {
  VERIFIED: '来源已核验',
  PENDING: '来源待核验',
  REJECTED: '来源已驳回',
  UNVERIFIED: '来源未关联核验',
  UNRECORDED: '来源未记录'
}

export const MATCH_TYPE_TEXT = {
  DIRECT: '直接对应',
  CROSS_REACTIVITY: '交叉反应',
  RELATED: '相关',
  UNCERTAIN: '不确定'
}

export const RISK_TEXT = { HIGH: '高风险', MEDIUM: '中风险', LOW: '低风险', UNKNOWN: '未知' }

export function matchText(type) {
  return MATCH_TYPE_TEXT[type] || type || '—'
}

export function riskText(level) {
  return RISK_TEXT[level] || level || '—'
}

export function evidenceLevelText(level) {
  return EVIDENCE_LEVEL_LABEL[level] || '未标注证据等级'
}

export function sourceVerifiedText(status) {
  return SOURCE_VERIFIED_LABEL[status] || status || '—'
}

const ANSWER_SOURCE_LABEL = {
  RULE_ENGINE: '规则引擎判定',
  KNOWLEDGE_BASE: '知识库检索 + 规则引擎',
  LLM_GENERAL: '通用说明（未引用规则）',
  LOCAL_TEMPLATE: '本地模板（降级回答）',
  EXTERNAL_AUGMENTED: '外部检索增强（未审核，仅供参考）'
}

export function answerSourceLabel(source) {
  return ANSWER_SOURCE_LABEL[source] || source || '规则引擎'
}

/** 筛查证据接口返回 → 抽屉结构（基本同构，补齐默认字段） */
export function fromScreeningEvidence(data) {
  const items = (data?.items || []).map((it) => ({
    ...it,
    source: {
      name: it.sourceName,
      type: it.sourceType,
      publisher: it.publisher,
      documentTitle: it.documentTitle,
      documentNo: it.documentNo,
      url: it.sourceUrl,
      revisionDate: it.revisionDate,
      verifiedStatus: it.sourceVerifiedStatus,
      reviewStatus: it.ruleReviewStatus,
      reviewedAt: it.reviewedAt,
      reviewedByName: it.reviewedByName,
      formal: it.formal
    }
  }))
  return {
    title: '筛查证据与分析',
    subtitle: data?.drugName ? `${data.drugName} · ${data.profileName || '当前档案'}` : '',
    generatedBy: '规则引擎判定（AI 不参与风险等级）',
    conclusionTitle: `${riskText(data?.riskLevel)} · ${data?.matchStatus || '—'}`,
    riskLevel: data?.riskLevel,
    matchStatus: data?.matchStatus,
    summary: data?.resultSummary,
    createdAt: data?.createdAt,
    inputs: [
      { label: '筛查药品', value: data?.drugName || data?.inputDrugName || '—' },
      { label: '生产厂商 / 规格', value: [data?.manufacturer, data?.strength].filter(Boolean).join(' · ') || '—' },
      { label: '使用档案', value: data?.profileName || '—' },
      { label: '操作人 / 时间', value: `${data?.operatorName || '本人'} · ${formatTime(data?.createdAt)}` }
    ],
    items,
    gaps: data?.gaps || [],
    disclaimer: data?.disclaimer || '本结果仅作用药风险提示，不构成诊断或处方。'
  }
}

function formatTime(value) {
  if (!value) return '—'
  const text = String(value).replace('T', ' ')
  return text.slice(0, 16)
}

/** AI 助手单条消息 → 抽屉结构（结论 + 规则命中 + 工具调用 + 检索证据） */
export function buildAssistantEvidence(msg) {
  const details = msg?.riskDetails
  const result = msg?.riskResult
  const hits = details?.hits || []
  const items = hits.map((hit) => ({
    ingredientName: hit.ingredientName,
    allergenName: hit.allergenName,
    matchType: hit.matchType,
    riskLevel: details?.riskLevel,
    matchBasis: hit.matchBasis,
    reason: hit.reason,
    allergyRecord: [hit.allergySeverity, hit.allergyRecordStatus].filter(Boolean).join(' · '),
    source: { name: hit.sourceTitle || '规则引擎', type: '规则库', verifiedStatus: null }
  }))
  const gaps = []
  if (msg?.answerSource === 'LLM_GENERAL' || msg?.fallback || msg?.answerSource === 'LOCAL_TEMPLATE') {
    gaps.push({ severity: 'MEDIUM', message: '本条回答未命中规则引擎或使用降级/通用说明，不构成具体用药风险判断。' })
  }
  if (details && details.engineMatchStatus && details.engineMatchStatus !== 'MATCHED') {
    gaps.push({ severity: 'HIGH', message: '规则引擎未命中已审核规则（未命中不代表确认安全），请核对药品与过敏史或咨询药师。' })
  }
  if (!items.length && !details) {
    gaps.push({ severity: 'LOW', message: '本条回答未调用风险筛查工具，仅基于知识库检索或通用说明。' })
  }
  const toolCalls = (msg?.toolCalls || []).map((call) => ({
    name: call.name || call.toolName || '工具调用',
    status: call.status || '',
    durationMs: call.durationMs ?? call.elapsedMs ?? null,
    args: call.arguments || call.args || call.params || null,
    summary: call.summary || call.resultSummary || call.message || ''
  }))
  return {
    title: 'AI 助手回答证据与分析',
    subtitle: msg?.time ? `生成时间 ${msg.time}` : '',
    generatedBy: answerSourceLabel(msg?.answerSource),
    conclusionTitle: result ? `${riskText(result.riskLevel)} · ${result.matchStatus || ''}` : 'AI 辅助说明（不参与风险判定）',
    riskLevel: result?.riskLevel || details?.riskLevel,
    summary: details?.resultSummary || result?.resultSummary || shortText(msg?.content, 180),
    inputs: [
      { label: '规则引擎结果', value: details?.resultSummary || result?.resultSummary || '本次未调用风险筛查工具' },
      { label: '回答来源', value: answerSourceLabel(msg?.answerSource) },
      { label: '提示', value: msg?.warning || 'AI 仅做语言整理与解释，风险等级以规则引擎为准。' }
    ],
    items,
    gaps,
    ai: {
      answerSource: msg?.answerSource,
      answer: msg?.content,
      evidence: msg?.evidence || [],
      citations: msg?.citations || [],
      toolCalls,
      warning: msg?.warning || '',
      nextStep: details?.nextStep || '',
      unknownInfo: details?.unknownInfo || ''
    },
    disclaimer: 'AI 助手仅对规则引擎结果与知识库证据做语言解释，不改变风险等级，不构成诊断或处方。'
  }
}

/** 知识关系（图谱连线详情）→ 抽屉结构 */
export function fromRelationEvidence(rel) {
  if (!rel) return null
  const src = rel.source || {}
  return {
    title: '规则证据与来源',
    subtitle: `${rel.ingredientName || '成分'} → ${rel.allergenName || '过敏原'}`,
    generatedBy: rel.formal ? '已审核规则（APPROVED）' : '未审核/待核实规则（不参与正式结论）',
    conclusionTitle: `${matchText(rel.matchType)} · ${riskText(rel.riskLevel)}`,
    riskLevel: rel.riskLevel,
    summary: rel.matchBasis || '未填写匹配依据',
    inputs: [],
    items: [{
      ingredientName: rel.ingredientName,
      allergenName: rel.allergenName,
      matchType: rel.matchType,
      riskLevel: rel.riskLevel,
      matchBasis: rel.matchBasis,
      evidenceLevel: rel.evidenceLevel,
      evidenceQuote: rel.evidenceQuote,
      evidenceLocator: rel.evidenceLocator,
      source: {
        name: src.sourceName,
        type: src.sourceType,
        publisher: src.publisher,
        documentTitle: src.documentTitle,
        documentNo: src.documentNo,
        url: src.sourceUrl,
        revisionDate: src.revisionDate,
        verifiedStatus: src.verifiedStatus,
        formal: src.formal
      }
    }],
    gaps: [
      ...(rel.evidenceQuote ? [] : [{ severity: 'MEDIUM', message: '该规则尚未补录原文摘录' }]),
      ...(rel.evidenceLocator ? [] : [{ severity: 'LOW', message: '该规则尚未补录原文定位' }]),
      ...(rel.evidenceLevel ? [] : [{ severity: 'LOW', message: '该规则尚未标注证据等级' }])
    ],
    disclaimer: '规则与来源用于辅助理解，不构成诊断或处方；用药前请咨询医师或药师。'
  }
}

function shortText(text, max) {
  const t = String(text || '').trim()
  return t.length > max ? `${t.slice(0, max)}…` : t
}
