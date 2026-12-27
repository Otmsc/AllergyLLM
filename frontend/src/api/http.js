import axios from 'axios'
import { ElMessage } from 'element-plus'
import { clearAuth } from '../stores/auth'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 15000
})

// 后端冷启动可能需要数十秒，期间前端已可访问；连接级失败先探测后端就绪再重试一次，
// 避免「前端先起、后端未就绪」窗口内登录直接报错（BUG-047）。
// 等待预算 20 次×1.5s≈30s：实测 12s 不足以覆盖冷启动，用户仍在窗口内报错。
// probe 可替换，供单测注入。
export const backendWait = {
  attempts: 20,
  intervalMs: 1500,
  probe: async () => {
    try {
      // DEC-109：使用专用轻量健康接口探测（不再 GET 只支持 POST 的 /auth/login，
      // 避免后端返回 405/500 日志噪音与误判）；2xx/4xx 均说明后端已监听
      const res = await probeClient.get('/health', { validateStatus: () => true })
      return res.status >= 200 && res.status < 500
    } catch {
      return false
    }
  }
}

const probeClient = axios.create({ baseURL: http.defaults.baseURL, timeout: 2500 })

// 跳转实现可替换，供单测注入（jsdom 不实现真实导航）
export const navigation = {
  pathname: () => window.location.pathname,
  redirect: (url) => {
    window.location.href = url
  }
}

async function waitForBackend() {
  for (let i = 0; i < backendWait.attempts; i++) {
    if (await backendWait.probe()) return true
    if (i < backendWait.attempts - 1) {
      await new Promise((resolve) => setTimeout(resolve, backendWait.intervalMs))
    }
  }
  return false
}

function isBackendUnreachable(error) {
  // 超时请求可能已到达后端，不自动重试
  if (error.code === 'ECONNABORTED') return false
  if (!error.response) return true
  const { status, data } = error.response
  // 502/504 或代理级 500（纯文本）= 连接失败，请求未被后端处理，重试安全
  return status === 502 || (status >= 500 && typeof data !== 'object')
}

let startupNoticeShown = false

// 40302 = 需先完成敏感个人信息处理同意（评审 P0-4）：提示并跳转同意页。
function consentRequired(message) {
  const text = message || '需先完成敏感个人信息处理同意'
  ElMessage.error(text)
  const consentPath = `${import.meta.env.BASE_URL}consent`
  if (navigation.pathname() !== consentPath) {
    navigation.redirect(consentPath)
  }
  return Promise.reject(new Error(text))
}

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('allergy_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body.code === 'number') {
      if (body.code === 0) {
        return body.data
      }
      if (body.code === 40302) {
        return consentRequired(body.message)
      }
      ElMessage.error(body.message || '请求失败')
      return Promise.reject(new Error(body.message || '请求失败'))
    }
    return body
  },
  async (error) => {
    const config = error.config
    if (config && !config._backendRetried && isBackendUnreachable(error)) {
      config._backendRetried = true
      if (!startupNoticeShown) {
        startupNoticeShown = true
        ElMessage.info('后端服务尚未就绪，正在等待启动…')
      }
      const ready = await waitForBackend()
      if (ready) {
        startupNoticeShown = false
        return http.request(config)
      }
    }
    const status = error.response?.status
    const bizCode = error.response?.data?.code
    if (bizCode === 40302) {
      return consentRequired(error.response?.data?.message)
    }
    let message = error.response?.data?.message || ''
    if (!message) {
      // 区分后端不可达/超时，避免一律显示模糊的“网络异常”（环境无关表述）
      if (error.code === 'ECONNABORTED') {
        message = '请求超时，请稍后重试'
      } else if (status && status >= 500) {
        message = '服务器响应异常，请稍后重试'
      } else {
        message = '无法连接服务器，请稍后重试'
      }
    }
    if (status === 401) {
      if ((config?.url || '').includes('/auth/login')) {
        // 登录接口自身的 401 = 账号或密码错误：必须弹出后端文案。
        // 此前统一走「会话过期」分支，在登录页既不跳转也不提示，表现为点击无反应（BUG-053）
        ElMessage.error(error.response?.data?.message || '用户名或密码错误')
      } else {
        clearAuth()
        const loginPath = `${import.meta.env.BASE_URL}login`
        if (navigation.pathname() !== loginPath) {
          navigation.redirect(loginPath)
        }
      }
    } else {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  }
)

export default http
