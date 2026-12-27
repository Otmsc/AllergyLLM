import { describe, expect, it, vi } from 'vitest'
import { TextDecoder as NodeTextDecoder, TextEncoder as NodeTextEncoder } from 'node:util'
import { agentChatStream, handleChunk } from './ai'

if (!globalThis.TextEncoder) globalThis.TextEncoder = NodeTextEncoder
if (!globalThis.TextDecoder) globalThis.TextDecoder = NodeTextDecoder

describe('SSE 数据块解析（handleChunk）', () => {
  it('解析 meta 事件', () => {
    const onMeta = vi.fn()
    handleChunk('event:meta\ndata:{"conversationId":12,"provider":"DEEPSEEK"}\n\n', { onMeta })
    expect(onMeta).toHaveBeenCalledWith(expect.objectContaining({ conversationId: 12 }))
  })

  it('解析 delta 增量文本', () => {
    const onDelta = vi.fn()
    handleChunk('event:delta\ndata:{"text":"你好"}\n\n', { onDelta })
    expect(onDelta).toHaveBeenCalledWith('你好')
  })

  it('DEC-108：解析 reasoning 思考事件', () => {
    const onReasoning = vi.fn()
    const onDelta = vi.fn()
    handleChunk('event:reasoning\ndata:{"text":"先想想…"}\n\n', { onReasoning, onDelta })
    expect(onReasoning).toHaveBeenCalledWith('先想想…')
    expect(onDelta).not.toHaveBeenCalled()
  })

  it('解析 done 完整结构化结果', () => {
    const onDone = vi.fn()
    handleChunk('event:done\ndata:{"answer":"回答","riskResult":{"riskLevel":"HIGH"}}\n\n', { onDone })
    expect(onDone).toHaveBeenCalledWith(expect.objectContaining({ answer: '回答' }))
  })

  it('解析 error 事件并转为 Error', () => {
    const onError = vi.fn()
    handleChunk('event:error\ndata:{"message":"模型失败"}\n\n', { onError })
    expect(onError).toHaveBeenCalled()
    expect(onError.mock.calls[0][0].message).toBe('模型失败')
  })

  it('多行 data 拼接与非 JSON 回退为文本增量', () => {
    const onDelta = vi.fn()
    handleChunk('data:第一行\ndata:第二行\n\n', { onDelta })
    expect(onDelta).toHaveBeenCalledWith('第一行\n第二行')
  })

  it('忽略空数据块', () => {
    const onDelta = vi.fn()
    handleChunk('\n\n', { onDelta })
    expect(onDelta).not.toHaveBeenCalled()
  })
})

// 模拟 fetch 流式响应：按序返回 chunks，随后正常关闭连接（reader done）
function mockStream(chunks) {
  const encoder = new TextEncoder()
  let index = 0
  let finish
  const closed = new Promise((resolve) => { finish = resolve })
  globalThis.fetch = vi.fn().mockResolvedValue({
    ok: true,
    body: {
      getReader: () => ({
        read: () => {
          if (index < chunks.length) {
            return Promise.resolve({ done: false, value: encoder.encode(chunks[index++]) })
          }
          finish()
          return Promise.resolve({ done: true, value: undefined })
        }
      })
    }
  })
  return closed
}

const flush = () => new Promise((resolve) => setTimeout(resolve, 0))

describe('Agent 流式连接收尾（agentChatStream）', () => {
  it('收到 done 后正常关闭不应误报意外中断', async () => {
    const closed = mockStream([
      'event:meta\ndata:{"conversationId":1}\n\n',
      'event:delta\ndata:{"text":"你好"}\n\n',
      'event:done\ndata:{"answer":"你好"}\n\n'
    ])
    const onDone = vi.fn()
    const onError = vi.fn()
    agentChatStream({ message: 'hi' }, { onDone, onError })
    await closed
    await flush()
    expect(onDone).toHaveBeenCalledTimes(1)
    expect(onError).not.toHaveBeenCalled()
  })

  it('未收到终态事件就关闭应提示意外中断', async () => {
    const closed = mockStream([
      'event:meta\ndata:{"conversationId":1}\n\n',
      'event:delta\ndata:{"text":"部分内容"}\n\n'
    ])
    const onDone = vi.fn()
    const onError = vi.fn()
    agentChatStream({ message: 'hi' }, { onDone, onError })
    await closed
    await flush()
    expect(onDone).not.toHaveBeenCalled()
    expect(onError).toHaveBeenCalledTimes(1)
    expect(onError.mock.calls[0][0].message).toBe('流式连接意外结束')
  })

  it('error 事件后关闭不应重复报错', async () => {
    const closed = mockStream([
      'event:meta\ndata:{"conversationId":1}\n\n',
      'event:error\ndata:{"message":"模型失败"}\n\n'
    ])
    const onError = vi.fn()
    agentChatStream({ message: 'hi' }, { onError })
    await closed
    await flush()
    expect(onError).toHaveBeenCalledTimes(1)
    expect(onError.mock.calls[0][0].message).toBe('模型失败')
  })

  it('done 事件跨 chunk 拆包仍能正确收尾', async () => {
    const closed = mockStream([
      'event:delta\ndata:{"text":"你好"}\n\n',
      'event:done\ndata:{"ans',
      'wer":"你好"}\n\n'
    ])
    const onDone = vi.fn()
    const onError = vi.fn()
    agentChatStream({ message: 'hi' }, { onDone, onError })
    await closed
    await flush()
    expect(onDone).toHaveBeenCalledTimes(1)
    expect(onError).not.toHaveBeenCalled()
  })
})
