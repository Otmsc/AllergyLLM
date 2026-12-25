/**
 * 用药提醒引擎（DEC-105）：Web 端「系统通知 + 页内提示」。
 *
 * 说明：
 * - 浏览器标签页关闭后网页无法定时，因此 Web 端只在页面打开时（含后台标签页）提醒；
 *   App 关闭后的提醒由安卓端本地通知承担，浏览器端另有 .ics 导出兜底。
 * - 同一个提醒点（planId + at）只触发一次，避免刷新/轮询重复打扰。
 */

export const NOTIFICATION_STORAGE_KEY = 'allergy.firedReminders'

/** 提醒点的唯一键 */
export function slotKey(slot) {
  return `${slot.planId}|${slot.at}`
}

/** 通知正文：剂量 + 时间点 */
export function describeSlot(slot) {
  const dose = (slot.doseDesc || '').trim()
  return dose ? `${dose} · ${slot.slotTime}` : `${slot.slotTime} 的用药时间到了`
}

/**
 * 找出「已到点且在提醒窗口内」的提醒点。
 * @param {Array} slots 服务端 reminder-schedule 返回的提醒点
 * @param {Date} now 当前时间
 * @param {number} windowMinutes 提醒窗口（默认 15 分钟，避免轮询间隔漏发）
 */
export function dueSlots(slots, now = new Date(), windowMinutes = 15) {
  const nowMs = now.getTime()
  return (slots || []).filter((slot) => {
    if (slot.reminderEnabled === false) return false
    const at = new Date(slot.at)
    if (Number.isNaN(at.getTime())) return false
    const diff = nowMs - at.getTime()
    return diff >= 0 && diff <= windowMinutes * 60 * 1000
  })
}

export function notificationSupported() {
  return typeof window !== 'undefined' && 'Notification' in window
}

export function notificationPermission() {
  if (!notificationSupported()) return 'unsupported'
  return Notification.permission
}

export async function requestNotificationPermission() {
  if (!notificationSupported()) return 'unsupported'
  if (Notification.permission !== 'default') return Notification.permission
  try {
    return await Notification.requestPermission()
  } catch {
    return Notification.permission
  }
}

/** 弹系统通知；返回 Notification 实例（不支持/被拒时返回 null，由调用方降级页内提示） */
export function showSystemNotification(slot, onClick) {
  if (notificationPermission() !== 'granted') return null
  try {
    const notification = new Notification(`该吃药了 · ${slot.drugName}`, {
      body: describeSlot(slot),
      tag: slotKey(slot),
      requireInteraction: true
    })
    notification.onclick = () => {
      try {
        window.focus()
      } catch {
        /* 忽略 */
      }
      if (typeof onClick === 'function') onClick(slot)
      notification.close()
    }
    return notification
  } catch {
    return null
  }
}

function readFired(storage) {
  try {
    const raw = storage.getItem(NOTIFICATION_STORAGE_KEY)
    const list = raw ? JSON.parse(raw) : []
    return Array.isArray(list) ? list.filter((key) => typeof key === 'string') : []
  } catch {
    return []
  }
}

function writeFired(storage, keys) {
  try {
    storage.setItem(NOTIFICATION_STORAGE_KEY, JSON.stringify(keys.slice(-100)))
  } catch {
    /* 存储不可用时忽略（不阻断提醒） */
  }
}

/**
 * 创建提醒引擎。
 * @param {object} options
 * @param {() => Promise<Array>} options.fetchSlots 拉取未来提醒点
 * @param {(slot) => void} options.onFire 到点回调
 * @param {() => Date} [options.now]
 * @param {number} [options.intervalMs]
 * @param {number} [options.windowMinutes]
 * @param {Storage} [options.storage]
 */
export function createReminderEngine({
  fetchSlots,
  onFire,
  now = () => new Date(),
  intervalMs = 30000,
  windowMinutes = 15,
  storage = typeof sessionStorage !== 'undefined' ? sessionStorage : null
}) {
  let timer = null
  let running = false
  let fired = storage ? readFired(storage) : []

  async function tick() {
    if (!fetchSlots) return []
    let slots = []
    try {
      slots = (await fetchSlots()) || []
    } catch {
      return []
    }
    const due = dueSlots(slots, now(), windowMinutes)
    const firedNow = []
    for (const slot of due) {
      const key = slotKey(slot)
      if (fired.includes(key)) continue
      fired.push(key)
      firedNow.push(slot)
      try {
        onFire(slot)
      } catch {
        /* 单条提醒失败不影响其他提醒 */
      }
    }
    if (firedNow.length && storage) {
      writeFired(storage, fired)
    }
    return firedNow
  }

  function start() {
    if (running) return
    running = true
    tick()
    timer = setInterval(tick, intervalMs)
  }

  function stop() {
    running = false
    if (timer) {
      clearInterval(timer)
      timer = null
    }
  }

  return { start, stop, tick, isRunning: () => running }
}
