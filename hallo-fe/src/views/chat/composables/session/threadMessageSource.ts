import { useToast } from '@/composables/useToast'
import messageService from '@/services/messageService'
import threadService from '@/services/threadService'
import type { PanelTab } from '@/stores/secondaryPanelStore'
import type { Message } from '@/types/message'
import {
  PAGE_SIZE,
  type MessageLoaderHooks,
  type MessageSource,
} from '@/views/chat/composables/session/useMessageLoader'
import type { Ref } from 'vue'

/**
 * thread 模式的加载差异：回复分页/上下文窗口、已读游标推进、定位后清掉搜索目标。
 * 列表/分页状态机由 useMessageLoader 统一持有。
 */
export function useThreadMessageSource(tab: Ref<PanelTab | undefined>) {
  const toast = useToast()

  // ============ 已读游标推进 ============
  /** 本次挂载是否处于激活态（onMounted 同步写入）：仅「打开该消息列」的挂载推进游标 */
  let mountedActivated = false
  /** 上次成功推送的游标 id：游标未前进（无新回复）时跳过请求 */
  let lastPushedReadId = 0
  /** watching 或激活挂载回复加载完 → threadService.markRead，游标不前进则跳过请求 */
  const markThreadRead = (messages: Message[]) => {
    if (!tab.value) return
    const last = [...messages].reverse().find((m) => m.id > 0)
    if (!last || last.id <= lastPushedReadId) return
    const targetId = last.id
    threadService
      .markRead(tab.value.chatType, tab.value.threadId, targetId)
      .then(() => {
        lastPushedReadId = targetId
      })
      .catch((e) => toast.error((e as Error)?.message || '已读状态同步失败'))
  }

  const source: MessageSource = {
    ready: () => !!tab.value,
    sessionKey: () => tab.value?.key ?? null,
    isRootMessage: (m) => m.id > 0 && m.id === tab.value?.threadId,
    canPage: () => !!tab.value,
    loadPage: async ({ anchorId, forward }) => {
      if (!tab.value) return []
      return messageService.getThreadReplies({
        uid: '',
        type: tab.value.chatType,
        rootId: tab.value.threadId,
        anchorId,
        forward,
        limit: PAGE_SIZE,
      })
    },
    loadContext: async (targetId) => {
      const before = 10
      const after = 10
      const context = await messageService.getMessageContext(
        targetId,
        tab.value!.chatType,
        before,
        after
      )
      const targetIndex = context.findIndex((m) => m.id === targetId)
      // 后端已按实际消息条数截取：不足 before/after 才说明该方向到底
      return {
        messages: context,
        found: targetIndex >= 0,
        hasMoreOlder: targetIndex >= before,
        hasMoreNewer: context.length - targetIndex - 1 >= after,
      }
    },
  }

  const loaderHooks: MessageLoaderHooks = {
    onInitialLoaded: ({ targetId, messages }) => {
      // 打开消息列即视为已读到最新：激活态挂载时回复加载完即推进游标，不依赖 watching（焦点）
      if (targetId == null && mountedActivated) {
        markThreadRead(messages)
      }
    },
    onTargetLocated: (locatedId) => {
      if (tab.value?.targetMessageId === locatedId) {
        tab.value.targetMessageId = null
      }
    },
    onTargetFallback: () => {
      toast.error('目标消息不存在')
    },
    onError: (error, phase) => {
      toast.error(
        error instanceof Error
          ? error.message
          : phase === 'context'
            ? '回复定位失败'
            : '回复加载失败'
      )
      // 初载失败回落到最新一页；重定位不回落
      return phase === 'context' ? true : undefined
    },
  }

  return {
    source,
    loaderHooks,
    markThreadRead,
    /** onMounted 记录本次挂载是否处于激活态（决定回复加载完成后是否推进已读游标） */
    setMountedActivated: (value: boolean) => {
      mountedActivated = value
    },
  }
}
