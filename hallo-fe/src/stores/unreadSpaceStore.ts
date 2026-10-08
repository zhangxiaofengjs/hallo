import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { UserSpace } from '@/types/space'

/**
 * 各空间未读数（供 SpaceSwitcher 渲染角标）。
 *
 * 数据来源两条：登录/切空间响应里的快照（applySnapshot），以及 WS 的
 * SPACE_UNREAD 事件（set，只覆盖非当前空间）。当前空间的未读由会话列表负责，
 * 角标恒为 0。
 */
export const useUnreadSpaceStore = defineStore('unreadSpace', () => {
  const unreadBySpaceUid = ref<Map<string, number>>(new Map())

  const unreadOf = (spaceUid?: string): number => {
    if (!spaceUid) {
      return 0
    }
    return unreadBySpaceUid.value.get(spaceUid) ?? 0
  }

  /** WS SPACE_UNREAD 事件：只带 spaceUid + 绝对值，直接覆盖 */
  const set = (spaceUid: string, unread: number) => {
    if (!spaceUid) {
      return
    }
    unreadBySpaceUid.value.set(spaceUid, unread)
  }

  /**
   * 登录/切空间快照落地：逐空间写入，激活空间置 0（用户正看着它，
   * 未读由会话列表负责，角标不重复显示）。
   */
  const applySnapshot = (spaces: UserSpace[], activeSpaceUid?: string) => {
    const next = new Map<string, number>()
    for (const space of spaces) {
      next.set(space.spaceUid, space.spaceUid === activeSpaceUid ? 0 : space.unread ?? 0)
    }
    unreadBySpaceUid.value = next
  }

  /** 登录态结束时清空，避免把上一个用户的未读数带给下一个 */
  const clear = () => {
    unreadBySpaceUid.value = new Map()
  }

  return {
    unreadOf,
    set,
    applySnapshot,
    clear,
  }
})
