import http from './http'

// ------------------------------ AI Agent（阶段五后端接口） ------------------------------

/** AI 服务运行状态（模型/降级策略） */
export const getAiStatus = () => http.get('/ai/status')

/** Agent 问答（非流式）。payload: { message, conversationId?, topK?, profileId?, drugId? } */
export const agentChat = (data) => http.post('/ai/agent/chat', data)

/** Agent 白名单工具列表 */
export const agentTools = () => http.get('/ai/agent/tools')

/** 本人会话工具调用审计 */
export const agentAudit = (conversationId, page = 1, size = 20) =>
  http.get('/ai/agent/audit', { params: { conversationId, page, size } })

// ------------------------------ AI 会话管理（阶段四后端接口） ------------------------------

export const listAiConversations = (page = 1, size = 50) =>
  http.get('/ai/conversations', { params: { page, size } })

export const listAiMessages = (conversationId, page = 1, size = 200) =>
  http.get(`/ai/conversations/${conversationId}/messages`, { params: { page, size } })

export const deleteAiConversation = (conversationId) =>
  http.delete(`/ai/conversations/${conversationId}`)

// ------------------------------ SSE 流式（fetch + ReadableStream） ------------------------------

const SSE_TIMEOUT_MS = 180000

function readToken() {
  return localStorage.getItem('allergy_token') || ''
}

/**
 * Agent 流式问答（SSE：meta → delta* → done/error）。
 * 通过 fetch + ReadableStream 读取，支持 AbortController 取消（停止生成）。
 * 返回 { abort } 用于停止；事件经 callbacks 回调。
 *
 * @param {Object} payload 同 agentChat
 * @param {Object} callbacks { onMeta, onReasoning, onDelta, onDone, onError }
 * @returns {{ abort: Function }}
 */
export function agentChatStream(payload, callbacks) {
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), SSE_TIMEOUT_MS)

  const fail = (message) => {
    clearTimeout(timer)
    try {
      callbacks.onError?.(new Error(message))
    } catch {
      /* 回调异常不向外抛 */
    }
  }

  fetch(`${import.meta.env.VITE_API_BASE || '/api'}/ai/agent/chat/stream`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${readToken()}`
    },
    body: JSON.stringify(payload),
    signal: controller.signal
  })
    .then((response) => {
      if (!response.ok) {
        if (response.status === 401) {
          window.location.href = `${import.meta.env.BASE_URL}login`
          return
        }
        return response.json().then((body) => fail(body?.message || `服务返回 ${response.status}`))
          .catch(() => fail(`服务返回 ${response.status}`))
      }
      if (!response.body) {
        fail('当前浏览器不支持流式响应')
        return
      }
      const reader = response.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''
      // 收到 done/error 终态事件后，服务端关闭连接属正常收尾，不再视为意外中断
      let settled = false
      const dispatch = {
        ...callbacks,
        onDone: (data) => {
          settled = true
          callbacks.onDone?.(data)
        },
        onError: (error) => {
          settled = true
          callbacks.onError?.(error)
        }
      }

      const pump = () =>
        reader
          .read()
          .then(({ done, value }) => {
            clearTimeout(timer)
            if (done) {
              if (buffer.trim()) handleChunk(buffer, dispatch)
              if (!settled) callbacks.onError?.(new Error('流式连接意外结束'))
              return
            }
            buffer += decoder.decode(value, { stream: true })
            const events = buffer.split('\n\n')
            buffer = events.pop() || ''
            events.forEach((raw) => handleChunk(raw, dispatch))
            return pump()
          })
          .catch((error) => {
            clearTimeout(timer)
            if (error?.name === 'AbortError') return
            if (settled) return
            callbacks.onError?.(new Error('连接中断：请点击重试'))
          })

      pump()
    })
    .catch((error) => {
      if (error?.name === 'AbortError') {
        // 用户主动停止，不视为错误
        clearTimeout(timer)
        return
      }
      fail('无法连接服务器，请稍后重试')
    })

  return {
    abort: () => {
      clearTimeout(timer)
      controller.abort()
    }
  }
}

/** 解析单个 SSE 数据块（可能含多行 data），导出以便单测。 */
export function handleChunk(raw, callbacks) {
  const lines = raw.split('\n')
  let event = 'message'
  const dataLines = []
  for (const line of lines) {
    if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trim())
    }
  }
  if (!dataLines.length) return
  const dataText = dataLines.join('\n')
  let data = dataText
  try {
    data = JSON.parse(dataText)
  } catch {
    /* 非 JSON 数据按纯文本处理 */
  }
  const { onMeta, onReasoning, onDelta, onDone, onError } = callbacks
  if (event === 'meta') onMeta?.(data)
  else if (event === 'reasoning') onReasoning?.(typeof data === 'object' ? data.text : data)
  else if (event === 'delta') onDelta?.(typeof data === 'object' ? data.text : data)
  else if (event === 'done') onDone?.(data)
  else if (event === 'error') onError?.(new Error(typeof data === 'object' ? data.message : data))
  else onDelta?.(dataText)
}
