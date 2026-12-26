import http from './http'

export const login = (data) => http.post('/auth/login', data)
export const register = (data) => http.post('/auth/register', data)
export const fetchMe = () => http.get('/users/me')

// ------------------------------ 同意与数据权利（评审 P0-4 / DEC-076） ------------------------------
// 服务端为同意唯一事实来源；localStorage 键 allergy.consent.v1 仅作离线兜底镜像。
export const CONSENT_VERSION = 'v2.0'
export const getConsent = () => http.get('/users/me/consent')
export const agreeConsent = (version = CONSENT_VERSION) => http.post('/users/me/consent', { version })
export const withdrawConsent = () => http.post('/users/me/consent/withdraw')
export const exportMyData = () => http.get('/users/me/export')
export const deleteMyAccount = () => http.delete('/users/me')

export const listProfiles = () => http.get('/profiles')
export const getProfile = (profileId) => http.get(`/profiles/${profileId}`)
export const createProfile = (data) => http.post('/profiles', data)
export const updateProfile = (profileId, data) => http.put(`/profiles/${profileId}`, data)
export const disableProfile = (profileId) => http.delete(`/profiles/${profileId}`)

export const listAllergies = (profileId) => http.get(`/profiles/${profileId}/allergies`)
export const addAllergy = (profileId, data) => http.post(`/profiles/${profileId}/allergies`, data)
export const updateAllergy = (profileId, allergyId, data) =>
  http.put(`/profiles/${profileId}/allergies/${allergyId}`, data)
export const deleteAllergy = (profileId, allergyId) =>
  http.delete(`/profiles/${profileId}/allergies/${allergyId}`)

export const listAllergens = (keyword) =>
  http.get('/allergens', { params: keyword ? { keyword } : {} })

export const searchDrugs = (keyword, page = 1, size = 10) =>
  http.get('/drugs', { params: { keyword, page, size } })
export const listDrugRegistry = (keyword, page = 1, size = 20) =>
  http.get('/drugs/registry', { params: { keyword, page, size } })
export const getDrug = (drugId) => http.get(`/drugs/${drugId}`)

// 拍照识药（DEC-104）：上传图片返回候选药品，确认后回写 chosenDrugId 供追溯
export const recognizeDrug = (file) => {
  const form = new FormData()
  form.append('image', file)
  return http.post('/drugs/recognize', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 60000
  })
}
export const confirmRecognizedDrug = (jobId, drugId) =>
  http.post(`/drugs/recognize/${jobId}/confirm`, { drugId })

// DEC-107：历史识别记录（最近 N 条有候选药品的识别作业）
export const getRecognizeHistory = (limit = 5) =>
  http.get('/drugs/recognize/history', { params: { limit } })

// 过敏症状分析（DEC-104）：确定性分诊 + 可能过敏原/药物 + 就诊建议（非诊断）
export const analyzeSymptom = (data) => http.post('/symptom-analysis', data, { timeout: 60000 })

// 知识图谱公开查询：成分关联的过敏原（含审核状态），供药品详情页关系图使用
export const listIngredientAllergens = (ingredientId, page = 1, size = 50) =>
  http.get(`/knowledge/ingredients/${ingredientId}/allergens`, { params: { page, size } })
// 知识图谱可视化（DEC-083 方案 2）
export const getKnowledgeGraph = (params) => http.get('/knowledge/graph', { params })
export const searchKnowledgeDrugs = (keyword, page = 1, size = 10) =>
  http.get('/knowledge/drugs', { params: { keyword, page, size } })
export const getKnowledgeDrug = (drugId) => http.get(`/knowledge/drugs/${drugId}`)
export const getKnowledgeIngredient = (ingredientId) => http.get(`/knowledge/ingredients/${ingredientId}`)
export const getKnowledgeAllergen = (allergenId) => http.get(`/knowledge/allergens/${allergenId}`)
export const getKnowledgeRelation = (relationId) => http.get(`/knowledge/relations/${relationId}`)

export const createScreening = (data) => http.post('/screenings', data)
export const getScreening = (screeningId) => http.get(`/screenings/${screeningId}`)
export const getScreeningEvidence = (screeningId) => http.get(`/screenings/${screeningId}/evidence`)
export const listScreenings = (profileId, page = 1, size = 10) =>
  http.get('/screenings', { params: { profileId, page, size } })

export const getScreeningAdvice = (screeningId) => http.get(`/screenings/${screeningId}/advice`)
export const generateScreeningAdvice = (screeningId) => http.post(`/screenings/${screeningId}/advice`)

export const listMedications = (profileId, page = 1, size = 20) =>
  http.get(`/profiles/${profileId}/medications`, { params: { page, size } })
export const createMedication = (profileId, data) =>
  http.post(`/profiles/${profileId}/medications`, data)
export const updateMedication = (profileId, medicationId, data) =>
  http.put(`/profiles/${profileId}/medications/${medicationId}`, data)
export const deleteMedication = (profileId, medicationId) =>
  http.delete(`/profiles/${profileId}/medications/${medicationId}`)

