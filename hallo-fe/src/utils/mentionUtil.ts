import { MessageSegmentType } from '@/enums/messageEnum'
import type { MessageSegment, TextSegment } from '@/types/message'

/** 群聊 @所有人 在输入框中的占位文本（选择器插入 "@所有人 "） */
export const MENTION_ALL_TEXT = '所有人'

/** 判断消息内容里是否 @了某用户（含 @所有人） */
export function isMentioningMe(segments: MessageSegment[] | undefined, myUid?: string): boolean {
  if (!segments || !myUid) return false
  return segments.some(
    (s) =>
      s.type === MessageSegmentType.MENTION_ALL ||
      (s.type === MessageSegmentType.MENTION && s.userUid === myUid),
  )
}

/** 去掉首尾 TEXT 段的多余空白（与旧逻辑 trim 保持一致） */
export function trimBoundaryWhitespace(segments: MessageSegment[]): MessageSegment[] {
  const out = segments.slice()

  // 头部：去掉首个 TEXT 段的前导空白
  if (out.length > 0 && out[0].type === MessageSegmentType.TEXT) {
    const t = out[0] as TextSegment
    const trimmed = t.content.replace(/^\s+/, '')
    if (trimmed) {
      out[0] = { ...t, content: trimmed }
    } else {
      out.shift()
    }
  }

  // 尾部：去掉最后一个 TEXT 段的尾随空白
  if (out.length > 0 && out[out.length - 1].type === MessageSegmentType.TEXT) {
    const t = out[out.length - 1] as TextSegment
    const trimmed = t.content.replace(/\s+$/, '')
    if (trimmed) {
      out[out.length - 1] = { ...t, content: trimmed }
    } else {
      out.pop()
    }
  }

  return out
}
