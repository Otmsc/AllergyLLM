/**
 * 共享防抖工具：等待 wait 毫秒无新调用后才执行 fn，期间重复调用只保留最后一次参数。
 * flush 立即执行待处理调用；cancel 丢弃待处理调用；pending 查询是否有待处理调用。
 */
export function debounce(fn, wait = 300) {
  let timer = null
  let pendingArgs = null

  function invoke() {
    timer = null
    const args = pendingArgs || []
    pendingArgs = null
    fn(...args)
  }

  function debounced(...args) {
    pendingArgs = args
    if (timer !== null) clearTimeout(timer)
    timer = setTimeout(invoke, wait)
  }

  debounced.flush = () => {
    if (timer === null) return false
    clearTimeout(timer)
    invoke()
    return true
  }

  debounced.cancel = () => {
    if (timer !== null) clearTimeout(timer)
    timer = null
    pendingArgs = null
  }

  debounced.pending = () => timer !== null

  return debounced
}
