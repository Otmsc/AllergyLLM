import http from './http'

export const login = (data) => http.post('/auth/login', data)
export const register = (data) => http.post('/auth/register', data)
export const fetchMe = () => http.get('/users/me')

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
export const getDrug = (drugId) => http.get(`/drugs/${drugId}`)

export const createScreening = (data) => http.post('/screenings', data)
export const getScreening = (screeningId) => http.get(`/screenings/${screeningId}`)
export const listScreenings = (profileId, page = 1, size = 10) =>
  http.get('/screenings', { params: { profileId, page, size } })
