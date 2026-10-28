import { MessageSegmentType } from '@/enums/messageEnum'
import type { CheckinSegment, Message } from '@/types/message'
import { formatDate } from '@/utils/dateUtil'

/** 应用内跳转协议前缀：hallo://checkin/{id}（催办消息里的「去签到」链接） */
export const CHECKIN_LINK_PREFIX = 'hallo://checkin/'

/** 提取消息中的群签到卡片消息片段（无则 null） */
export function getCheckinSegment(message: Message): CheckinSegment | null {
  const seg = (message.content ?? []).find(
    (s): s is CheckinSegment => s.type === MessageSegmentType.CHECKIN
  )
  return seg ?? null
}

/**
 * 截止时间展示文案：当天 → "今天 18:00"，跨天 → "yyyy-MM-dd HH:mm"；
 * 无截止（空/非法）返回空串，调用方据此隐藏截止时间行
 */
export function formatDeadlineText(deadline: number | null | undefined): string {
  if (!deadline) return ''
  const date = new Date(deadline)
  if (Number.isNaN(date.getTime())) return ''
  const today = new Date()
  const sameDay =
    date.getFullYear() === today.getFullYear() &&
    date.getMonth() === today.getMonth() &&
    date.getDate() === today.getDate()
  return sameDay ? `今天 ${formatDate(date, 'HH:mm')}` : formatDate(date, 'yyyy-MM-dd HH:mm')
}
