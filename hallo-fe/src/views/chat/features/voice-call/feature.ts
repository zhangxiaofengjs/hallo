import { UserEnum } from '@/enums/userEnum'
import type { SessionFeature } from '@/views/chat/features/types'
import VoiceCallButton from '@/views/chat/features/voice-call/VoiceCallButton.vue'

/**
 * 语音通话：输入区入口。
 *
 * 通话状态是应用级的（来电可能在任意页面、通话中可切会话），弹窗由 MainLayoutView
 * 常驻渲染，不能挪进会话面板——面板销毁会留下「麦克风还开着、界面却没了」的状态。
 */
export const voiceCallFeature: SessionFeature = {
  id: 'voice-call',
  order: 20,
  when: (ctx) => ctx.mode === 'main' && ctx.user?.type === UserEnum.USER && !ctx.user?.isBot,
  actions: () => [{ id: 'voice-call', placement: 'input', component: VoiceCallButton }],
}
