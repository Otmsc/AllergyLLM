import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('element-plus', () => ({ ElMessage: { error: vi.fn(), info: vi.fn() } }))
vi.mock('../stores/auth', () => ({ clearAuth: vi.fn() }))

import { ElMessage } from 'element-plus'
import { clearAuth } from '../stores/auth'
import http, { backendWait, navigation } from './http'

const savedAdapter = http.defaults.adapter
const savedWait = { ...backendWait }
const savedNav = { ...navigation }

function networkError(config) {
  const err = new Error('Network Error')
  err.code = 'ERR_NETWORK'
  err.config = config
  return err
}

function httpError(config, status, data) {
  const err = new Error(`Request failed with status code ${status}`)
  err.config = config
  err.response = { status, data, headers: {}, config }
  return err
}

function ok(config, data) {
  return { data, status: 200, statusText: 'OK', headers: {}, config }
}

beforeEach(() => {
  vi.clearAllMocks()
  backendWait.attempts = 3
  backendWait.intervalMs = 1
})

afterEach(() => {
  http.defaults.adapter = savedAdapter
  Object.assign(backendWait, savedWait)
  Object.assign(navigation, savedNav)
})

describe('后端启动等待与重试（BUG-047）', () => {
  it('连接失败且等待期内后端就绪：自动重试原请求一次', async () => {
    let calls = 0
    http.defaults.adapter = (config) => {
      calls += 1
      if (calls === 1) return Promise.reject(networkError(config))
      return Promise.resolve(ok(config, { code: 0, data: { token: 't' } }))
    }
    backendWait.probe = vi.fn(async () => true)
    const data = await http.post('/auth/login', { username: 'user', password: 'x' })
    expect(data).toEqual({ token: 't' })
    expect(calls).toBe(2)
    expect(ElMessage.info).toHaveBeenCalledTimes(1)
    expect(ElMessage.error).not.toHaveBeenCalled()
  })

  it('Vite 代理 500 纯文本视为后端未就绪并重试', async () => {
    let calls = 0
    http.defaults.adapter = (config) => {
      calls += 1
      if (calls === 1) {
        return Promise.reject(httpError(config, 500, 'Error occurred while trying to proxy'))
      }
      return Promise.resolve(ok(config, { code: 0, data: 'ok' }))
    }
    backendWait.probe = vi.fn(async () => true)
    await expect(http.get('/drugs/search')).resolves.toBe('ok')
    expect(calls).toBe(2)
  })

  it('后端始终未就绪：等待结束后报错且不重试', async () => {
    let calls = 0
    http.defaults.adapter = (config) => {
      calls += 1
      return Promise.reject(networkError(config))
    }
    backendWait.probe = vi.fn(async () => false)
    await expect(http.post('/auth/login', {})).rejects.toThrow()
    expect(calls).toBe(1)
    expect(backendWait.probe).toHaveBeenCalledTimes(3)
    expect(ElMessage.error).toHaveBeenCalledWith(expect.stringContaining('无法连接服务器'))
  })

  it('真实后端 500 JSON 不触发等待与重试', async () => {
    http.defaults.adapter = (config) =>
      Promise.reject(httpError(config, 500, { message: '内部错误' }))
    backendWait.probe = vi.fn(async () => true)
    await expect(http.get('/x')).rejects.toThrow()
    expect(backendWait.probe).not.toHaveBeenCalled()
    expect(ElMessage.error).toHaveBeenCalledWith('内部错误')
  })

  it('超时不自动重试（请求可能已到达后端）', async () => {
    http.defaults.adapter = (config) => {
      const err = new Error('timeout of 15000ms exceeded')
      err.code = 'ECONNABORTED'
      err.config = config
      return Promise.reject(err)
    }
    backendWait.probe = vi.fn(async () => true)
    await expect(http.get('/x')).rejects.toThrow()
    expect(backendWait.probe).not.toHaveBeenCalled()
    expect(ElMessage.error).toHaveBeenCalledWith('请求超时，请稍后重试')
  })
})

