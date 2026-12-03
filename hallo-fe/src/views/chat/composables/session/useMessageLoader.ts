import { useToast } from '@/composables/useToast'
import { MessageStatus, SendStatus } from '@/enums/messageEnum'
import type { Message } from '@/types/message'
import { useAiStream, type AiStream } from '@/views/chat/composables/message/useAiStream'
import type { SessionPageRequest } from '@/views/chat/composables/session/sessionContext'
import type { ComputedRef, Ref } from 'vue'
import { computed, nextTick, ref } from 'vue'

export const PAGE_SIZE = 20

/** 模式提供的消息来源：请求函数 + 就绪/归属判断（模式差异集中在 source 与 hooks） */
export interface MessageSource {
  /** 本模式能否加载（会话对象/Tab 未就绪时不加载） */
  ready: () => boolean
  /** 会话身份：用于区分「进入会话」与「会话内定位」；未就绪返回 null */
  sessionKey: () => string | null
  /** 本模式能否分页（会话对象/Tab 未就绪时不分页） */
  canPage: () => boolean
  /** 判断消息是否属于当前会话（用户/群消息表 id 各自自增会碰撞，fast path 需校验归属） */
  belongsToSession?: (message: Message) => boolean
  /** 消息列根消息判定：末页会随回复一并返回，翻页计数需排除它 */
  isRootMessage?: (message: Message) => boolean
  /** 取一页：anchorId 为空表示取边界页；后端 forward=false 为 DESC、forward=true 为 ASC */
  loadPage: (request: SessionPageRequest) => Promise<Message[]>
  /** 目标消息上下文窗口（升序）；found=false 表示目标不存在/已撤回 */
  loadContext: (targetId: number) => Promise<{
    messages: Message[]
    found: boolean
    hasMoreOlder: boolean
    hasMoreNewer: boolean
  }>
}

/** 模式副作用钩子：加载器只管列表数据与分页状态，滚动/已读等动作由调用方注入 */
export interface MessageLoaderHooks {
  /** 初载并行工作（如群公告未读）：目标分支在提交后等待，最新页分支与请求并行 */
  onParallelLoad?: () => Promise<void>
  /** 初载提交后：最新页分支 targetId 为空；目标分支随后触发 onTargetLocated */
  onInitialLoaded?: (info: {
    targetId: number | null
    messages: Message[]
    newestId: number | null
  }) => void
  /** 目标定位完成（含 fast path）：调用方在此滚动/高亮目标并清理定位状态 */
  onTargetLocated?: (targetId: number) => void
  /** 目标不存在/已撤回：初载回落到最新页前调用；重定位不回落 */
  onTargetFallback?: (targetId: number) => void
  /** 加载失败；context 阶段返回 true 表示回落到最新页 */
  onError?: (
    error: unknown,
    phase: 'context' | 'page',
    targetId: number | null
  ) => boolean | undefined
}

export interface MessageLoader {
  /** 当前消息列表（含发送中的 id=0 占位；消息列根消息随末页进入） */
  messages: Ref<Message[]>
  /** AI 流式临时消息：与列表一起渲染，随会话切换清空 */
  aiStream: AiStream
  /** 任意加载中（初载 / 更早 / 更新），视图只需一个加载状态 */
  isLoading: ComputedRef<boolean>

  /** 更早的历史已取尽（hasMoreOlder 取反）：视图据此显示「消息已到顶部」 */
  reachedTop: ComputedRef<boolean>
  /** 加载会话或定位：会话变化走进入流程（含回落最新页），同会话内带目标走定位 */
  load: (targetId?: number) => Promise<void>

  /** 翻页：forward=false 取更早、true 取更新；是否可翻由内部守卫判定 */
  loadMore: (forward: boolean) => Promise<void>

  /** 追加一条消息到列表（发送/转发/WS 共用） */
  append: (message: Message) => void

  /**
   * 收到服务端回显：按 uid（发送中占位）或 id 匹配已有消息并回填，否则追加；
   * 追加的消息列回复同时更新根消息回复数。
   * @returns 是否为新追加（调用方据此决定已读回执、未读标记等副作用）
   */
  merge: (message: Message) => boolean

  /** 消息列回复 +1：更新根消息回复数与参与者；返回根消息（不在列表时为 undefined） */
  countReply: (message: Message) => Message | undefined

  /** 撤回：列表内该消息置为已撤回；是消息列回复时根消息回复数 -1 */
  recall: (message: Message, selfUid?: string) => void
}

/**
 * 消息加载器：消息列表生命周期的唯一所有者——列表数据、流式临时消息、加载/定位/翻页、
 * seq 守卫、列表提交与分页状态机。模式差异经 source（请求）与 hooks（副作用）注入，
 * 滚动等视图动作不回灌到加载器。
 */
