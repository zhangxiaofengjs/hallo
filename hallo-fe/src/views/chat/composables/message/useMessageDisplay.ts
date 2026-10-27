import { MessageSegmentType } from '@/enums/messageEnum'
import { UserEnum } from '@/enums/userEnum'
import type { Message, MarkdownSegment } from '@/types/message'
import type { User } from '@/types/user'
import { formatMessageTime } from '@/utils/chatTimeUtil'
import { ref, triggerRef } from 'vue'

// ── Constants ────────────────────────────────────────────
const GROUP_WINDOW_MS = 5 * 60 * 1000

// AI 流式回复首 token 到达前的固定占位文案（尾部三点动画由 MessageSegmentRenderer 的 thinking 态渲染）
const AI_THINKING_PLACEHOLDER = '让我想一想'

// ── Types ─────────────────────────────────────────────────
export interface TimeSeparatorItem {
  type: 'time-separator'
  time: string
  key: string
}

export interface MessageItem {
  type: 'message'
  message: Message
  key: string
}

export type DisplayItem = TimeSeparatorItem | MessageItem

// ── Internal helpers ──────────────────────────────────────

function buildMessageItem(msg: Message): MessageItem {
  return {
    type: 'message',
    message: msg,
    key: `msg-${msg.uid || msg.id}`,
  }
}

function buildTimeSeparator(msg: Message): TimeSeparatorItem {
  return {
    type: 'time-separator',
    time: formatMessageTime(msg.timestamp),
    key: `time-${msg.uid || msg.id}`,
  }
}

function lastMsgItem(items: readonly DisplayItem[]): MessageItem | null {
  for (let i = items.length - 1; i >= 0; i--) {
    if (items[i].type === 'message') return items[i] as MessageItem
  }
  return null
}

function firstMsgItem(items: readonly DisplayItem[]): MessageItem | null {
  for (let i = 0; i < items.length; i++) {
    if (items[i].type === 'message') return items[i] as MessageItem
  }
  return null
}

/** 两条消息之间是否需要时间分割线（时间差 >= 5分钟） */
function needsTimeSeparator(prev: Message, curr: Message): boolean {
  if (!prev.timestamp || !curr.timestamp) return true
  return curr.timestamp - prev.timestamp >= GROUP_WINDOW_MS
}

// ── Composable ────────────────────────────────────────────