describe('401 分流：登录失败提示 vs 会话过期跳转（BUG-053）', () => {
  it('登录接口 401：弹出后端错误文案，不清登录态、不跳转', async () => {
    http.defaults.adapter = (config) =>
      Promise.reject(httpError(config, 401, { code: 40101, message: '用户名或密码错误' }))
    navigation.pathname = vi.fn(() => '/yaoanjian/login')
    navigation.redirect = vi.fn()
    await expect(http.post('/auth/login', { username: 'u', password: 'p' })).rejects.toThrow()
    expect(ElMessage.error).toHaveBeenCalledWith('用户名或密码错误')
    expect(clearAuth).not.toHaveBeenCalled()
    expect(navigation.redirect).not.toHaveBeenCalled()
  })

  it('登录接口 401 且响应无文案：使用兜底提示', async () => {
    http.defaults.adapter = (config) => Promise.reject(httpError(config, 401, null))
    navigation.redirect = vi.fn()
    await expect(http.post('/auth/login', {})).rejects.toThrow()
    expect(ElMessage.error).toHaveBeenCalledWith('用户名或密码错误')
    expect(navigation.redirect).not.toHaveBeenCalled()
  })

  it('业务接口 401：清登录态并跳转登录页', async () => {
    http.defaults.adapter = (config) =>
      Promise.reject(httpError(config, 401, { code: 40101, message: '未登录或登录已失效' }))
    navigation.pathname = vi.fn(() => '/yaoanjian/profile')
    navigation.redirect = vi.fn()
    await expect(http.get('/profile/allergies')).rejects.toThrow()
    expect(clearAuth).toHaveBeenCalledTimes(1)
    expect(navigation.redirect).toHaveBeenCalledWith(`${import.meta.env.BASE_URL}login`)
    expect(ElMessage.error).not.toHaveBeenCalled()
  })

  it('业务接口 401 且已在登录页：只清登录态，不重复跳转', async () => {
    http.defaults.adapter = (config) =>
      Promise.reject(httpError(config, 401, { code: 40101, message: '未登录或登录已失效' }))
    navigation.pathname = vi.fn(() => `${import.meta.env.BASE_URL}login`)
    navigation.redirect = vi.fn()
    await expect(http.get('/profile/allergies')).rejects.toThrow()
    expect(clearAuth).toHaveBeenCalledTimes(1)
    expect(navigation.redirect).not.toHaveBeenCalled()
  })
})

describe('40302 需先完成敏感个人信息同意分流（评审 P0-4）', () => {
  it('业务接口 403 + code 40302：提示并跳转同意页，不清登录态', async () => {
    http.defaults.adapter = (config) =>
      Promise.reject(httpError(config, 403, { code: 40302, message: '需先完成敏感个人信息处理同意后方可记录健康数据' }))
    navigation.pathname = vi.fn(() => '/yaoanjian/profile')
    navigation.redirect = vi.fn()
    await expect(http.post('/profiles/1/allergies', {})).rejects.toThrow()
    expect(ElMessage.error).toHaveBeenCalledWith('需先完成敏感个人信息处理同意后方可记录健康数据')
    expect(navigation.redirect).toHaveBeenCalledWith(`${import.meta.env.BASE_URL}consent`)
    expect(clearAuth).not.toHaveBeenCalled()
  })

  it('已在同意页时 40302 不重复跳转', async () => {
    http.defaults.adapter = (config) =>
      Promise.reject(httpError(config, 403, { code: 40302, message: '需先完成同意' }))
    navigation.pathname = vi.fn(() => `${import.meta.env.BASE_URL}consent`)
    navigation.redirect = vi.fn()
    await expect(http.post('/x', {})).rejects.toThrow()
    expect(ElMessage.error).toHaveBeenCalledWith('需先完成同意')
    expect(navigation.redirect).not.toHaveBeenCalled()
  })

  it('200 响应体内 code 40302 同样分流到同意页', async () => {
    http.defaults.adapter = (config) =>
      Promise.resolve(ok(config, { code: 40302, message: '需先完成同意' }))
    navigation.pathname = vi.fn(() => '/yaoanjian/records')
    navigation.redirect = vi.fn()
    await expect(http.post('/x', {})).rejects.toThrow()
    expect(navigation.redirect).toHaveBeenCalledWith(`${import.meta.env.BASE_URL}consent`)
  })
})

describe('环境无关错误文案（评审 P0-4）', () => {
  it('后端不可达：无法连接服务器，请稍后重试', async () => {
    http.defaults.adapter = (config) => Promise.reject(networkError(config))
    backendWait.probe = vi.fn(async () => false)
    await expect(http.get('/x')).rejects.toThrow()
    expect(ElMessage.error).toHaveBeenCalledWith('无法连接服务器，请稍后重试')
  })

  it('500 且无文案：服务器响应异常，请稍后重试', async () => {
    http.defaults.adapter = (config) => Promise.reject(httpError(config, 500, null))
    backendWait.probe = vi.fn(async () => true)
    await expect(http.get('/x')).rejects.toThrow()
    expect(ElMessage.error).toHaveBeenCalledWith('服务器响应异常，请稍后重试')
  })
})
