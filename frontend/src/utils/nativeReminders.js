/**
 * 安卓端本地通知（DEC-105）：按 reminder-schedule 逐点排程，App 关闭后仍会由系统闹钟服务触发。
 * 仅原生平台生效；网页端返回 { handled: false }，由 Web 端提醒引擎（系统通知 + 页内提示）承担。
 */
import { isNativePlatform } from './alarmBridge'
import { describeSlot } from './medicationReminder'

const BASE_ID = 5200

/**
 * 重新同步本地通知：先取消旧的待触发提醒，再按未来 7 天提醒点重新排程。
 * @param {Array} slots 服务端 reminder-schedule 返回的提醒点
 * @returns {Promise<{ handled: boolean, granted?: boolean, count?: number, error?: string }>}
 */
export async function syncNativeReminders(slots) {
  if (!isNativePlatform()) return { handled: false }
  let LocalNotifications
  try {
    ;({ LocalNotifications } = await import('@capacitor/local-notifications'))
  } catch {
    return { handled: false }
  }
  try {
    const perm = await LocalNotifications.checkPermissions()
    let granted = perm?.display === 'granted'
    if (!granted) {
      const req = await LocalNotifications.requestPermissions()
      granted = req?.display === 'granted'
    }
    if (!granted) return { handled: true, granted: false, count: 0 }

    const pending = await LocalNotifications.getPending()
    const pendingIds = (pending?.notifications || []).map((item) => item.id)
    if (pendingIds.length) {
      await LocalNotifications.cancel({ notifications: pendingIds.map((id) => ({ id })) })
    }

    const now = Date.now()
    const upcoming = (slots || [])
      .filter((slot) => slot.reminderEnabled !== false && new Date(slot.at).getTime() > now)
      .slice(0, 50)
    const notifications = upcoming.map((slot, index) => ({
      id: BASE_ID + index,
      title: `该吃药了 · ${slot.drugName}`,
      body: describeSlot(slot),
      schedule: { at: new Date(slot.at), allowWhileIdle: true },
      extra: { planId: slot.planId, slotTime: slot.slotTime }
    }))
    if (notifications.length) {
      await LocalNotifications.schedule({ notifications })
    }
    return { handled: true, granted: true, count: notifications.length }
  } catch (err) {
    return { handled: true, granted: false, error: err?.message || '本地通知排程失败' }
  }
}
