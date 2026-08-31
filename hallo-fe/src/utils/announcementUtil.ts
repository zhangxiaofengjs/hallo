import { MessageSegmentType } from '@/enums/messageEnum'
import type { AnnouncementSegment, Message } from '@/types/message'

/** 提取消息中的群公告卡片消息片段（无则 null） */
export function getAnnouncementSystemSegment(message: Message): AnnouncementSegment | null {
  const seg = (message.content ?? []).find(
    (s): s is AnnouncementSegment => s.type === MessageSegmentType.ANNOUNCEMENT
  )
  return seg ?? null
}

/** 公告消息气泡的附加样式类 */
export function announcementCardClass(message: Message): Record<string, boolean> {
  const seg = getAnnouncementSystemSegment(message)
  if (!seg) return {}
  return {
    'announcement-bubble': true,
    'announcement-bubble--deleted': seg.deleted === 1,
  }
}
