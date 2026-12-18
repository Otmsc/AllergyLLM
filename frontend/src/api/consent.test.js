import { describe, expect, it, vi } from 'vitest'

vi.mock('./http', () => ({ default: { get: vi.fn(), post: vi.fn(), delete: vi.fn() } }))

import http from './http'
import {
  CONSENT_VERSION,
  getConsent,
  agreeConsent,
  withdrawConsent,
  exportMyData,
  deleteMyAccount
} from './index'

describe('同意与数据权利 API（评审 P0-4）', () => {
  it('getConsent 调用 GET /users/me/consent', () => {
    getConsent()
    expect(http.get).toHaveBeenCalledWith('/users/me/consent')
  })

  it('agreeConsent 默认提交契约版本 v2.0', () => {
    agreeConsent()
    expect(CONSENT_VERSION).toBe('v2.0')
    expect(http.post).toHaveBeenCalledWith('/users/me/consent', { version: 'v2.0' })
  })

  it('撤回 / 导出 / 注销路径与方法正确', () => {
    withdrawConsent()
    exportMyData()
    deleteMyAccount()
    expect(http.post).toHaveBeenCalledWith('/users/me/consent/withdraw')
    expect(http.get).toHaveBeenCalledWith('/users/me/export')
    expect(http.delete).toHaveBeenCalledWith('/users/me')
  })
})