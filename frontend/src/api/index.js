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

// 知识图谱公开查询：成分关联的过敏原（含审核状态），供药品详情页关系图使用
export const listIngredientAllergens = (ingredientId, page = 1, size = 50) =>
  http.get(`/knowledge/ingredients/${ingredientId}/allergens`, { params: { page, size } })

export const createScreening = (data) => http.post('/screenings', data)
export const getScreening = (screeningId) => http.get(`/screenings/${screeningId}`)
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
