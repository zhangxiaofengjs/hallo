import type { UserEnum } from '@/enums/userEnum'
import type { WsEvent } from '@/services/webSocketClient'
import type { Message, MessageReaction } from '@/types/message'
import type { User } from '@/types/user'
import type { MessageReactionEvent } from '@/views/chat/composables/message/useMessageReaction'
import type {
  MessageLoader,
  MessageLoaderHooks,
  MessageSource,
} from '@/views/chat/composables/session/useMessageLoader'
import type {
  ChatInputHandle,
  MessageListHandle,
  SessionMode,
  ThreadContext,
} from '@/views/chat/types/session'
import type { ComputedRef, InjectionKey, Ref } from 'vue'
import { inject } from 'vue'

/** 会话 WS 领域事件载荷：字段随 eventType 变化（对应后端 UserEventType 的推送结构） */
export interface SessionWsEvent extends WsEvent {
  /** 错误/提示文案（撤回失败、发送失败） */
  message?: string
  /** 发送失败的消息 uid */
  uid?: string
  /** 头像变更 */
  userUid?: string
  avatar?: string
  /** AI 流式 */
  streamId?: string
  content?: string
  from?: User
  to?: User
  threadId?: number
  /** 表情反应 */
  messageId?: number
  reaction?: string
  reactions?: MessageReaction[]
  actorUid?: string
  added?: boolean
  /** 群签到 */
  groupUid?: string
  checkinId?: number
}

/** 会话上下文：模式（main/thread）与引擎共享的状态和操作句柄，由引擎创建、模式只在其上补差异 */
export interface SessionContext {
  /** 面板模式 */
  mode: SessionMode
  user: User | undefined
  chatType: ComputedRef<UserEnum>

  chatInputRef: Ref<ChatInputHandle | undefined>
  messageListRef: Ref<MessageListHandle | undefined>

  /** 引用/搜索跳转：主会话切换路由，消息列加载目标上下文后再滚动 */
  jumpToMessage: (messageId: number) => void

  /** 表情反应：切换（乐观更新 + 服务端校准 + 滚动修正）、WS 推送应用、可选表情集 */
  reactionRef: {
    reactions: Ref<string[]>
    toggle: (message: Message, reaction: string) => Promise<void>
    apply: (event: MessageReactionEvent) => void
  }
}

/** 分页请求：anchorId 为空表示取首/末一页 */
export interface SessionPageRequest {
  anchorId: number | null
  forward: boolean
}

/** 模式行为：引擎负责共享流程，模式只实现这些差异项 */
export interface SessionBehavior {
  onSent?: () => void
  canAddFiles?: () => boolean
  onFileAddRejected?: () => void

  /** WS 消息通道（type === 'message'） */
  onMessage: (message: Message) => void
  /** 其余领域事件（AI 流式与通用事件之外，如群签到） */
  onEvent?: (event: SessionWsEvent) => void

  jumpToMessage: (messageId: number) => void

  onMounted?: () => void
  onUnmounted?: () => void

  /** 模式专属返回值（main：公告补丁；thread：标题/关注/根消息撤回），引擎补默认值后注入 ThreadContext */
  extras: {
    /** thread：头部标题（会话名截断 + 消息列 id 兜底） */
    title?: ComputedRef<string>
    /** thread：根消息已撤回，输入区换成提示 */
    rootRecalled?: ComputedRef<boolean>
    followed?: Ref<boolean>
    /** thread：关注/取关成功后由特性组件回写状态 */
    setFollowed?: (value: boolean) => void
  }
}

export const SESSION_CONTEXT_KEY: InjectionKey<SessionContext> = Symbol('session-context')

/** 读取本面板的共通状态与能力（必须在 SessionPanel 子树中调用） */
export function useSessionContext(): SessionContext {
  const ctx = inject(SESSION_CONTEXT_KEY)
  if (!ctx) throw new Error('useSessionContext 必须在 SessionPanel 子树中使用')
  return ctx
}

export const THREAD_CONTEXT_KEY: InjectionKey<ThreadContext> = Symbol('thread-context')

/** 读取消息列上下文；主面板没有该上下文，返回 undefined */
export function useThreadContext(): ThreadContext | undefined {
  return inject(THREAD_CONTEXT_KEY, undefined)
}

/** main/thread 模式的入口契约：身份与消息来源由模式静态决定，行为在 ctx/loader 就绪后创建 */
export interface SessionSource {
  chatType: ComputedRef<UserEnum>
  source: MessageSource
  loaderHooks: MessageLoaderHooks
  /** thread 专属：置顶根消息（main 不提供） */
  rootMessage?: Ref<Message | null>
  createBehavior: (ctx: SessionContext, loader: MessageLoader) => SessionBehavior
}
