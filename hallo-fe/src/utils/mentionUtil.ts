import { MessageSegmentType } from '@/enums/messageEnum'
import type { MessageSegment, TextSegment } from '@/types/message'

/** 群聊 @所有人 在输入框中的占位文本（选择器插入 "@所有人 "） */
export const MENTION_ALL_TEXT = '所有人'

/** 群聊 @所有人 在编辑器 JSON / 消息段中的节点 id */
export const MENTION_ALL_ID = 'all'

/** 支持的 inline 文字样式（对应 ProseMirror mark type），序列化时仅保留这些 */
export const TEXT_MARKS = new Set(['bold', 'italic', 'strike', 'underline', 'code'])

/** 判断消息内容里是否 @了某用户（含 @所有人） */
export function isMentioningMe(segments: MessageSegment[] | undefined, myUid?: string): boolean {
  if (!segments || !myUid) return false
  return segments.some(
    (s) =>
      s.type === MessageSegmentType.MENTION_ALL ||
      (s.type === MessageSegmentType.MENTION && s.userUid === myUid),
  )
}

/**
 * 把消息内容里的 @成员/@所有人 段转成普通文本段（转发时使用）。
 * 转发目标可能是私聊或其他群，原成员不一定存在，且转发不应携带 @ 提醒语义，
 * 所以把 MENTION → TEXT("@昵称")、MENTION_ALL → TEXT("@所有人")，其余段原样保留。
 * 昵称优先用段内持久化的 nickname，回退到 memberNameMap 解析，再兜底 userUid。
 */
export function convertMentionsToText(
  segments: MessageSegment[],
  memberNameMap?: Record<string, string>,
): MessageSegment[] {
  return segments.map((s) => {
    if (s.type === MessageSegmentType.MENTION) {
      const nickname = s.nickname || memberNameMap?.[s.userUid] || s.userUid
      return { type: MessageSegmentType.TEXT, content: `@${nickname}` } as TextSegment
    }
    if (s.type === MessageSegmentType.MENTION_ALL) {
      return { type: MessageSegmentType.TEXT, content: `@${MENTION_ALL_TEXT}` } as TextSegment
    }
    return s
  })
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
