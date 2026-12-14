import { describe, it, expect, vi, afterEach } from 'vitest'
import { resolveAssetUrl } from './assets'

afterEach(() => vi.unstubAllEnvs())

describe('resolveAssetUrl', () => {
  it('空值返回空串', () => {
    expect(resolveAssetUrl('')).toBe('')
    expect(resolveAssetUrl(null)).toBe('')
    expect(resolveAssetUrl(undefined)).toBe('')
  })

  it('完整 URL 与 data URI 原样透传', () => {
    expect(resolveAssetUrl('https://example.com/a.jpg')).toBe('https://example.com/a.jpg')
    expect(resolveAssetUrl('http://example.com/a.jpg')).toBe('http://example.com/a.jpg')
    expect(resolveAssetUrl('//cdn.example.com/a.jpg')).toBe('//cdn.example.com/a.jpg')
    expect(resolveAssetUrl('data:image/svg+xml,abc')).toBe('data:image/svg+xml,abc')
  })

  it('根 base 下根绝对路径不变（开发环境）', () => {
    vi.stubEnv('BASE_URL', '/')
    expect(resolveAssetUrl('/img/drugs/1.jpg')).toBe('/img/drugs/1.jpg')
  })

  it('子路径 base 下补前缀（生产 /yaoanjian/）', () => {
    vi.stubEnv('BASE_URL', '/yaoanjian/')
    expect(resolveAssetUrl('/img/drugs/1.jpg')).toBe('/yaoanjian/img/drugs/1.jpg')
    expect(resolveAssetUrl('/img/drug-placeholder.svg')).toBe('/yaoanjian/img/drug-placeholder.svg')
  })

  it('相对路径不改动', () => {
    vi.stubEnv('BASE_URL', '/yaoanjian/')
    expect(resolveAssetUrl('img/a.jpg')).toBe('img/a.jpg')
  })
})
