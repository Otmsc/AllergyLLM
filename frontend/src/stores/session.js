import { reactive } from 'vue'

const KEY_PROFILE = 'allergy.activeProfileId'
const KEY_SPECTRUM = 'allergy.spectrum'
const KEY_HISTORY = 'allergy.searchHistory'

function readProfileId() {
  const value = Number(localStorage.getItem(KEY_PROFILE))
  return Number.isFinite(value) && value > 0 ? value : null
}

function readSpectrum() {
  try {
    const value = JSON.parse(localStorage.getItem(KEY_SPECTRUM) || 'null')
    return value && value.level ? value : null
  } catch {
    return null
  }
}

function readHistory() {
  try {
    const value = JSON.parse(localStorage.getItem(KEY_HISTORY) || '[]')
    return Array.isArray(value) ? value.filter((item) => typeof item === 'string').slice(0, 8) : []
  } catch {
    return []
  }
}

export const session = reactive({
  profileId: readProfileId(),
  spectrum: readSpectrum(),
  searchHistory: readHistory()
})

export function setActiveProfile(profileId) {
  session.profileId = profileId ? Number(profileId) : null
  if (session.profileId) {
    localStorage.setItem(KEY_PROFILE, String(session.profileId))
  } else {
    localStorage.removeItem(KEY_PROFILE)
  }
}

export function setSpectrum(level, drugName, label) {
  session.spectrum = {
    level,
    drugName: drugName || '',
    label: label || '',
    at: new Date().toISOString()
  }
  localStorage.setItem(KEY_SPECTRUM, JSON.stringify(session.spectrum))
}

export function pushSearchHistory(keyword) {
  const text = String(keyword || '').trim()
  if (!text) return
  session.searchHistory = [text, ...session.searchHistory.filter((item) => item !== text)].slice(0, 8)
  localStorage.setItem(KEY_HISTORY, JSON.stringify(session.searchHistory))
}

export function clearSearchHistory() {
  session.searchHistory = []
  localStorage.removeItem(KEY_HISTORY)
}

export function resetSession() {
  setActiveProfile(null)
  session.spectrum = null
  localStorage.removeItem(KEY_SPECTRUM)
}
