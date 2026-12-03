import { useToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { SendStatus } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import { useLightboxStore } from '@/stores/lightboxStore'
import type { PanelTab } from '@/stores/secondaryPanelStore'
import { useUsersStore } from '@/stores/usersStore'
import { useWebSocketStore, type WsPayload } from '@/stores/websocketStore'
import type { Message } from '@/types/message'
import type { User } from '@/types/user'
import { useMessageReaction } from '@/views/chat/composables/message/useMessageReaction'
import { createChatSessionSource } from '@/views/chat/composables/session/chatSession'
import {
  SESSION_CONTEXT_KEY,
  THREAD_CONTEXT_KEY,
  type SessionBehavior,
  type SessionContext,
  type SessionWsEvent,
} from '@/views/chat/composables/session/sessionContext'
import { createThreadMode } from '@/views/chat/composables/session/threadSession'
import { useChatInputComposer } from '@/views/chat/composables/session/useChatInputComposer'
import {
  useMessageLoader,
  type MessageLoader,
} from '@/views/chat/composables/session/useMessageLoader'
import type {
  ChatInputComposer,
  ChatInputHandle,
  MessageListHandle,
  SessionMode,
} from '@/views/chat/types/session'
import type { ComputedRef, Ref } from 'vue'
import { computed, onMounted, onUnmounted, provide, ref, watch } from 'vue'

export interface UseSessionOptions {
  /** 面板模式：实例创建后不变 */
  mode: SessionMode
  /** main：当前会话对象（初始/路由跳转期间可为空） */
  user: Ref<User | undefined>
  /** main：要定位的消息 id */
  targetMessageId: Ref<number | null | undefined>
  chatInputRef: Ref<ChatInputHandle | undefined>
  messageListRef: Ref<MessageListHandle | undefined>
  /** thread：消息列 Tab */
  tab: Ref<PanelTab | undefined>
}

/**
 * 会话面板引擎：按 mode 选行为实现，对外一次性返回面板所需的全部数据：
 * 共享上下文（provide）、列表所有者（传给 MessageList）、输入区与两个 v-model、模式专属项（引擎补默认值）。
 */
export function useSession(options: UseSessionOptions): {
  /** 会话共享上下文：provide 给面板子树 */
  sessionContext: SessionContext
  /** 消息列表所有者：传给 MessageList */
  messageLoader: MessageLoader
  chatInputComposer: ChatInputComposer
  /** 群成员：输入区 @ 候选与头部人数 */
  members: ComputedRef<User[]>
} {
  const { mode, user, targetMessageId, tab, chatInputRef, messageListRef } = options
  const toast = useToast()
  const websocketStore = useWebSocketStore()
  const lightboxStore = useLightboxStore()

  const sessionModeSource =
    mode === 'main' ? createChatSessionSource({ user, targetMessageId }) : createThreadMode({ tab })

  const messageLoader = useMessageLoader({
    source: sessionModeSource.source,
    hooks: {
      ...sessionModeSource.loaderHooks,
      // 滚动属于视图层：加载器只通知提交/定位时机，由引擎绑定到消息列表
      onInitialLoaded: (info) => {
        // 最新页提交后滚到底；目标分支的定位由 onTargetLocated 完成
        if (info.targetId == null) messageListRef.value?.scrollToBottom(false)
        sessionModeSource.loaderHooks.onInitialLoaded?.(info)
      },
      onTargetLocated: (targetId) => {
        messageListRef.value?.scrollToMessage?.(targetId)
        sessionModeSource.loaderHooks.onTargetLocated?.(targetId)
      },
    },
  })
  // 表情反应：动作归会话（切换、推送应用），滚动归消息列表（徽标撑高后把消息滚回可视区）
  const reactionState = useMessageReaction({
    getMessages: () => messageLoader.messages.value,
    getChatType: () => sessionModeSource.chatType.value,
  })

  // 行为对象依赖 ctx（createBehavior(ctx, loader)），用可回填的引用避免循环声明
  const behaviorBox: { current?: SessionBehavior } = {}

  /** 会话共享状态：消息数据归 loader，ctx 只对外暴露派生能力与操作句柄 */
  const sessionContext: SessionContext = {
    mode: mode,
    // 会话对方：消息列取根消息的 to（根消息由 thread 模式自持，未加载时为空）
    get user(): User | undefined {
      return mode === 'main' ? user.value : (sessionModeSource.rootMessage?.value?.to ?? undefined)
    },
    chatType: sessionModeSource.chatType,
    chatInputRef: chatInputRef,
    messageListRef: messageListRef,
    // 引用/搜索跳转：主会话切路由，消息列加载目标后再滚动
    jumpToMessage: (messageId) => behaviorBox.current?.jumpToMessage(messageId),
    reactionRef: {
      reactions: reactionState.reactions,
      toggle: async (message, reaction) => {
        await reactionState.toggleReaction(message, reaction)
        messageListRef.value?.scrollMessageIntoView?.(message)
      },
      apply: reactionState.applyReaction,
    },
  }

  // 群成员：按会话群 uid 拉取（消息列的会话对方由根消息推导），主会话/消息列共享同一份名录缓存
  const usersStore = useUsersStore()
  const groupUid = computed(() =>
    sessionContext.user?.type === UserEnum.GROUP ? sessionContext.user.uid : undefined
  )
  watch(groupUid, (uid) => usersStore.ensureGroupMembers(uid), { immediate: true })
  const members = computed(() => usersStore.membersOf(groupUid.value))

  const behavior = sessionModeSource.createBehavior(sessionContext, messageLoader)
  behaviorBox.current = behavior
  provide(SESSION_CONTEXT_KEY, sessionContext)

  // 消息列上下文：只在 thread 模式注入，主面板拿不到
  if (mode === 'thread' && tab.value && sessionModeSource.rootMessage) {
    provide(THREAD_CONTEXT_KEY, {
      threadId: tab.value.threadId,
      rootMessage: sessionModeSource.rootMessage,
      followed: behavior.extras.followed ?? ref(false),
      setFollowed: behavior.extras.setFollowed ?? (() => {}),
      title: behavior.extras.title ?? computed(() => ''),
      rootRecalled: behavior.extras.rootRecalled ?? computed(() => false),
    })
  }

  // ============ 输入区 ============
  const { composer: chatInputComposer } = useChatInputComposer({
    chatType: sessionContext.chatType,
    // 消息列面板与 Tab 一一对应（SecondaryPanelView 按 key 复用），threadId 在实例内不变
    threadId: mode === 'thread' ? tab.value?.threadId : undefined,
    chatInputRef,
    getTargetUser: () => sessionContext.user,
    messageLoader: messageLoader,
    canAddFiles: behavior.canAddFiles,
    onFileAddRejected: behavior.onFileAddRejected,
    // 滚动归视图：发送成功后回到底部（scrollToBottom 会同步置贴底，清空输入后的布局变化由列表自己补滚）
    onSent: () => {
      messageListRef.value?.scrollToBottom()
      behavior.onSent?.()
    },
  })

  // ============ WS 派发：通用事件与 AI 流式在此处理，其余交给模式 ============
  const handleCommonEvent = (event: SessionWsEvent): boolean => {
    if (event.eventType === UserEventTypeEnum.RECALL_FAILED) {
      toast.error(event.message || '撤回失败')
      return true
    }
    if (event.eventType === UserEventTypeEnum.SEND_FAILED) {
      const pending = messageLoader.messages.value.find(
        (message) => message.uid === event.uid && message.sendStatus === SendStatus.SENDING
      )
      if (pending) {
        pending.sendStatus = SendStatus.SEND_FAIL
        toast.error(event.message || '消息发送失败')
      }
      return true
    }
    if (event.eventType === UserEventTypeEnum.MESSAGE_REACTION) {
      sessionContext.reactionRef.apply(event)
      return true
    }
    if (event.eventType === UserEventTypeEnum.USER_AVATAR_UPDATED) {
      if (event.userUid && event.avatar != null) {
        // 消息里的发送者是快照，头像变更需就地改已加载的消息才能立刻刷新
        for (const m of messageLoader.messages.value) {
          if (m.from.uid === event.userUid) m.from.avatar = event.avatar
        }
      }
      return true
    }
    return false
  }
  /**
   * AI 流式 START 是否属于本面板：
   * 主会话按 threadId 为空 + 会话对方匹配；消息列按 threadId 匹配。
   * START 的 to 是触发消息的收件人，即会话对方（单聊 bot / 群聊群 / 根消息的 to）。
   */
  const matchAiStreamStart = (event: SessionWsEvent) => {
    const threadId = mode === 'thread' ? (tab.value?.threadId ?? null) : null
    if ((event.threadId ?? null) !== threadId) return null
    const to = sessionContext.user
    if (!to || event.to?.uid !== to.uid) return null
    return { from: event.from, to }
  }

  /** AI 流式预览：PART/END 由活动流守卫匹配，START 在此判断归属 */
  const handleAiStreamEvent = (event: SessionWsEvent): boolean => {
    if (!event.streamId) return false
    if (event.eventType === UserEventTypeEnum.AI_STREAM_START) {
      const target = matchAiStreamStart(event)
      if (target) {
        messageLoader.aiStream.handle(event.streamId, 'start', target.from, target.to)
      }
      return true
    }
    if (event.eventType === UserEventTypeEnum.AI_STREAM_PART) {
      messageLoader.aiStream.handle(event.streamId, 'part', undefined, undefined, event.content)
      return true
    }
    if (event.eventType === UserEventTypeEnum.AI_STREAM_END) {
      messageLoader.aiStream.handle(event.streamId, 'end')
      return true
    }
    return false
  }
  const handleWsPayload = (type: string, data?: WsPayload) => {
    if (type === 'message' && data) {
      behavior.onMessage(data as Message)
    } else if (type === 'event' && data) {
      const event = data as SessionWsEvent
      if (handleCommonEvent(event) || handleAiStreamEvent(event)) return
      behavior.onEvent?.(event)
    }
  }

  // ============ 生命周期 ============
  let unsubscribeWs: (() => void) | null = null
  onMounted(() => {
    unsubscribeWs = websocketStore.subscribe(handleWsPayload)
    behavior.onMounted?.()
  })

  onUnmounted(() => {
    behavior.onUnmounted?.()
    // 灯箱是全局单例：本面板卸载时收掉，避免留下指向已卸载面板的「编辑」回调
    lightboxStore.close()
    if (unsubscribeWs) {
      unsubscribeWs()
      unsubscribeWs = null
    }
  })

  return {
    sessionContext,
    messageLoader,
    chatInputComposer,
    members,
  }
}
