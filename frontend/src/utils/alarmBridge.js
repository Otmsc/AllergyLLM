/**
 * 手机闹钟桥（DEC-105）：
 * - 网页端没有权限修改系统闹钟 → 返回 { handled: false }，由页面降级为「导出 .ics 日历」；
 * - 安卓 App（Capacitor）内调用自定义插件 AlarmClock.setAlarms，一键写入系统时钟（重复闹钟优先，
 *   时钟应用不支持「每天重复」时由原生侧退化为单次闹钟并在结果中说明）。
 */

export function isNativePlatform() {
  return (
    typeof window !== 'undefined' &&
    !!window.Capacitor &&
    typeof window.Capacitor.isNativePlatform === 'function' &&
    window.Capacitor.isNativePlatform()
  )
}

export function nativeAlarmAvailable() {
  const plugin = typeof window !== 'undefined' ? window.Capacitor?.Plugins?.AlarmClock : null
  return !!(plugin && typeof plugin.setAlarms === 'function')
}

/**
 * 一键设置手机闹钟。
 * @param {{ drugName: string, times: string[], startDate?: string, endDate?: string }} payload
 * @returns {Promise<{ handled: boolean, count?: number, repeated?: boolean, message?: string, error?: string }>}
 */
export async function setPhoneAlarms(payload) {
  if (!isNativePlatform()) return { handled: false }
  const plugin = window.Capacitor?.Plugins?.AlarmClock
  if (!plugin || typeof plugin.setAlarms !== 'function') return { handled: false }
  const times = (payload.times || []).map((item) => {
    const [hour, minutes] = String(item).split(':').map(Number)
    return { hour, minutes }
  }).filter((item) => Number.isFinite(item.hour) && Number.isFinite(item.minutes))
  if (!times.length) return { handled: false }
  try {
    const res = await plugin.setAlarms({
      label: payload.drugName || '用药提醒',
      times
    })
    return {
      handled: true,
      count: res?.count ?? times.length,
      repeated: res?.repeated !== false,
      message: res?.message
    }
  } catch (err) {
    return { handled: false, error: err?.message || '设置手机闹钟失败' }
  }
}