export const listReactions = (profileId, page = 1, size = 20, medicationId = null) =>
  http.get(`/profiles/${profileId}/reactions`, {
    params: { page, size, ...(medicationId ? { medicationId } : {}) }
  })
export const createReaction = (profileId, data) =>
  http.post(`/profiles/${profileId}/reactions`, data)
export const updateReaction = (profileId, reactionId, data) =>
  http.put(`/profiles/${profileId}/reactions/${reactionId}`, data)
export const deleteReaction = (profileId, reactionId) =>
  http.delete(`/profiles/${profileId}/reactions/${reactionId}`)

export const createFamilyInvite = (profileId, data) =>
  http.post('/family/invite', data, { params: { profileId } })
export const acceptFamilyInvite = (data) => http.post('/family/accept', data)
export const listFamilyMembers = (profileId) =>
  http.get('/family/members', { params: { profileId } })
export const revokeFamilyMember = (accessId) => http.delete(`/family/members/${accessId}`)
export const updateFamilyPermission = (profileId, accessId, permissionCode) =>
  http.put(`/family/members/${accessId}/permission`, { permissionCode }, { params: { profileId } })
export const updateFamilyRemark = (profileId, accessId, remark) =>
  http.put(`/family/members/${accessId}/remark`, { remark }, { params: { profileId } })

// 家庭照护协同增强（DEC-082 方案 4）
export const updateFamilyExpiry = (profileId, accessId, expireHours) =>
  http.put(`/family/members/${accessId}/expiry`, { expireHours }, { params: { profileId } })
export const listFamilyActivity = (profileId, params = {}) =>
  http.get('/family/activity', { params: { profileId, ...params } })

// 用药计划 / 随访提醒（DEC-082 方案 1）
export const listMedicationPlans = (profileId, params = {}) =>
  http.get(`/profiles/${profileId}/medication-plans`, { params })
export const createMedicationPlan = (profileId, data) =>
  http.post(`/profiles/${profileId}/medication-plans`, data)
export const updateMedicationPlan = (profileId, planId, data) =>
  http.put(`/profiles/${profileId}/medication-plans/${planId}`, data)
export const updateMedicationPlanStatus = (profileId, planId, planStatus) =>
  http.put(`/profiles/${profileId}/medication-plans/${planId}/status`, { planStatus })
export const deleteMedicationPlan = (profileId, planId) =>
  http.delete(`/profiles/${profileId}/medication-plans/${planId}`)
export const getTodayPlans = (profileId, date) =>
  http.get(`/profiles/${profileId}/medication-plans/today`, { params: date ? { date } : {} })
export const logPlanDose = (profileId, planId, data) =>
  http.post(`/profiles/${profileId}/medication-plans/${planId}/logs`, data)
export const undoPlanDose = (profileId, planId, date, slotTime) =>
  http.delete(`/profiles/${profileId}/medication-plans/${planId}/logs`, {
    params: { ...(date ? { date } : {}), slotTime }
  })
export const getPlanAdherence = (profileId, days = 7) =>
  http.get(`/profiles/${profileId}/medication-plans/adherence`, { params: { days } })
// DEC-105 用药提醒排期与提醒偏好（Web 系统通知 / 安卓本地通知共用）
export const getReminderSchedule = (profileId, days = 7) =>
  http.get(`/profiles/${profileId}/medication-plans/reminder-schedule`, { params: { days } })
export const updatePlanReminderPreference = (profileId, planId, data) =>
  http.put(`/profiles/${profileId}/medication-plans/${planId}/reminder-preference`, data)

export const getPlanReminders = (profileId, days = 7) =>
  http.get(`/profiles/${profileId}/medication-plans/reminders.ics`, { params: { days } })
export const getFollowUpSummary = (profileId) =>
  http.get(`/profiles/${profileId}/follow-up-summary`)

// ------------------------------ AI 助手 ------------------------------
// DEC-076：旧 /api/assistant/* 模板栈已下线（后端同步删除），统一走 /api/ai/* Agent 链路

// ------------------------------ 管理端 ------------------------------
export const adminGetStats = () => http.get('/admin/stats')

export const adminListUsers = (params) => http.get('/admin/users', { params })
export const adminUpdateUserStatus = (userId, accountStatus) =>
  http.put(`/admin/users/${userId}/status`, { accountStatus })

export const adminListDrugs = (params) => http.get('/admin/drugs', { params })
export const adminCreateDrug = (data) => http.post('/admin/drugs', data)
export const adminUpdateDrug = (drugId, data) => http.put(`/admin/drugs/${drugId}`, data)
export const adminListDrugIngredients = (drugId) => http.get(`/admin/drugs/${drugId}/ingredients`)
export const adminAddDrugIngredient = (drugId, data) =>
  http.post(`/admin/drugs/${drugId}/ingredients`, data)
export const adminRemoveDrugIngredient = (drugId, linkId) =>
  http.delete(`/admin/drugs/${drugId}/ingredients/${linkId}`)

