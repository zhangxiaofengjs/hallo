import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { User } from '@/types/user'

/**
 * 「个人档案」弹窗的共享状态。
 *
 * 消息头像、通讯录头像等深层组件点击后统一从这里打开，弹窗本体挂在
 * MainLayoutView，避免沿组件树层层传递事件。自己/别人统一由 open(user, source)
 * 记录用户；是否自己由 MainLayoutView 通过 cardUser.uid 与当前登录用户对比得出。
 */

/** 头像点击来源：联系人列表 / 私聊 / 群聊 */
export type CardSource = 'contact' | 'dm' | 'group'

export const useUserCardStore = defineStore('user-card', () => {
  // 当前名片对应的用户（自己或别人）
  const cardUser = ref<User | null>(null)
  const cardVisible = ref(false)
  // 来源：群聊里的他人可显示「发消息 / 添加联系人」按钮
  const cardSource = ref<CardSource>('dm')

  /** 点击用户头像后记录用户与来源 */
  function open(user: User, source: CardSource = 'dm') {
    cardUser.value = user
    cardSource.value = source
    cardVisible.value = true
  }

  return { cardUser, cardVisible, cardSource, open }
})
