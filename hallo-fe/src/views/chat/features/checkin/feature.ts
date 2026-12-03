import { UserEnum } from '@/enums/userEnum'
import { MessageSegmentType } from '@/enums/messageEnum'
import CheckinBanner from '@/views/chat/features/checkin/CheckinBanner.vue'
import CheckinCreateButton from '@/views/chat/features/checkin/CheckinCreateButton.vue'
import CheckinSegmentView from '@/views/chat/features/checkin/CheckinSegmentView.vue'
import { patchCheckinMessages } from '@/views/chat/features/checkin/checkinMessages'
import { openCheckinHistoryDialog } from '@/views/chat/features/checkin/checkinDialogs'
import type { CheckinWsEvent } from '@/views/chat/features/checkin/checkinStore'
import { useCheckinStore } from '@/views/chat/features/checkin/checkinStore'
import type { SessionFeature } from '@/views/chat/features/types'

/** 群签到：横幅、⋮ 菜单入口、输入区按钮、WS 事件补丁 */
export const checkinFeature: SessionFeature = {
  id: 'checkin',
  order: 100,
  when: (ctx) => ctx.user?.type === UserEnum.GROUP && ctx.mode === 'main',
  actions: () => [
    {
      id: 'checkin-banner',
      placement: 'banner',
      component: CheckinBanner,
    },
    {
      id: 'checkin-history',
      placement: 'menu',
      icon: 'mdi-clipboard-text-clock-outline',
      title: '群签到记录',
      run: () => openCheckinHistoryDialog(),
    },
    {
      id: 'checkin-create',
      placement: 'input',
      order: 100,
      component: CheckinCreateButton,
    },
  ],
  onEvent: (event, ctx) => {
    const checkinEvent = event as CheckinWsEvent
    useCheckinStore().handleEvent(checkinEvent)
    // 消息卡片补丁：横幅/弹窗由 store 处理，卡片跟随面板消息列表
    const user = ctx.user
    if (user?.type !== UserEnum.GROUP || !user.uid) return
    patchCheckinMessages(ctx.messageListRef.value?.messages ?? [], checkinEvent, user.uid)
  },
  segmentViews: [{ type: MessageSegmentType.CHECKIN, component: CheckinSegmentView }],
}
