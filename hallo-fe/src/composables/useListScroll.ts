import { useThrottle } from '@/composables/useThrottle'
import { nextTick, ref } from 'vue'

/** 距边缘多少 px 内算到达边界 */
const SCROLL_THRESHOLD = 50
/** 滚动后等待多久再判断是否到达边界 */
const SCROLL_LOAD_DELAY = 350

export interface ListScrollOptions {
  /** 每次调用时取当前滚动容器元素（未挂载/已卸载时返回 undefined） */
  getContainer: () => HTMLElement | undefined
  /** 到达边界时触发翻页：forward=false 取更早、true 取更新 */
  onLoad: (forward: boolean) => void
}

/**
 * 列表滚动：维护贴底状态与位置快照，滚动稳定后到达顶部/底部即触发对应方向加载，
 * 并提供滚动到底与位置恢复（Tab 隐藏切回时用）。
 */
export function useListScroll(options: ListScrollOptions) {
  const { getContainer, onLoad } = options

  const nearBottom = ref(true)

  /** 按当前滚动位置刷新贴底状态 */
  const syncNearBottom = () => {
    const el = getContainer()
    if (el) {
      nearBottom.value = el.scrollTop + el.clientHeight >= el.scrollHeight - SCROLL_THRESHOLD
    }
  }

  /** 当前滚动位置快照；恢复时贴底则回到底部，否则回到原像素位置 */
  let preservedScrollTop = 0
  let preservedNearBottom = true

  const saveScroll = () => {
    const el = getContainer()
    if (!el) return
    preservedScrollTop = el.scrollTop
    preservedNearBottom = nearBottom.value
  }

  /** 滚动稳定后到达边界即触发翻页（窗口内重复触发由节流与 loader 守卫吸收） */
  const { run: scheduleLoadCheck } = useThrottle(() => {
    const el = getContainer()
    if (!el) return
    if (el.scrollTop <= SCROLL_THRESHOLD) onLoad(false)
    if (nearBottom.value) onLoad(true)
  }, SCROLL_LOAD_DELAY)

  /** scroll 事件入口：同步贴底状态与位置快照，再节流判断是否需要加载 */
  const handleScroll = () => {
    syncNearBottom()
    saveScroll()
    scheduleLoadCheck()
  }

  /** 滚动到底部（同步置贴底标记） */
  const scrollToBottom = (animate: boolean = true) => {
    nearBottom.value = true
    nextTick(() => {
      const el = getContainer()
      if (!el) return
      el.scrollTo({ top: el.scrollHeight, behavior: animate ? 'smooth' : 'auto' })
    })
  }

  /** 恢复隐藏前的滚动位置：原来贴底则回到底部，否则回到原像素位置 */
  const restoreScroll = () => {
    nextTick(() => {
      const el = getContainer()
      if (!el) return
      if (preservedNearBottom) {
        el.scrollTop = el.scrollHeight
        nearBottom.value = true
        return
      }
      el.scrollTop = preservedScrollTop
      syncNearBottom()
    })
  }

  return { nearBottom, handleScroll, scrollToBottom, restoreScroll }
}
