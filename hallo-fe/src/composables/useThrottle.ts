import { onScopeDispose } from 'vue'

/**
 * 尾沿节流：每 delay 毫秒最多执行一次 fn，且延迟到窗口末尾执行。
 * 窗口内已有待执行任务时再次调用会被忽略（不重置计时），因此持续触发期间
 * 仍会按固定间隔反复执行，供调用方读取执行时的最新状态。
 */
export function useThrottle(fn: () => void, delay: number) {
  let timer: ReturnType<typeof setTimeout> | null = null

  const cancel = () => {
    if (timer) {
      clearTimeout(timer)
      timer = null
    }
  }

  const run = () => {
    if (timer) return
    timer = setTimeout(() => {
      timer = null
      fn()
    }, delay)
  }

  onScopeDispose(cancel)

  return { run, cancel }
}
