import type { UserSpace } from '@/types/space'
import type { User } from '@/types/user'
import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useLoginUserStore = defineStore('login-user', () => {
  const KEY_LOGIN_USER = 'login-user'
  const KEY_LOGIN_TOKEN = 'login-token'
  const KEY_ACTIVE_SPACE = 'login-active-space'
  const KEY_SESSION_UIDS_PREFIX = 'session-uids:'

  // 状态
  const user = ref<User>()
  const loginToken = ref<string>()
  // 当前激活空间的 uid：请求头 X-Space-Uid 与 WS 握手都取它（token 只承载身份）
  const activeSpaceUid = ref<string>()
  // 当前所有有效会话 uid 集合（好友 + 群组，用于导航守卫校验）
  // null = 当前空间尚未加载；localStorage 有缓存则刷新后立即可用，消除闪白
  const sessionUids = ref<Set<string> | null>(null)
  /** 主动退出到登录页的过渡期：期间忽略后台请求取消产生的错误提示 */
  const isLoggingOut = ref(false)
  // 好友 uid 集合（仅好友，不含群组），用于个人档案判断群成员是否已是好友
  const friendUids = ref<Set<string>>(new Set())
  // 从联系人列表点击进入聊天时缓存的 User 对象，ChatView 优先使用以避免多余的 getUser API 调用
  const currentChatUser = ref<User | null>(null)

  // 会话列表按空间分键存储：各空间的好友/群组互不相同，串在一起会让路由守卫误判
  const sessionUidsKey = (spaceUid?: string) =>
    spaceUid ? `${KEY_SESSION_UIDS_PREFIX}${spaceUid}` : null

  const persistSessionUids = () => {
    const key = sessionUidsKey(activeSpaceUid.value)
    if (key && sessionUids.value) {
      localStorage.setItem(key, JSON.stringify([...sessionUids.value]))
    }
  }

  const setLoginToken = (token: string) => {
    isLoggingOut.value = false
    loginToken.value = token
    localStorage.setItem(KEY_LOGIN_TOKEN, token)
  }

  // 操作方法
  const setUser = (u: User) => {
    user.value = u
    localStorage.setItem(KEY_LOGIN_USER, JSON.stringify(u))
  }

  /**
   * 落地空间列表，并据此确定激活空间。优先级：显式指定的空间 → 仍在列表里的当前空间 → 列表第一个。
   * 逐级兜底是因为没有激活空间就发不出带 X-Space-Uid 的请求，界面会整体不可用：
   * - 显式指定（如切空间）的空间必须生效；
   * - 登录/刷新时不传显式空间，则优先沿用 localStorage 记住的上次空间，无记忆才落到列表第一个；
   * - 指定空间不存在于列表（被移出）时回落到列表第一个，不能激活一个无权访问的空间。
   *
   * 调用约定：必须在 setUser 之后**同步**调用。setUser 会触发 App.vue 的 watch 按路由同步 WS，
   * 而 watch 默认在微任务里才执行，同步调用可保证主应用建连时 activeSpaceUid 已经就绪。
   */
  const applySpaces = (spaces: UserSpace[], targetSpaceUid?: string) => {
    if (user.value) {
      user.value.spaces = spaces
      localStorage.setItem(KEY_LOGIN_USER, JSON.stringify(user.value))
    }
    const current = activeSpaceUid.value
    const kept = current && spaces.some((space) => space.spaceUid === current) ? current : undefined
    const explicit =
      targetSpaceUid && spaces.some((space) => space.spaceUid === targetSpaceUid)
        ? targetSpaceUid
        : undefined
    setActiveSpaceUid(explicit ?? kept ?? spaces[0]?.spaceUid)
  }

  const readSessionUids = (spaceUid?: string): Set<string> | null => {
    const key = sessionUidsKey(spaceUid)
    const saved = key ? localStorage.getItem(key) : null
    if (!saved) {
      return null
    }
    try {
      return new Set(JSON.parse(saved))
    } catch (error) {
      console.error('Failed to restore session uids from localStorage:', error)
      return null
    }
  }

  /**
   * 切换当前空间。会话列表与好友关系都按空间隔离，因此换空间必须一并换成新空间的数据，
   * 否则导航守卫会拿上一个空间的会话名单去校验新空间的路由，联系人关系也会串空间。
   */
  const setActiveSpaceUid = (spaceUid?: string) => {
    if (activeSpaceUid.value === spaceUid) {
      return
    }
    activeSpaceUid.value = spaceUid
    if (spaceUid) {
      localStorage.setItem(KEY_ACTIVE_SPACE, spaceUid)
    } else {
      localStorage.removeItem(KEY_ACTIVE_SPACE)
    }
    sessionUids.value = readSessionUids(spaceUid)
    friendUids.value = new Set()
  }

  const clearUser = () => {
    user.value = undefined
    // 登出时清除会话列表
    sessionUids.value = null
    const key = sessionUidsKey(activeSpaceUid.value)
    if (key) {
      localStorage.removeItem(key)
    }
  }

  // 完整登出：清除用户、token 及所有持久化登录态
  const logout = () => {
    // 先清 Token，后续受保护请求会在请求拦截器直接取消。
    isLoggingOut.value = true
    loginToken.value = undefined
    user.value = undefined
    sessionUids.value = null
    friendUids.value = new Set()
    activeSpaceUid.value = undefined
    localStorage.removeItem(KEY_LOGIN_USER)
    localStorage.removeItem(KEY_LOGIN_TOKEN)
    localStorage.removeItem(KEY_ACTIVE_SPACE)
    Object.keys(localStorage)
      .filter((key) => key.startsWith(KEY_SESSION_UIDS_PREFIX))
      .forEach((key) => localStorage.removeItem(key))
  }

  const finishLogout = () => {
    isLoggingOut.value = false
  }

  const setCurrentChatUser = (u: User | null) => {
    currentChatUser.value = u
  }

  /**
   * 就地更新某个空间的基本信息（名称/图标/描述）：空间设置保存后与 SPACE_UPDATED 事件共用。
   *
   * <p>
   * 刻意不走 {@link applySpaces}：那会重算并重置 sessionUids/friendUids，
   * 用户正停在会话里时会被路由守卫弹回首页。
   */
  const updateSpace = (
    spaceUid: string,
    patch: Partial<Pick<UserSpace, 'name' | 'avatar' | 'description'>>
  ) => {
    const spaces = user.value?.spaces
    const target = spaces?.find((space) => space.spaceUid === spaceUid)
    if (!spaces || !target) return
    Object.assign(target, patch)
    localStorage.setItem(KEY_LOGIN_USER, JSON.stringify(user.value))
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

    // 先恢复当前空间，再按该空间取会话列表：分键存放，顺序反了会读到别的空间的名单
    const savedSpaceUid = localStorage.getItem(KEY_ACTIVE_SPACE) || undefined
    activeSpaceUid.value = savedSpaceUid
    sessionUids.value = readSessionUids(savedSpaceUid)
  }

  // 初始化时恢复用户信息
  restoreUser()

  return {
    // 状态
    user,
    loginToken,
    activeSpaceUid,
    sessionUids,
    isLoggingOut,
    friendUids,
    currentChatUser,
    // 方法
    setUser,
    setLoginToken,
    applySpaces,
    logout,
    finishLogout,
    setSessionUids,
    setFriendUids,
    setCurrentChatUser,
    updateSpace,
  }
})
