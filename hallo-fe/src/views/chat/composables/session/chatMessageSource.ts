import { useToast } from '@/composables/useToast'
import messageService from '@/services/messageService'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { User } from '@/types/user'
import {
  PAGE_SIZE,
  type MessageLoaderHooks,
  type MessageSource,
} from '@/views/chat/composables/session/useMessageLoader'
import { useAnnouncementStore } from '@/views/chat/features/announcement/announcementStore'
import type { ComputedRef, Ref } from 'vue'
import { useRouter } from 'vue-router'

export interface ChatMessageSourceDeps {
  /** 当前会话对象（初始/路由跳转期间可为空） */
  user: Ref<User | undefined>
  /** 群聊/单聊：只影响并行加载的群公告 */
  isGroup: ComputedRef<boolean>
  /** 登录用户：已读回执的接收方 */
  loginUser: Ref<User | undefined>
}

/**
 * main 模式的加载差异：消息来源与初载副作用（已读回执、群公告、URL 目标清理）。
 * 列表/分页状态机由 useMessageLoader 统一持有。
 */
export function useChatMessageSource(deps: ChatMessageSourceDeps) {
  const { user, isGroup, loginUser } = deps
  const router = useRouter()
  const toast = useToast()
  const websocketStore = useWebSocketStore()

  // ============ 已读回执（防抖 300ms） ============
  let readReceiptTimer: ReturnType<typeof setTimeout> | null = null
  const sendReadReceiptDebounced = (lastReadMessageId?: number) => {
    if (!user.value?.uid || !loginUser.value) return
    const targetType = isGroup.value ? 'group' : 'user'
    if (readReceiptTimer) clearTimeout(readReceiptTimer)
    readReceiptTimer = setTimeout(() => {
      websocketStore.sendReadReceipt(
        user.value!.uid,
        loginUser.value!.uid,
        targetType,
        lastReadMessageId
      )
      readReceiptTimer = null
    }, 300)
  }

  /** 定位完成后清掉 URL 目标：下一次点同一条消息就是一次真实导航，可重新定位 */
  const clearTargetQuery = () => {
    const current = router.currentRoute.value
    if (current.query.messageId === undefined) return
    const query = { ...current.query }
    delete query.messageId
    void router.replace({ path: current.path, query })
  }

  const source: MessageSource = {
    ready: () => !!user.value,
    sessionKey: () => (user.value ? `${user.value.type}:${user.value.uid}` : null),
    canPage: () => !!user.value,
    belongsToSession: (m) => m.to?.uid === user.value?.uid && m.to?.type === user.value?.type,
    loadPage: async ({ anchorId, forward }) => {
      if (!user.value) return []
      return messageService.getLoginUserMessages({
        uid: user.value.uid,
        type: user.value.type,
        anchorId,
        forward,
        limit: PAGE_SIZE,
      })
    },
    loadContext: async (targetId) => {
      const context = await messageService.getMessageContext(targetId, user.value!.type)
      return {
        messages: context,
        found: context.some((m) => m.id === targetId),
        hasMoreOlder: true,
        hasMoreNewer: true,
      }
    },
  }

  const loaderHooks: MessageLoaderHooks = {
    // 群聊：并行加载未读公告（群成员由会话面板的成员数据层自行加载）
    onParallelLoad: () => (isGroup.value ? useAnnouncementStore().loadUnread() : Promise.resolve()),
    onInitialLoaded: ({ targetId, messages, newestId }) => {
      if (targetId != null) {
        // 跳转到会话面板即视为进入会话：群聊推进到最新，单聊整体置已读
        sendReadReceiptDebounced()
        return
      }
      // 进入聊天时发送已读回执（仅当这批消息里存在未读）
      const hasUnread = messages.some((m) =>
        isGroup.value ? m.read === 0 : m.from.uid === user.value?.uid && m.read === 0
      )
      if (loginUser.value && hasUnread) {
        sendReadReceiptDebounced(newestId ?? undefined)
      }
    },
    onTargetLocated: () => clearTargetQuery(),
    onTargetFallback: () => clearTargetQuery(),
    onError: (error, phase, targetId) => {
      if (targetId != null) clearTargetQuery()
      toast.error(error instanceof Error ? error.message : '加载消息失败')
      return phase === 'context' ? false : undefined
    },
  }

  return {
    source,
    loaderHooks,
    sendReadReceiptDebounced,
    /** 面板卸载：丢弃尚未触发的已读回执 */
    dispose: () => {
      if (readReceiptTimer) {
        clearTimeout(readReceiptTimer)
        readReceiptTimer = null
      }
    },
  }
}
