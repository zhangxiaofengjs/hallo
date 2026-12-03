import { announcementFeature } from '@/views/chat/features/announcement/feature'
import { checkinFeature } from '@/views/chat/features/checkin/feature'
import { groupSettingsFeature } from '@/views/chat/features/group-settings/feature'
import { scheduledTaskFeature } from '@/views/chat/features/scheduled-task/feature'
import { screenShareFeature } from '@/views/chat/features/screen-share/feature'
import { threadFollowFeature } from '@/views/chat/features/thread-follow/feature'
import type { MessageSegmentView, SessionFeature } from '@/views/chat/features/types'
import { voiceCallFeature } from '@/views/chat/features/voice-call/feature'

/** 会话区特性注册表：新增功能在此加一行 */
export const conversationFeatures: SessionFeature[] = [
  groupSettingsFeature,
  voiceCallFeature,
  screenShareFeature,
  announcementFeature,
  checkinFeature,
  scheduledTaskFeature,
  threadFollowFeature,
]

/** 特性注册的消息段视图：与特性一起声明，供消息渲染层合并进段视图表 */
export const messageSegmentViews: MessageSegmentView[] = conversationFeatures.flatMap(
  (feature) => feature.segmentViews ?? []
)