export function useMessageLoader(options: {
  source: MessageSource
  hooks: MessageLoaderHooks
}): MessageLoader {
  const { source, hooks } = options
  const toast = useToast()

  // ============ 列表数据 ============
  const messages = ref<Message[]>([])
  /** AI 流式临时消息：WS 派发写入，列表合并渲染，进入新会话时清空 */
  const aiStream = useAiStream()

  // ============ 分页状态 ============
  const isInitialLoading = ref(false)
  const hasMoreOlder = ref(true)
  const hasMoreNewer = ref(false)
  const isLoadingOlder = ref(false)
  const isLoadingNewer = ref(false)

  /** 已进入的会话标识：区分「进入会话」与「会话内定位」 */
  let loadedKey: string | null = null

  /** 任意加载中（初载 / 更早 / 更新）：视图只需一个加载状态 */
  const isLoading = computed(
    () => isInitialLoading.value || isLoadingOlder.value || isLoadingNewer.value
  )

  /** 更早的历史已取尽：视图据此显示「消息已到顶部」、展示置顶根消息 */
  const reachedTop = computed(() => !hasMoreOlder.value)

  /** 加载序号：新加载启动后丢弃过期的异步响应（含翻页） */
  let loadSeq = 0

  /** 列表中最早的已持久化 id（跳过发送中 id=0 的占位） */
  const oldestPersistedIdOf = (list: Message[]): number | null => {
    for (const m of list) {
      if (m.id > 0) return m.id
    }
    return null
  }

  /** 列表中最新的已持久化 id */
  const newestPersistedIdOf = (list: Message[]): number | null => {
    for (let i = list.length - 1; i >= 0; i--) {
      if (list[i].id > 0) return list[i].id
    }
    return null
  }

  const commitReplace = (next: Message[]) => {
    messages.value = next
  }

  /** 页面是否包含消息列根消息：末页会随回复一并返回，不能算进回复条数 */
  const hasRootMessage = (list: Message[]) => {
    const isRoot = source.isRootMessage
    return isRoot ? list.some((m) => isRoot(m)) : false
  }

  /** 追加一条消息到列表（发送/转发/WS 共用） */
  const append = (message: Message) => {
    messages.value.push(message)
  }

  /** 收到服务端回显：先按 uid（发送中占位）后按 id 匹配，回填后不再是本地临时消息 */
  const merge = (message: Message) => {
    const existing =
      messages.value.find((m) => m.uid && m.uid === message.uid) ??
      messages.value.find((m) => m.id > 0 && m.id === message.id)
    if (existing) {
      existing.id = message.id
      existing.timestamp = message.timestamp
      existing.content = message.content
      existing.sendStatus = SendStatus.SEND_SUCCESS
      return false
    }
    messages.value.push(message)
    countReply(message)
    return true
  }

  /** 消息列回复 +1：同一发送者移到参与者首位，最多保留 3 个；返回根消息供调用方补未读标记 */
  const countReply = (message: Message) => {
    if (message.threadId == null) return undefined
    const root = messages.value.find((m) => m.id === message.threadId)
    if (!root) return undefined
    root.replyCount = (root.replyCount ?? 0) + 1
    root.threadParticipants = [
      message.from,
      ...(root.threadParticipants ?? []).filter((p) => p.uid !== message.from.uid),
    ].slice(0, 3)
    return root
  }

  /** 撤回：他人撤回的内容不再保留；本人撤回保留，供「重新编辑」回填 */
  const recall = (message: Message, selfUid?: string) => {
    const target = messages.value.find((m) => m.id === message.id)
    if (target) {
      target.status = MessageStatus.RECALLED
      if (target.from.uid !== selfUid) target.content = []
    }
    // 撤回消息列回复 → 根消息回复数 -1
    if (message.threadId != null) {
      const root = messages.value.find((m) => m.id === message.threadId)
      if (root) root.replyCount = Math.max(0, (root.replyCount ?? 1) - 1)
    }
  }

  const resetPaging = () => {
    hasMoreOlder.value = true
    hasMoreNewer.value = false
    isLoadingOlder.value = false
    isLoadingNewer.value = false
  }

  /** 目标消息若已在本列表且归属当前会话，返回它 */
  const findLoaded = (targetId: number) =>
    messages.value.find((m) => m.id === targetId && (source.belongsToSession?.(m) ?? true))

  /** 目标上下文窗口：提交后由 onTargetLocated 定位；返回是否命中目标 */
  const loadContextWindow = async (targetId: number): Promise<boolean> => {
    const context = await source.loadContext(targetId)
    if (!context.found) {
      hooks.onTargetFallback?.(targetId)
      return false
    }
    commitReplace(context.messages)
    hasMoreOlder.value = context.hasMoreOlder
    hasMoreNewer.value = context.hasMoreNewer
    await hooks.onParallelLoad?.()
    return true
  }

  /** 进入会话：重置分页后取目标上下文或最新一页；返回是否完成提交 */
  const loadFresh = async (targetId?: number): Promise<boolean> => {
    if (!source.ready()) return false
    const seq = ++loadSeq
    // 目标消息已在列表中：只通知定位完成，不重新请求
    if (targetId != null && findLoaded(targetId)) {
      hooks.onTargetLocated?.(targetId)
      return true
    }
    isInitialLoading.value = true
    resetPaging()
    try {
      if (targetId != null) {
        let hit = false
        try {
          hit = await loadContextWindow(targetId)
        } catch (error) {
          if (seq !== loadSeq) return false
          const fallback = hooks.onError?.(error, 'context', targetId) === true
          if (!fallback) return false
        }
        if (seq !== loadSeq) return false
        if (hit) {
          hooks.onInitialLoaded?.({
            targetId,
            messages: messages.value,
            newestId: newestPersistedIdOf(messages.value),
          })
          hooks.onTargetLocated?.(targetId)
          return true
        }
        // 目标不存在/已撤回：回落到最新一页
      }
      // 等一帧确保 DOM 落定再发请求
      await nextTick()
      const [page] = await Promise.all([
        source.loadPage({ anchorId: null, forward: false }),
        hooks.onParallelLoad?.() ?? Promise.resolve(),
      ])
      if (seq !== loadSeq) return false
      // 后端 forward=false 时 ORDER BY c_id DESC，反转后按时间正序显示
      const latest = page.reverse()
      commitReplace(latest)
      if (hasRootMessage(latest) || latest.length < PAGE_SIZE) hasMoreOlder.value = false
      hooks.onInitialLoaded?.({
        targetId: null,
        messages: latest,
        newestId: newestPersistedIdOf(latest),
      })
      return true
    } catch (error) {
      if (seq !== loadSeq) return false
      hooks.onError?.(error, 'page', targetId ?? null)
      return false
    } finally {
      // 过期时由新一次加载负责复位
      if (seq === loadSeq) isInitialLoading.value = false
    }
  }

  /** 会话内定位：已在列表只通知定位完成；否则按目标加载上下文窗口（缺失只提示，不回落） */
  const locateInSession = async (targetId: number) => {
    if (findLoaded(targetId)) {
      hooks.onTargetLocated?.(targetId)
      return
    }
    if (!source.ready()) return
    const seq = ++loadSeq
    try {
      const hit = await loadContextWindow(targetId)
      if (seq !== loadSeq) return
      if (hit) hooks.onTargetLocated?.(targetId)
    } catch (error) {
      if (seq !== loadSeq) return
      hooks.onError?.(error, 'context', targetId)
    }
  }

  /** 加载入口：会话变了走进入流程，同会话内带目标走定位 */
  const load = async (targetId?: number) => {
    if (!source.ready()) return
    const key = source.sessionKey()
    if (key == null || key !== loadedKey) {
      // 进入新会话先丢弃旧预览再加载：加载期间到达的新流不会被误清
      aiStream.reset()
      if (await loadFresh(targetId)) loadedKey = key
      return
    }
    if (targetId != null) await locateInSession(targetId)
  }

  const loadOlder = async () => {
    if (isLoadingOlder.value || !hasMoreOlder.value) return
    if (!source.canPage()) return
    const seq = loadSeq
    const anchorId = oldestPersistedIdOf(messages.value)
    isLoadingOlder.value = true
    try {
      const olderMessages = await source.loadPage({ anchorId, forward: false })
      // 会话切换/重定位后丢弃过期页
      if (seq !== loadSeq) return
      if (hasRootMessage(olderMessages) || olderMessages.length < PAGE_SIZE) {
        hasMoreOlder.value = false
      }
      if (olderMessages.length > 0) {
        const ascending = [...olderMessages].reverse()
        messages.value = [...ascending, ...messages.value]
      }
    } catch (error) {
      if (seq !== loadSeq) return
      toast.error(error instanceof Error ? error.message : '加载更早消息失败')
    } finally {
      isLoadingOlder.value = false
    }
  }

  const loadNewer = async () => {
    if (isLoadingNewer.value || !hasMoreNewer.value) return
    if (!source.canPage()) return
    const seq = loadSeq
    const anchorId = newestPersistedIdOf(messages.value)
    if (!anchorId) return
    isLoadingNewer.value = true
    try {
      const newerMessages = await source.loadPage({ anchorId, forward: true })
      // 会话切换/重定位后丢弃过期页
      if (seq !== loadSeq) return
      if (newerMessages.length < PAGE_SIZE) {
        hasMoreNewer.value = false
      }
      if (newerMessages.length > 0) {
        // 上下文窗口与 WS 追加可能重叠，按 id 去重后再追加
        const existingIds = new Set(messages.value.map((m) => m.id))
        const uniqueMessages = newerMessages.filter((m) => !existingIds.has(m.id))
        messages.value = [...messages.value, ...uniqueMessages]
        await nextTick()
      }
    } catch (error) {
      if (seq !== loadSeq) return
      toast.error(error instanceof Error ? error.message : '加载更新消息失败')
    } finally {
      isLoadingNewer.value = false
    }
  }

  return {
    messages,
    aiStream,
    isLoading,
    reachedTop,
    load,
    loadMore: (forward) => (forward ? loadNewer() : loadOlder()),
    append,
    merge,
    countReply,
    recall,
  }
}
