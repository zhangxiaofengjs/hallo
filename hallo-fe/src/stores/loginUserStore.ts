import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { User } from '@/types/user'

export const useLoginUserStore = defineStore('login-user', () => {
  const KEY_LOGIN_USER = 'login-user'
  const KEY_LOGIN_TOKEN = 'login-token'
  const KEY_SESSION_UIDS = 'session-uids'

  // 状态
  const user = ref<User>()
  const loginToken = ref<string>()
  // 当前所有有效会话 uid 集合（好友 + 群组，用于导航守卫校验）
  // null = 首次登录尚未加载；localStorage 有缓存则刷新后立即可用，消除闪白
  const sessionUids = ref<Set<string> | null>(null)
  // 好友 uid 集合（仅好友，不含群组），用于个人档案判断群成员是否已是好友
  const friendUids = ref<Set<string>>(new Set())
  // 从联系人列表点击进入聊天时缓存的 User 对象，ChatView 优先使用以避免多余的 getUser API 调用
  const currentChatUser = ref<User | null>(null)

  const persistSessionUids = () => {
    if (sessionUids.value) {
      localStorage.setItem(KEY_SESSION_UIDS, JSON.stringify([...sessionUids.value]))
    }
  }

  const setLoginToken = (token: string) => {
    loginToken.value = token
    localStorage.setItem(KEY_LOGIN_TOKEN, token)
  }

  // 操作方法
  const setUser = (u: User) => {
    user.value = u
    localStorage.setItem(KEY_LOGIN_USER, JSON.stringify(u))
  }

  const clearUser = () => {
    user.value = undefined
    // 登出时清除会话列表
    sessionUids.value = null
    localStorage.removeItem(KEY_SESSION_UIDS)
  }

  // 完整登出：清除用户、token 及所有持久化登录态
  const logout = () => {
    user.value = undefined
    loginToken.value = undefined
    sessionUids.value = null
    localStorage.removeItem(KEY_LOGIN_USER)
    localStorage.removeItem(KEY_LOGIN_TOKEN)
    localStorage.removeItem(KEY_SESSION_UIDS)
  }

  const setCurrentChatUser = (u: User | null) => {
    currentChatUser.value = u
  }

  const setSessionUids = (uids: string[]) => {
    sessionUids.value = new Set(uids)
    persistSessionUids()
  }

  const setFriendUids = (uids: string[]) => {
    friendUids.value = new Set(uids)
  }

  // 从本地存储恢复用户信息和会话列表
  const restoreUser = () => {
    loginToken.value = localStorage.getItem(KEY_LOGIN_TOKEN) || ''

    const savedUser = localStorage.getItem(KEY_LOGIN_USER)
    if (savedUser) {
      try {
        user.value = JSON.parse(savedUser)
      } catch (error) {
        console.error('Failed to restore user from localStorage:', error)
        clearUser()
      }
    }

    // 恢复会话 uid 列表（有缓存则立即可用，无缓存保持 null 等 loadContacts 填充）
    const savedSessionUids = localStorage.getItem(KEY_SESSION_UIDS)
    if (savedSessionUids) {
      try {
        sessionUids.value = new Set(JSON.parse(savedSessionUids))
      } catch (error) {
        console.error('Failed to restore session uids from localStorage:', error)
      }
    }
  }

  // 初始化时恢复用户信息
  restoreUser()

  return {
    // 状态
    user,
    loginToken,
    sessionUids,
    friendUids,
    currentChatUser,
    // 方法
    setUser,
    setLoginToken,
    clearUser,
    logout,
    restoreUser,
    setSessionUids,
    setFriendUids,
    setCurrentChatUser,
  }
})
