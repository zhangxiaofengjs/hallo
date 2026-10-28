import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import type { Message } from '@/types/message'
import { getCheckinSegment } from '@/utils/checkinUtil'
import type { CheckinCenterLike } from '@/views/chat/types/session'
import type { ComputedRef, Ref } from 'vue'

/** 群签到消息卡片补丁：将签到领域事件同步到主会话流中的签到消息卡片 */
export function useCheckin(options: {
  messages: Ref<Message[]>
  notifyChange: (msg: Message) => void
  isGroup: ComputedRef<boolean>
  groupUid: () => string | undefined
  getCheckinCenter: () => CheckinCenterLike | undefined
}) {
  const { messages, notifyChange, isGroup, groupUid, getCheckinCenter } = options

  /** 群签到领域事件路由：横幅/弹窗由 CheckinCenter 自持，消息卡片在此补丁 */
  const routeCheckinEvent = (event: any) => {
    if (!isGroup.value || event.groupUid !== groupUid()) return
    getCheckinCenter()?.handleEvent(event)
    switch (event.eventType) {
      case UserEventTypeEnum.CHECKIN_JOINED:
        patchCheckinJoinedCount(event)
        break
      case UserEventTypeEnum.CHECKIN_CLOSED:
        patchCheckinClosedSnapshot(event)
        break
    }
  }

  /** 成员签到 → 消息卡片按服务端绝对计数补丁（避免本地自增与服务端漂移），并追加签到人头像 */
  const patchCheckinJoinedCount = (event: any) => {
    const newCount = Number(event.newCount)
    const totalCount = Number(event.totalCount)
    if (!Number.isFinite(newCount) && !Number.isFinite(totalCount)) return
    const msg = messages.value.find((m) => getCheckinSegment(m)?.checkinId === event.checkinId)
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
    notifyChange(msg)
  }

  /** 签到结束 → 消息卡片写回服务端终态快照（优先按 messageId，缺失按 checkinId 兜底） */
  const patchCheckinClosedSnapshot = (event: any) => {
    const msg =
      messages.value.find((m) => m.id === event.messageId) ??
      messages.value.find((m) => getCheckinSegment(m)?.checkinId === event.checkinId)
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
    notifyChange(msg)
  }

  return { routeCheckinEvent }
}