export const adminListIngredients = (params) => http.get('/admin/ingredients', { params })
export const adminCreateIngredient = (data) => http.post('/admin/ingredients', data)
export const adminUpdateIngredient = (ingredientId, data) => http.put(`/admin/ingredients/${ingredientId}`, data)
export const adminListAllergens = (params) => http.get('/admin/allergens', { params })
export const adminCreateAllergen = (data) => http.post('/admin/allergens', data)
export const adminUpdateAllergen = (allergenId, data) => http.put(`/admin/allergens/${allergenId}`, data)

export const adminListRules = (params) => http.get('/admin/rules', { params })
export const adminCreateRule = (data) => http.post('/admin/rules', data)
export const adminReviewRule = (relationId, data) => http.put(`/admin/rules/${relationId}/review`, data)
export const adminRuleHistory = (relationId) => http.get(`/admin/rules/${relationId}/history`)
export const adminRevertRule = (relationId, data) => http.post(`/admin/rules/${relationId}/revert`, data)
export const adminUpdateRuleEvidence = (relationId, data) => http.put(`/admin/rules/${relationId}/evidence`, data)
export const adminGetRulePreReview = (relationId) => http.get(`/admin/rules/${relationId}/ai-pre-review`)
export const adminRetryRulePreReview = (relationId) => http.post(`/admin/rules/${relationId}/ai-pre-review/retry`)
export const adminBatchRulePreReview = () => http.post('/admin/rules/ai-pre-review/batch')

// 知识治理工作台（DEC-083 方案 6）
export const adminGetGovernanceOverview = () => http.get('/admin/governance/overview')
export const adminListGovernanceSourceLinks = (params) =>
  http.get('/admin/governance/source-links', { params })
export const adminListImageIssues = (params) => http.get('/admin/governance/image-issues', { params })
export const adminListAuditLogs = (params) => http.get('/admin/governance/audit-logs', { params })
export const adminExportAuditLogs = (params) =>
  http.get('/admin/governance/audit-logs/export', { params, responseType: 'text' })

// 导入批次队列与重试
export const adminListImportBatches = (params) => http.get('/admin/knowledge/import/batches', { params })
export const adminGetImportBatch = (batchId) => http.get(`/admin/knowledge/import/batches/${batchId}`)
export const adminRetryImportBatch = (batchId) =>
  http.post(`/admin/knowledge/import/batches/${batchId}/retry`)
export const adminImportKnowledge = (file, type = 'GRAPH') => {
  const form = new FormData()
  form.append('file', file)
  return http.post('/admin/knowledge/import', form, { params: { type } })
}
export const adminDownloadImportErrors = (batchId) =>
  http.get(`/admin/knowledge/import/batches/${batchId}/errors.csv`, { responseType: 'text' })

// 知识来源维护（DEC-076 整改）
export const adminListSources = (params) => http.get('/admin/sources', { params })
export const adminCreateSource = (data) => http.post('/admin/sources', data)
export const adminUpdateSource = (sourceId, data) => http.put(`/admin/sources/${sourceId}`, data)
export const adminDisableSource = (sourceId) => http.delete(`/admin/sources/${sourceId}`)

// 药品 / 成分来源关联
export const adminListDrugSources = (drugId) => http.get(`/admin/drugs/${drugId}/sources`)
export const adminAddDrugSource = (drugId, data) => http.post(`/admin/drugs/${drugId}/sources`, data)
export const adminUpdateDrugSource = (drugId, linkId, data) =>
  http.put(`/admin/drugs/${drugId}/sources/${linkId}`, data)
export const adminRemoveDrugSource = (drugId, linkId) =>
  http.delete(`/admin/drugs/${drugId}/sources/${linkId}`)

export const adminListIngredientSources = (ingredientId) =>
  http.get(`/admin/ingredients/${ingredientId}/sources`)
export const adminAddIngredientSource = (ingredientId, data) =>
  http.post(`/admin/ingredients/${ingredientId}/sources`, data)
export const adminUpdateIngredientSource = (ingredientId, linkId, data) =>
  http.put(`/admin/ingredients/${ingredientId}/sources/${linkId}`, data)
export const adminRemoveIngredientSource = (ingredientId, linkId) =>
  http.delete(`/admin/ingredients/${ingredientId}/sources/${linkId}`)

// 外部候选药品（openFDA）预览与显式导入（默认关闭）
export const adminPreviewExternalDrugs = (keyword) =>
  http.get('/admin/knowledge/external/preview', { params: { keyword } })
export const adminImportExternalDrug = (data) => http.post('/admin/knowledge/external/import', data)

export const adminListMedications = (params) => http.get('/admin/medications', { params })

// ------------------------------ 管理端 AI 对话审计（v0.10.4） ------------------------------

export const adminListAiConversations = (params) => http.get('/admin/ai/conversations', { params })
export const adminListAiMessages = (conversationId, params) =>
  http.get(`/admin/ai/conversations/${conversationId}/messages`, { params })
export const adminListAiToolAudit = (conversationId, params) =>
  http.get(`/admin/ai/conversations/${conversationId}/tools`, { params })
export const adminGetAiAuditPolicy = () => http.get('/admin/ai/audit-policy')
export const adminCleanupAiAudit = () => http.post('/admin/ai/cleanup')
export const adminGetAiStats = (days) => http.get('/admin/ai/stats', { params: { days } })
