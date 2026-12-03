import { UserEnum } from '@/enums/userEnum'
import { MessageSegmentType } from '@/enums/messageEnum'
import AnnouncementBanner from '@/views/chat/features/announcement/AnnouncementBanner.vue'
import AnnouncementButton from '@/views/chat/features/announcement/AnnouncementButton.vue'
import AnnouncementSegmentView from '@/views/chat/features/announcement/AnnouncementSegmentView.vue'
import { patchAnnouncementMessages } from '@/views/chat/features/announcement/announcementMessages'
import type { AnnouncementWsEvent } from '@/views/chat/features/announcement/announcementStore'
import { useAnnouncementStore } from '@/views/chat/features/announcement/announcementStore'
import type { SessionFeature } from '@/views/chat/features/types'

/** 群公告：横幅、头部入口、WS 事件补丁 */
export const announcementFeature: SessionFeature = {
  id: 'announcement',
  order: 90,
  when: (ctx) => ctx.user?.type === UserEnum.GROUP && ctx.mode === 'main',
  actions: () => [
    {
      id: 'announcement-banner',
      placement: 'banner',
      component: AnnouncementBanner,
    },
    {
      id: 'announcement-list',
      placement: 'header',
      component: AnnouncementButton,
    },
  ],
  onEvent: (event, ctx) => {
    const announcementEvent = event as AnnouncementWsEvent
    useAnnouncementStore().handleEvent(announcementEvent)
    // 消息卡片置灰：列表/详情由 store 处理，卡片补丁跟随面板消息列表
    patchAnnouncementMessages(ctx.messageListRef.value?.messages ?? [], announcementEvent)
  },
  segmentViews: [{ type: MessageSegmentType.ANNOUNCEMENT, component: AnnouncementSegmentView }],
}
