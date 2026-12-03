import { UserEnum } from '@/enums/userEnum'
import ScreenShareButton from '@/views/chat/features/screen-share/ScreenShareButton.vue'
import type { SessionFeature } from '@/views/chat/features/types'

/**
 * 屏幕共享：输入区入口。
 *
 * 共享状态是应用级的（观看窗/分享小窗可在共享中跨会话存在），弹窗由 MainLayoutView
 * 常驻渲染，不能挪进会话面板。
 */
export const screenShareFeature: SessionFeature = {
  id: 'screen-share',
  order: 30,
  when: (ctx) => ctx.mode === 'main' && ctx.user?.type === UserEnum.USER && !ctx.user?.isBot,
  actions: () => [{ id: 'screen-share', placement: 'input', component: ScreenShareButton }],
}
