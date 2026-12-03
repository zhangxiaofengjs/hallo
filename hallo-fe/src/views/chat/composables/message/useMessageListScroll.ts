import { useListScroll } from '@/composables/useListScroll'
import type { Message } from '@/types/message'
import type { TimelineItem } from '@/views/chat/composables/message/useMessageTimeline'
import type { Ref } from 'vue'
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'

export interface MessageListScrollOptions {
  /** 滚动容器（v-card-text 的根元素） */
  getContainer: () => HTMLElement | undefined
  /** 消息内容容器：高度变化时按跟随策略补滚 */
  getContent: () => HTMLElement | undefined
  /** 到达边界时触发翻页：forward=false 取更早、true 取更新 */
  onLoad: (forward: boolean) => void
  /** 消息流展示项：尾部追加时累计「新消息」提示 */
  items: Ref<TimelineItem[]>
}

/**
 * 消息列表滚动：贴底跟随、定位高亮、翻页位置保持、Tab 显隐时的位置保存/恢复。
 * 滚动是纯视图行为，由 MessageList 自持，不进入会话加载器。
 */
export function useMessageListScroll(options: MessageListScrollOptions) {
  const { getContainer, getContent, onLoad, items } = options

  const { nearBottom, handleScroll, scrollToBottom, restoreScroll } = useListScroll({
    getContainer,
    onLoad,
  })

  // 内容长高（图片/字体/根消息插入）或容器变矮（输入框增高）时贴底补滚
  let followObserver: ResizeObserver | null = null
  onMounted(() => {
    nextTick(() => {
      const container = getContainer()
      const content = getContent()
      if (!container || !content) return
      followObserver = new ResizeObserver(() => {
        if (nearBottom.value) {
          scrollToBottom(false)
        }
      })
      followObserver.observe(container)
      followObserver.observe(content)
    })
  })
  onUnmounted(() => {
    clearMessageHighlight()
    if (followObserver) {
      followObserver.disconnect()
      followObserver = null
    }
  })

  // ============ 定位消息 ============
  let highlightTimer: ReturnType<typeof setTimeout> | null = null
  let highlightedEl: HTMLElement | null = null

  const clearMessageHighlight = () => {
    if (highlightTimer) {
      clearTimeout(highlightTimer)
      highlightTimer = null
    }
    highlightedEl?.classList.remove('highlight-flash')
    highlightedEl = null
  }

  /** 搜索结果跳转：滚动到指定消息并临时高亮闪烁 */
  const scrollToMessage = (messageId: number) => {
    // 定位后立即不再视为贴底，避免上下文渲染/图片加载的高度变化把列表拉回底部
    nearBottom.value = false
    nextTick(() => {
      const container = getContainer()
      if (!container) return
      const el = container.querySelector(`[data-message-id="${messageId}"]`) as HTMLElement | null
      if (!el) return
      el.scrollIntoView({ block: 'center' })
      clearMessageHighlight()
      // 移除类后强制回流，确保连续定位同一消息也能重新播放闪烁动画
      void el.offsetWidth
      el.classList.add('highlight-flash')
      highlightedEl = el
      highlightTimer = setTimeout(() => {
        el.classList.remove('highlight-flash')
        if (highlightedEl === el) highlightedEl = null
        highlightTimer = null
      }, 2000)
    })
  }

  /** 表情行追加在气泡下方：消息底部被裁时把列表下滚刚好溢出的距离 */
  const scrollMessageIntoView = (message: Message) => {
    nextTick(() => {
      const container = getContainer()
      const el = container?.querySelector<HTMLElement>(`[data-message-id="${message.id}"]`)
      if (!container || !el) return
      const overflow = el.getBoundingClientRect().bottom - container.getBoundingClientRect().bottom
      if (overflow > 0) container.scrollTop += overflow
    })
  }

  // ============ 新消息提示 ============
  /** 「回到底部」浮层：向上翻看历史期间新到达的消息条数（用户回到底部后归零） */
  const newMessageCount = ref(0)

  // 计数只在不贴底时累加，因此回到贴底即可清零
  watch(nearBottom, (value) => {
    if (value) newMessageCount.value = 0
  })

  /** 列表中最后一条消息/通知的 key（跳过时间分割线） */
  const lastMessageKey = (list: readonly TimelineItem[]): string | null => {
    for (let i = list.length - 1; i >= 0; i--) {
      if (list[i].type !== 'time-separator') return list[i].key
    }
    return null
  }

  /** 列表中第一项的 key：头部 prepend 判定用 */
  const firstItemKey = (list: readonly TimelineItem[]): string | null => list[0]?.key ?? null

  // 监听消息流尾部变化：仅「尾部追加」且用户不在底部时累加「新消息」计数；
  // 全量替换（切换会话）或尾部移除（AI 流结束移除临时气泡）时归零，避免误提示。
  // 注意 watch 为异步触发，回调读取的是同步流程结束后的 nearBottom，天然排除了
  // 「自己发送/切会话」这类随后立刻 scrollToBottom 的路径。
  watch(items, (current, previous) => {
    const tail = lastMessageKey(current)
    if (!tail) {
      newMessageCount.value = 0
      return
    }
    const prevTail = previous ? lastMessageKey(previous) : null
    // 尾部未变：加载更早历史（头部 prepend）或原地更新
    if (tail === prevTail) {
      // 首项换了才是头部 prepend，按高度差补回视口锚点；原地更新的首项 key 不变
      if (previous && firstItemKey(current) !== firstItemKey(previous)) {
        const prevHeight = getContainer()?.scrollHeight ?? 0
        nextTick(() => {
          const el = getContainer()
          if (el) el.scrollTop = el.scrollHeight - prevHeight
        })
      }
      return
    }
    // 尾部变化但旧尾部仍在列表内 → 尾部追加；否则是整表替换 / 移除，归零
    const isTailAppend = prevTail != null && current.some((item) => item.key === prevTail)
    if (!isTailAppend) {
      newMessageCount.value = 0
      return
    }
    // 用户不在底部时新消息不再自动贴底，累加提示；在底部时父级会自动滚动到底
    if (!nearBottom.value) {
      newMessageCount.value += 1
    }
  })

  return {
    newMessageCount,
    handleScroll,
    scrollToBottom,
    scrollToMessage,
    scrollMessageIntoView,
    restoreScroll,
  }
}
