// DEC-105 用药提醒引擎：到点判定、去重、失败不抛
import { describe, expect, it, vi } from 'vitest'
import {
  createReminderEngine,
  describeSlot,
  dueSlots,
  slotKey
} from './medicationReminder'

const slot = (over = {}) => ({
  planId: 1,
  drugName: '阿莫西林胶囊',
  doseDesc: '0.25g×2粒',
  slotTime: '08:00',
  at: '2026-12-25T08:00:00',
  reminderEnabled: true,
  ...over
})

function memoryStorage() {
  const store = {}
  return {
    getItem: (k) => (k in store ? store[k] : null),
    setItem: (k, v) => {
      store[k] = String(v)
    }
  }
}

describe('dueSlots', () => {
  it('到点且在 15 分钟窗口内才算到点', () => {
    const now = new Date('2026-12-25T08:05:00')
    expect(dueSlots([slot()], now)).toHaveLength(1)
    expect(dueSlots([slot()], new Date('2026-12-25T07:59:00'))).toHaveLength(0)
    expect(dueSlots([slot()], new Date('2026-12-25T08:20:00'))).toHaveLength(0)
  })

  it('关闭提醒的计划不触发', () => {
    const now = new Date('2026-12-25T08:01:00')
    expect(dueSlots([slot({ reminderEnabled: false })], now)).toHaveLength(0)
  })
})

describe('describeSlot / slotKey', () => {
  it('有剂量时正文含剂量与时间点', () => {
    expect(describeSlot(slot())).toBe('0.25g×2粒 · 08:00')
    expect(describeSlot(slot({ doseDesc: null }))).toBe('08:00 的用药时间到了')
    expect(slotKey(slot())).toBe('1|2026-12-25T08:00:00')
  })
})

describe('createReminderEngine', () => {
  it('同一提醒点只触发一次（刷新/轮询不重复）', async () => {
    const storage = memoryStorage()
    const onFire = vi.fn()
    const engine = createReminderEngine({
      fetchSlots: async () => [slot()],
      onFire,
      now: () => new Date('2026-12-25T08:02:00'),
      storage
    })

    const first = await engine.tick()
    const second = await engine.tick()

    expect(first).toHaveLength(1)
    expect(second).toHaveLength(0)
    expect(onFire).toHaveBeenCalledTimes(1)
    expect(onFire.mock.calls[0][0].drugName).toBe('阿莫西林胶囊')
  })

  it('拉取失败时静默返回空，不抛错', async () => {
    const engine = createReminderEngine({
      fetchSlots: async () => {
        throw new Error('network down')
      },
      onFire: vi.fn(),
      now: () => new Date(),
      storage: memoryStorage()
    })
    await expect(engine.tick()).resolves.toEqual([])
  })

  it('start 后立即检查一次，stop 后不再轮询', async () => {
    vi.useFakeTimers()
    try {
      const fetchSlots = vi.fn(async () => [])
      const engine = createReminderEngine({
        fetchSlots,
        onFire: vi.fn(),
        intervalMs: 1000,
        storage: memoryStorage()
      })
      engine.start()
      expect(fetchSlots).toHaveBeenCalledTimes(1)
      await vi.advanceTimersByTimeAsync(2000)
      expect(fetchSlots).toHaveBeenCalledTimes(3)
      engine.stop()
      await vi.advanceTimersByTimeAsync(3000)
      expect(fetchSlots).toHaveBeenCalledTimes(3)
    } finally {
      vi.useRealTimers()
    }
  })
})
