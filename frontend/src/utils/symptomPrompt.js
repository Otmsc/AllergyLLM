/**
 * 拍照识药 → 描述服后症状 → 跳转 AI 助手的提示词拼装（DEC-106）。
 * 场景固定为「用户服用了刚确认的药品之后出现症状」，拼好的句子会作为用户消息发给 AI 助手。
 */
export const ASSISTANT_DRAFT_KEY = 'allergy.assistantDraft'

export function composeDrugSymptomPrompt(drug, symptomText) {
  const name = String(drug?.genericName || drug?.name || '').trim()
  const spec = [drug?.strength, drug?.dosageForm].filter(Boolean).join(' ')
  const symptom = String(symptomText || '').trim().replace(/[。.\s]+$/, '')
  if (!name) return symptom.slice(0, 500)
  const head = spec ? `我服用了「${name}」（${spec}）之后` : `我服用了「${name}」之后`
  return `${head}，出现了：${symptom}`.slice(0, 500)
}

/** 把待自动发送的提示词暂存到 sessionStorage，跳到助手页后立即取用并清除 */
export function saveAssistantDraft(draft) {
  try {
    sessionStorage.setItem(ASSISTANT_DRAFT_KEY, JSON.stringify(draft))
  } catch {
    /* 存储不可用时忽略 */
  }
}

export function takeAssistantDraft() {
  try {
    const raw = sessionStorage.getItem(ASSISTANT_DRAFT_KEY)
    if (!raw) return null
    sessionStorage.removeItem(ASSISTANT_DRAFT_KEY)
    const draft = JSON.parse(raw)
    return draft && draft.text ? draft : null
  } catch {
    return null
  }
}
