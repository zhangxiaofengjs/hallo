import ThreadFollowButton from '@/views/chat/features/thread-follow/ThreadFollowButton.vue'
import type { SessionFeature } from '@/views/chat/features/types'

/** 消息列关注：头部关注/已关注按钮，状态经会话上下文的 thread 能力读取 */
export const threadFollowFeature: SessionFeature = {
  id: 'thread-follow',
  order: 10,
  when: (ctx) => ctx.mode === 'thread',
  actions: () => [
    {
      id: 'thread-follow',
      placement: 'header',
      component: ThreadFollowButton,
    },
  ],
}
