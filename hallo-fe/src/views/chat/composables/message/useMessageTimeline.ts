import { MessageSegmentType } from '@/enums/messageEnum'
import type { Message, NoticeSegment } from '@/types/message'
import { toHumanTime } from '@/utils/dateUtil'
import { computed, type ComputedRef, type Ref } from 'vue'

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
}

/** 系统通知消息：时间线层判定后独立成项，居中渲染，不参与气泡交互 */
export interface NoticeItem {
  type: 'notice'
  message: Message
  key: string
}

export type TimelineItem = TimeSeparatorItem | MessageItem | NoticeItem

// ── Internal helpers ──────────────────────────────────────

function buildMessageItem(msg: Message): MessageItem {
  return {
    type: 'message',
    message: msg,
    key: `msg-${msg.uid || msg.id}`,
  }
}

/** 通知文案：通知消息只取 NOTICE 段的 content，命中即由时间线层决定居中展示 */
export function noticeContentOf(msg: Message): string {
  const seg = msg.content?.find((s) => s.type === MessageSegmentType.NOTICE) as
    | NoticeSegment
    | undefined
  return seg?.content ?? ''
}

function buildTimelineItem(msg: Message): MessageItem | NoticeItem {
  const notice = noticeContentOf(msg)
  if (notice) {
    return { type: 'notice', message: msg, key: `msg-${msg.uid || msg.id}` }
  }
  return buildMessageItem(msg)
}

function buildTimeSeparator(msg: Message): TimeSeparatorItem {
  return {
    type: 'time-separator',
    time: toHumanTime(msg.timestamp),
    key: `time-${msg.uid || msg.id}`,
  }
}

/** 两条消息之间是否需要时间分割线（时间差 >= 5分钟） */
function needsTimeSeparator(prev: Message, curr: Message): boolean {
  if (!prev.timestamp || !curr.timestamp) return true
  return curr.timestamp - prev.timestamp >= GROUP_WINDOW_MS
}

/** 由消息序列构建时间线：按时间间隔插入分割线，通知消息独立成项 */
function buildTimeline(messages: readonly Message[]): TimelineItem[] {
  const items: TimelineItem[] = []
  let prevMsg: Message | null = null

  for (const msg of messages) {
    if (!prevMsg || needsTimeSeparator(prevMsg, msg)) {
      items.push(buildTimeSeparator(msg))
    }
    items.push(buildTimelineItem(msg))
    prevMsg = msg
  }

  return items
}

/**
 * 消息时间线投影：由加载器持有的消息序列 + AI 流式临时消息派生渲染项，
 * 不存储消息副本。分隔线、通知项类型与文案都随消息变化自动重算。
 */
export function useMessageTimeline(
  messages: Ref<Message[]>,
  streamingMessage: Ref<Message | null>
): ComputedRef<TimelineItem[]> {
  return computed(() => {
    const items = buildTimeline(messages.value)
    const stream = streamingMessage.value
    if (stream?.uid) {
      items.push({ type: 'message', message: stream, key: stream.uid })
    }
    return items
  })
}
