import { shallowRef, triggerRef } from 'vue'
import type { Message, FileAttachment } from '@/types/message'
import { MessageType } from '@/enums/messageEnum'
import { resolveAttachment } from '@/views/chat/composables/file/useFileUpload'
import { formatMessageTime } from '@/utils/chatTimeUtil'

// ── Constants ────────────────────────────────────────────
const GROUP_WINDOW_MS = 5 * 60 * 1000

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
  attachment: FileAttachment | null
  /** 是否与上一条消息属于同一视觉组（同发送者 + 5分钟内），控制头像显隐 */
  grouped: boolean
  /** 在分组中的位置 */
  groupPosition: 'first' | 'middle' | 'last' | 'single'
}

export type DisplayItem = TimeSeparatorItem | MessageItem

// ── Internal helpers ──────────────────────────────────────

function buildMessageItem(
  msg: Message,
  grouped: boolean,
  groupPosition: MessageItem['groupPosition'],
): MessageItem {
  const isMedia = msg.messageType === MessageType.IMAGE || msg.messageType === MessageType.FILE
  return {
    type: 'message',
    message: msg,
    key: `msg-${msg.uid || msg.id}`,
    attachment: isMedia ? resolveAttachment(msg) : null,
    grouped,
    groupPosition,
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

/** 两条消息是否应视觉合并（同发送者 + 时间差 < 5分钟） */
function shouldGroup(prev: Message, curr: Message): boolean {
  if (prev.from.uid !== curr.from.uid) return false
  const diff = curr.timestamp - prev.timestamp
  return diff > 0 && diff < GROUP_WINDOW_MS
}

/** 两条消息之间是否需要时间分割线（时间差 >= 5分钟） */
function needsTimeSeparator(prev: Message, curr: Message): boolean {
  if (!prev.timestamp || !curr.timestamp) return true
  return curr.timestamp - prev.timestamp >= GROUP_WINDOW_MS
}

/** 计算 groupPosition 转换（当 prev 后面追加了一条新消息时） */
function nextGroupPosition(
  current: MessageItem['groupPosition'],
  nextIsGrouped: boolean,
): MessageItem['groupPosition'] {
  if (nextIsGrouped) {
    if (current === 'single') return 'first'
    if (current === 'last') return 'middle'
    return current // 'first' / 'middle' 不变
  } else {
    if (current === 'first') return 'single'
    if (current === 'middle') return 'last'
    if (current === 'last') return 'single'
    return current // 'single' 不变
  }
}

// ── Composable ────────────────────────────────────────────

export function useMessageDisplay() {
  const displayItems = shallowRef<DisplayItem[]>([])

  /** 全量重建（仅切换联系人时使用） */
  function replaceAll(messages: Message[]) {
    if (messages.length === 0) {
      displayItems.value = []
      return
    }

    const items: DisplayItem[] = []
    let prevMsg: Message | null = null

    for (let i = 0; i < messages.length; i++) {
      const msg = messages[i]

      if (!prevMsg || needsTimeSeparator(prevMsg, msg)) {
        items.push(buildTimeSeparator(msg))
      }

      const grouped = prevMsg ? shouldGroup(prevMsg, msg) : false
      const nextMsg = messages[i + 1] ?? null
      const nextGrouped = nextMsg ? shouldGroup(msg, nextMsg) : false
      const groupPosition: MessageItem['groupPosition'] = grouped
        ? nextGrouped ? 'middle' : 'last'
        : nextGrouped ? 'first' : 'single'

      items.push(buildMessageItem(msg, grouped, groupPosition))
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

    const grouped = prevMsg ? shouldGroup(prevMsg, msg) : false

    // 修正前一条消息的 groupPosition
    if (prev) {
      const newPos = nextGroupPosition(prev.groupPosition, grouped)
      if (newPos !== prev.groupPosition) {
        const idx = items.indexOf(prev)
        items[idx] = { ...prev, groupPosition: newPos }
      }
    }

    items.push(buildMessageItem(msg, grouped, grouped ? 'last' : 'single'))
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

    for (let i = 0; i < messages.length; i++) {
      const msg = messages[i]

      if (!prevMsg || needsTimeSeparator(prevMsg, msg)) {
        newItems.push(buildTimeSeparator(msg))
      }

      const grouped = prevMsg ? shouldGroup(prevMsg, msg) : false
      const nextMsg = messages[i + 1] ?? null
      const nextGrouped = nextMsg ? shouldGroup(msg, nextMsg) : false
      const groupPosition: MessageItem['groupPosition'] = grouped
        ? nextGrouped ? 'middle' : 'last'
        : nextGrouped ? 'first' : 'single'

      newItems.push(buildMessageItem(msg, grouped, groupPosition))
      prevMsg = msg
    }

    // 处理新旧消息之间的边界
    if (firstExisting && prevMsg) {
      const existingFirstMsg = firstExisting.message

      // 边界不需要时间分割线 → 移除 existing 的第一条时间分割线
      if (!needsTimeSeparator(prevMsg, existingFirstMsg)) {
        const sepIdx = existing.findIndex((item) => item.type === 'time-separator')
        if (sepIdx >= 0) {
          existing.splice(sepIdx, 1)
        }
      }

      // 边界消息是否应视觉合并
      if (shouldGroup(prevMsg, existingFirstMsg)) {
        // 调整新消息列表最后一条
        const lastNew = newItems[newItems.length - 1]
        if (lastNew.type === 'message') {
          const newPos = nextGroupPosition(lastNew.groupPosition, true)
          newItems[newItems.length - 1] = { ...lastNew, groupPosition: newPos }
        }
        // 调整已有消息列表第一条
        const fi = existing.indexOf(firstExisting)
        existing[fi] = {
          ...firstExisting,
          grouped: true,
          groupPosition: nextGroupPosition(firstExisting.groupPosition, false),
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
          // 如果之前没有附件，尝试重新解析
          const isMedia =
            msg.messageType === MessageType.IMAGE || msg.messageType === MessageType.FILE
          if (isMedia && !mi.attachment) {
            mi.attachment = resolveAttachment(msg)
          }
          triggerRef(displayItems)
          return
        }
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
  }
}