export function useMessageDisplay() {
  // 注意：必须是深响应式 ref（不能是 shallowRef）。
  // 消息渲染已拆到 MessageItem 子组件，回显等对 message 对象的原地修改必须能穿透
  // 组件边界触发重渲染；shallowRef 下 prop 引用不变，Vue 会跳过子组件更新，导致
  // 发送状态图标等 UI 卡在旧值（如一直转圈）。
  const displayItems = ref<DisplayItem[]>([])

  /** 全量重建（仅切换联系人时使用） */
  function replaceAll(messages: Message[]) {
    if (messages.length === 0) {
      displayItems.value = []
      return
    }

    const items: DisplayItem[] = []
    let prevMsg: Message | null = null

    for (const msg of messages) {
      if (!prevMsg || needsTimeSeparator(prevMsg, msg)) {
        items.push(buildTimeSeparator(msg))
      }

      items.push(buildMessageItem(msg))
      prevMsg = msg
    }

    displayItems.value = items
  }

  /** 增量追加一条新消息（WebSocket 到达 / 自己发送） */
  function appendMessage(msg: Message) {
    const items = [...displayItems.value]
    const prev = lastMsgItem(items)
    const prevMsg = prev?.message ?? null

    // 时间分割线：只看时间间隔
    if (!prevMsg || needsTimeSeparator(prevMsg, msg)) {
      items.push(buildTimeSeparator(msg))
    }

    items.push(buildMessageItem(msg))
    displayItems.value = items
  }

  /** 批量头部插入（加载更早的历史消息） */
  function prependMessages(messages: Message[]) {
    if (messages.length === 0) return

    const existing = [...displayItems.value]
    const firstExisting = firstMsgItem(existing)

    // 构建新消息的 DisplayItem 列表
    const newItems: DisplayItem[] = []
    let prevMsg: Message | null = null

    for (const msg of messages) {
      if (!prevMsg || needsTimeSeparator(prevMsg, msg)) {
        newItems.push(buildTimeSeparator(msg))
      }

      newItems.push(buildMessageItem(msg))
      prevMsg = msg
    }

    // 处理新旧消息之间的边界
    if (firstExisting && prevMsg) {
      // 边界不需要时间分割线 → 移除 existing 的第一条时间分割线
      if (!needsTimeSeparator(prevMsg, firstExisting.message)) {
        const sepIdx = existing.findIndex((item) => item.type === 'time-separator')
        if (sepIdx >= 0) {
          existing.splice(sepIdx, 1)
        }
      }
    }

    displayItems.value = [...newItems, ...existing]
  }

  /** 批量尾部追加（加载更新的消息） */
  function appendMessages(messages: Message[]) {
    for (const msg of messages) {
      appendMessage(msg)
    }
  }

  /** 原地更新一条消息的状态（服务器回执确认：id、timestamp、sendStatus 变化） */
  function updateMessage(msg: Message) {
    const items = displayItems.value
    for (let i = items.length - 1; i >= 0; i--) {
      const item = items[i]
      if (item.type === 'message') {
        const mi = item as MessageItem
        if (mi.message.uid === msg.uid) {
          mi.message.id = msg.id
          mi.message.timestamp = msg.timestamp
          mi.message.sendStatus = msg.sendStatus
          triggerRef(displayItems)
          return
        }
      }
    }
  }

  /**
   * AI 流式预览的统一入口。内部维护当前活动流 activeStreamId，并对 PART/END
   * 做活动流匹配守卫；统一负责占位文案注入、msg 组装与临时气泡的增删改
   * （key 以 stream- 前缀区分、不加时间分割线）。
   * start 时需传入被展示消息的 from/to（如 bot 与会话用户）。
   */
  let activeStreamId: string | null = null

  function handleAiStream(
    streamId: string,
    phase: 'start' | 'part' | 'end',
    from?: User,
    to?: User,
    content?: string
  ) {
    const streamKey = `stream-${streamId}`
    if (phase === 'start') {
      if (!from || !to) return
      activeStreamId = streamId
      if (displayItems.value.some((item) => item.key === streamKey)) return
      const msg: Message = {
        id: 0,
        uid: `stream-${streamId}`,
        from: {
          id: from.id ?? 0,
          uid: from.uid ?? '',
          token: '',
          nickname: from.nickname,
          avatar: from.avatar,
          type: UserEnum.USER,
        },
        to: {
          uid: to.uid ?? '',
          token: '',
          type: to.type,
          id: to.id,
        },
        content: [{ type: MessageSegmentType.MARKDOWN, content: AI_THINKING_PLACEHOLDER }],
        timestamp: Date.now(),
      }
      displayItems.value = [
        ...displayItems.value.filter(
          (item) => item.type !== 'message' || item.message.uid?.startsWith('stream-') !== true
        ),
        { type: 'message', message: msg, key: streamKey },
      ]
    } else if (phase === 'part') {
      if (streamId !== activeStreamId) return
      if (!content) return
      const item = displayItems.value.find((i) => i.key === `stream-${streamId}`)
      if (!item || item.type !== 'message') return
      const seg = (item as MessageItem).message.content[0] as MarkdownSegment | undefined
      if (seg) {
        seg.content = content
        triggerRef(displayItems)
      }
    } else if (phase === 'end') {
      if (streamId !== activeStreamId) return
      displayItems.value = displayItems.value.filter((item) => item.key !== streamKey)
      activeStreamId = null
    }
  }

  /** 切换会话等场景：丢弃当前活动流（临时气泡由 view 侧 replaceAll 一并清空） */
  function resetAiStream() {
    activeStreamId = null
  }

  /** 原地变更消息字段（如回复数/参与者/撤回状态）后触发视图刷新；
   *  HTTP 加载的消息无 uid，须按 id 兜底匹配 */
  function notifyChange(msg: Message) {
    for (const item of displayItems.value) {
      if (item.type !== 'message') continue
      const mi = (item as MessageItem).message
      if ((msg.uid && mi.uid === msg.uid) || (msg.id > 0 && mi.id === msg.id)) {
        triggerRef(displayItems)
        return
      }
    }
  }

  return {
    displayItems,
    replaceAll,
    appendMessage,
    prependMessages,
    appendMessages,
    updateMessage,
    notifyChange,
    handleAiStream,
    resetAiStream,
  }
}
