import { describe, expect, it, vi } from 'vitest'
import { handleChunk } from './ai'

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
