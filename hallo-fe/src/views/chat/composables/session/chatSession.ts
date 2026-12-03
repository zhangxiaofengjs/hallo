import { MessageStatus } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message } from '@/types/message'
import type { User } from '@/types/user'
import { useChatMessageSource } from '@/views/chat/composables/session/chatMessageSource'
import type { SessionSource } from '@/views/chat/composables/session/sessionContext'
import { storeToRefs } from 'pinia'
import type { Ref } from 'vue'
import { computed, watch } from 'vue'
import { useRouter } from 'vue-router'

interface ChatSessionSourceOptions {
  /** 当前会话对象（初始/路由跳转期间可为空） */
  user: Ref<User | undefined>
  /** 要定位的消息 id */
  targetMessageId: Ref<number | null | undefined>
}

/**
 * 主聊天会话（main 模式）：会话消息加载/分页、AI 流式预览、会话消息 WS、已读回执、
 * 回复数维护、公告置灰、群签到补丁。共享的列表/分页/输入区/灯箱由引擎提供。
 */
export function createChatSessionSource(options: ChatSessionSourceOptions): SessionSource {
  const { user, targetMessageId } = options
  const router = useRouter()

  const isGroup = computed(() => user.value?.type === UserEnum.GROUP)
  const chatType = computed<UserEnum>(() => (isGroup.value ? UserEnum.GROUP : UserEnum.USER))

  const loginUser = storeToRefs(useLoginUserStore()).user
  const websocketStore = useWebSocketStore()
  const secondaryPanelStore = useSecondaryPanelStore()

  const { source, loaderHooks, sendReadReceiptDebounced, dispose } = useChatMessageSource({
    user,
    isGroup,
    loginUser,
  })

  return {
    chatType,
    source,
    loaderHooks,

    createBehavior(ctx, loader) {
      /** 点亮消息列的「有新回复」：仅关注者且不在看该消息列时（与桌面通知同一门控） */
      const markThreadUnread = (message: Message, root: Message) => {
        if (!message.follow || message.threadId == null) return
        const chatType = isGroup.value ? 'group' : 'user'
        if (secondaryPanelStore.isWatchingThread(chatType, message.threadId)) return
        root.threadUnread = true
      }

      // ============ WS：会话消息 ============
      // 一条 WS 消息按顺序过四层：会话类型 → 撤回 → 消息列回复 → 主会话流
      const handleMessage = (message: Message) => {
        // ① 会话类型：用户/群消息表 id 各自自增会碰撞，先按类型过滤
        if (message.to.type !== user.value?.type) return

        // ② 撤回：只就地补丁，不进后续追加流程；loader 内部回扣根消息回复数
        if (message.status === MessageStatus.RECALLED) {
          loader.recall(message, loginUser.value?.uid)
          return
        }

        // ③ 消息列回复（非广播）：只维护根消息的回复数/参与者/红点，不追加进主会话流
        if (message.threadId != null && !message.broadcast) {
          const root = loader.countReply(message)
          if (root) markThreadUnread(message, root)
          return
        }

        // ④ 主会话流（含广播回复）：只处理属于当前会话的消息
        // 单聊：对方发给我 / 我发出去的回显；群聊：两个方向 to 都是本群
        const isRelevantMessage =
          (user.value &&
            message.from.uid === user.value.uid &&
            message.to.uid === loginUser.value?.uid) ||
          (message.from.uid === loginUser.value?.uid && message.to.uid === user.value?.uid) ||
          (isGroup.value && message.to.uid === user.value?.uid)
        if (!isRelevantMessage) return

        // 服务端回显：命中本地占位则回填，否则追加（追加的广播回复由 loader 记回复数）
        const appended = loader.merge(message)
        if (!appended) return
        // 收到对方消息时自动发送已读回执
        if (message.from.uid !== loginUser.value?.uid && loginUser.value) {
          sendReadReceiptDebounced(message.id > 0 ? message.id : undefined)
        }
      }

      // ============ 会话级 watch ============
      watch(
        () => [user.value?.uid, user.value?.type],
        ([uid]) => {
          if (uid) ctx.chatInputRef.value?.focus()
        },
        { immediate: true }
      )

      // 会话切换或目标消息变化：一次加载决定是取最新一页还是目标上下文
      watch(
        () => [user.value?.uid, user.value?.type, targetMessageId.value] as const,
        ([uid, type, messageId], previous) => {
          const [previousUid, previousType] = previous ?? [undefined, undefined]
          if (uid === previousUid && type === previousType && messageId == null) return
          // 同步当前浏览对象（用于桌面通知判断）；旧会话的流式预览由 loader.load 进入新会话时清空
          websocketStore.setCurrentViewingUid(user.value?.uid || null)
          void loader.load(messageId ?? undefined)
        },
        { immediate: true }
      )

      /** 引用跳转：写 URL 目标消息，由会话加载 watch 统一定位 */
      const jumpToMessage = (messageId: number) => {
        const targetUser = user.value
        if (!targetUser?.uid) return
        void router.push({
          path: `/chat/${targetUser.type}/${targetUser.uid}`,
          query: { messageId: String(messageId) },
        })
      }
      // 正在看某消息列 → 清除主会话中对应根消息的「有新回复」标记
      watch(
        () => [secondaryPanelStore.activeKey, secondaryPanelStore.panelFocused],
        () => {
          const chatTypeForStore = isGroup.value ? 'group' : 'user'
          for (const m of loader.messages.value) {
            if (m.threadUnread && secondaryPanelStore.isWatchingThread(chatTypeForStore, m.id)) {
              m.threadUnread = false
            }
          }
        }
      )

      return {
        onMessage: handleMessage,

        jumpToMessage,

        onUnmounted: () => {
          // 离开聊天 → 清除当前浏览对象，避免残留导致桌面通知/未读徽标被误判为"正在看"
          websocketStore.setCurrentViewingUid(null)
          dispose()
        },

        extras: {},
      }
    },
  }
}
