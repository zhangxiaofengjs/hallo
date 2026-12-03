import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { MessageSegmentType } from '@/enums/messageEnum'
import type { AnnouncementSegment, Message } from '@/types/message'
import type { AnnouncementWsEvent } from '@/views/chat/features/announcement/announcementStore'

/** 把消息里匹配的公告卡片置灰（撤回后前端只保留「已删除」状态） */
const markSegmentDeleted = (message: Message, match: (seg: AnnouncementSegment) => boolean) => {
  const seg = message.content?.find(
    (s): s is AnnouncementSegment => s.type === MessageSegmentType.ANNOUNCEMENT && match(s)
  )
  if (seg && seg.deleted !== 1) seg.deleted = 1
}

/**
 * 公告领域事件 → 会话流里的公告卡片补丁。
 * 编辑按旧消息 id（同一公告的新卡片不受影响），删除按公告 id（可能对应多张卡片）。
 */
export function patchAnnouncementMessages(messages: Message[], event: AnnouncementWsEvent) {
  if (event.eventType === UserEventTypeEnum.ANNOUNCEMENT_UPDATED && event.oldMessageId) {
    const message = messages.find((m) => m.id === event.oldMessageId)
    if (message) markSegmentDeleted(message, () => true)
    return
  }
  if (event.eventType === UserEventTypeEnum.ANNOUNCEMENT_DELETED && event.announcementId) {
    const announcementId = event.announcementId
    for (const message of messages) {
      markSegmentDeleted(message, (seg) => seg.announcementId === announcementId)
    }
  }
}
