import { UserEnum } from '@/enums/userEnum'
import GroupSettingsButton from '@/views/chat/features/group-settings/GroupSettingsButton.vue'
import { closeGroupSettingsDialog } from '@/views/chat/features/group-settings/groupSettingsDialogs'
import type { SessionFeature } from '@/views/chat/features/types'

/** 群设置：头部入口 + 信息/成员弹窗（数据经会话上下文传入） */
export const groupSettingsFeature: SessionFeature = {
  id: 'group-settings',
  order: 10,
  when: (ctx) => ctx.user?.type === UserEnum.GROUP && ctx.mode === 'main',
  actions: () => [
    {
      id: 'group-settings',
      placement: 'header',
      component: GroupSettingsButton,
    },
  ],
  onDispose: () => closeGroupSettingsDialog(),
}
