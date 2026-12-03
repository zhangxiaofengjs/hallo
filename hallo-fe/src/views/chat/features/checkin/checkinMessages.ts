import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import type { Message } from '@/types/message'
import { getCheckinSegment } from '@/utils/checkinUtil'
import type { CheckinWsEvent } from '@/views/chat/features/checkin/checkinStore'

/** 卡片补丁用到的载荷字段：CheckinWsEvent 只声明了 store 侧读取的部分 */
type CheckinCardEvent = CheckinWsEvent & {
  messageId?: number
  joinerUid?: string
  joinerNickname?: string
  joinerAvatar?: string
  segment?: { completedCount?: number; totalCount?: number }
}

/** 群签到领域事件 → 会话流里的签到卡片补丁（横幅/弹窗由签到特性自持） */
export function patchCheckinMessages(
  messages: Message[],
  event: CheckinCardEvent,
  groupUid: string
) {
  if (event.groupUid !== groupUid) return
  switch (event.eventType) {
    case UserEventTypeEnum.CHECKIN_JOINED:
      patchJoined(messages, event)
      break
    case UserEventTypeEnum.CHECKIN_CLOSED:
      patchClosed(messages, event)
      break
  }
}

/** 成员签到 → 消息卡片按服务端绝对计数补丁（避免本地自增与服务端漂移），并追加签到人头像 */
const patchJoined = (messages: Message[], event: CheckinCardEvent) => {
  const newCount = Number(event.newCount)
  const totalCount = Number(event.totalCount)
  if (!Number.isFinite(newCount) && !Number.isFinite(totalCount)) return
  const msg = messages.find((m) => getCheckinSegment(m)?.checkinId === event.checkinId)
  if (!msg) return
  const seg = getCheckinSegment(msg)
  if (!seg || seg.status === 1) return
  if (Number.isFinite(newCount)) seg.completedCount = newCount
  if (Number.isFinite(totalCount)) seg.totalCount = totalCount
  if (event.joinerUid) {
    const existing = seg.signedUsers ?? []
    if (!existing.some((u) => u.uid === event.joinerUid)) {
      seg.signedUsers = [
        ...existing,
        {
          uid: event.joinerUid,
          nickname: event.joinerNickname ?? '',
          avatar: event.joinerAvatar ?? '',
        },
      ]
    }
  }
}

/** 签到结束 → 消息卡片写回服务端终态快照（优先按 messageId，缺失按 checkinId 兜底） */
const patchClosed = (messages: Message[], event: CheckinCardEvent) => {
  const msg =
    messages.find((m) => m.id === event.messageId) ??
    messages.find((m) => getCheckinSegment(m)?.checkinId === event.checkinId)
  if (!msg) return
  const seg = getCheckinSegment(msg)
  if (!seg || seg.status === 1) return
  const snapshot = event.segment
  seg.status = 1
  if (snapshot) {
    const cc = Number(snapshot.completedCount)
    if (Number.isFinite(cc)) seg.completedCount = cc
    const tc = Number(snapshot.totalCount)
    if (Number.isFinite(tc)) seg.totalCount = tc
  }
}
