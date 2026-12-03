import axios from 'axios'
import { ElMessage } from 'element-plus'
import { clearAuth } from '../stores/auth'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 15000
})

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
      ElMessage.error(body.message || '请求失败')
      return Promise.reject(new Error(body.message || '请求失败'))
    }
    return body
  },
  (error) => {
    const status = error.response?.status
    let message = error.response?.data?.message || ''
    if (!message) {
      // 区分后端不可达/超时，避免一律显示模糊的“网络异常”
      if (error.code === 'ECONNABORTED') {
        message = '请求超时，请稍后重试'
      } else if (status && status >= 500) {
        message = '服务器响应异常：请确认后端服务已启动（http://127.0.0.1:8080）'
      } else {
        message = '无法连接服务器：请确认后端服务已启动（http://127.0.0.1:8080）'
      }
    }
    if (status === 401) {
      clearAuth()
      const loginPath = `${import.meta.env.BASE_URL}login`
      if (window.location.pathname !== loginPath) {
        window.location.href = loginPath
      }
    } else {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  }
)

export default http
