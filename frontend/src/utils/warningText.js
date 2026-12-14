// v0.10.4：历史消息中旧版「未审核/外部检索」内部话术的固定整句过滤。
// 新回答后端已不再拼接这些句子；此处仅兼容数据库中的历史 warning。
// 基础免责、「未调用正式风险筛查」「未命中不等于安全」等红线提示不在过滤范围。
const LEGACY_WARNING_PATTERNS = [
  /本次回答基于大模型通用知识，未经平台知识库审核。/g,
  /本次回答含外部网页检索内容（未经审核），仅供科普参考。/g,
  /外部检索暂不可用，本次回答基于模型通用知识。/g,
  /今日平台外部检索总额度已用完，本次回答基于模型通用知识。/g,
  /今日个人外部检索额度已用完（\d+ 次\/日），本次回答基于模型通用知识。/g,
  /外部检索请求过于频繁，请稍后再试。/g
]

export function sanitizeWarning(text) {
  if (!text) return ''
  let result = String(text)
  for (const pattern of LEGACY_WARNING_PATTERNS) {
    result = result.replace(pattern, '')
  }
  return result.replace(/\s{2,}/g, ' ').trim()
}
