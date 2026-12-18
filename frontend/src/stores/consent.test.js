import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../api', () => ({ getConsent: vi.fn() }))
vi.mock('./auth', () => ({ auth: { user: { userId: 7 } } }))

import { getConsent } from '../api'
import {
  consent,
  applyConsentView,
  syncConsent,
  resetConsent,
  isHealthPath,
  isBrowsePath,
  safeRedirectPath
} from './consent'

beforeEach(() => {
  localStorage.clear()
  resetConsent()
  vi.clearAllMocks()
})

describe('consent store（评审 P0-4）', () => {
  it('applyConsentView 同步服务端状态并写本机镜像', () => {
    applyConsentView({ agreed: true, version: 'v2.0', agreedAt: 't', withdrawnAt: null })
    expect(consent.agreed).toBe(true)
    expect(consent.synced).toBe(true)
    expect(consent.userId).toBe(7)
    expect(localStorage.getItem('allergy.consent.v1')).toBe('1')
  })

  it('撤回视图清除本机镜像', () => {
    applyConsentView({ agreed: false, version: null, agreedAt: null, withdrawnAt: 'w' })
    expect(consent.agreed).toBe(false)
    expect(consent.withdrawnAt).toBe('w')
    expect(localStorage.getItem('allergy.consent.v1')).toBeNull()
  })

  it('syncConsent 成功时以服务端为准', async () => {
    getConsent.mockResolvedValue({ agreed: true, version: 'v2.0', agreedAt: 't', withdrawnAt: null })
    const view = await syncConsent()
    expect(view.agreed).toBe(true)
    expect(consent.synced).toBe(true)
  })

  it('syncConsent 失败时退回镜像兜底且不标记已同步', async () => {
    localStorage.setItem('allergy.consent.v1', '1')
    getConsent.mockRejectedValue(new Error('down'))
    const view = await syncConsent()
    expect(view).toBeNull()
    expect(consent.agreed).toBe(true)
    expect(consent.synced).toBe(false)
  })

  it('健康页 / 浏览页分流与 redirect 安全校验', () => {
    expect(isHealthPath('/profile')).toBe(true)
    expect(isHealthPath('/result/3')).toBe(true)
    expect(isHealthPath('/records')).toBe(true)
    expect(isBrowsePath('/common-drugs')).toBe(true)
    expect(isBrowsePath('/drugs/9')).toBe(true)
    expect(isHealthPath('/search')).toBe(false)
    expect(isHealthPath('/common-drugs')).toBe(false)
    expect(safeRedirectPath('/profile')).toBe('/profile')
    expect(safeRedirectPath('//evil.com')).toBe('')
    expect(safeRedirectPath('https://evil.com')).toBe('')
    expect(safeRedirectPath('')).toBe('')
  })
})