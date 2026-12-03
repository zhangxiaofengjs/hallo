import { useToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
import { UserEnum, UserGroupEnum, UserStatusEnum, type GroupRoleEnum } from '@/enums/userEnum'
import groupService from '@/services/groupService'
import userService from '@/services/userService'
import type { WsEvent } from '@/services/webSocketClient'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { useNotificationStore } from '@/stores/notificationStore'
import { useWebSocketStore } from '@/stores/websocketStore'
import type { Message } from '@/types/message'
import type { ContactUser, GroupMember, User, UserGroup } from '@/types/user'
import { isMentioningMe } from '@/utils/mentionUtil'
import { defineStore } from 'pinia'
import { computed, reactive, ref, watch } from 'vue'

/**
 * 会话列表里的关系态：未读与排序时间，不属于用户身份。
 * TODO 这边需要优化从 store 移除掉。
 */
type SessionState = Pick<
  ContactUser,
  'unread' | 'mentionUnread' | 'announcementUnread' | 'checkinUnread' | 'lastMessageTime'
>

/** 联系人分组：只存 uid，身份与会话态按 uid 组合 */
interface ContactGroup {
  type: UserGroupEnum
  uids: string[]
}

/** 群成员关系：只存 uid 列表与该群内角色，身份从 users 读取 */
interface GroupMembership {
  uids: string[]
  roles: Record<string, GroupRoleEnum>
}

export type ContactEntry = ContactUser

export interface ContactGroupView {
  type: UserGroupEnum
  users: ContactEntry[]
}

/** 联系人相关 WS 事件的载荷：字段随 eventType 变化 */
interface UsersWsEvent extends WsEvent {
  userUid?: string
  friendUid?: string
  groupUid?: string
  memberUid?: string
  memberUids?: string[]
  operatorUid?: string
  operatorNickname?: string
  groupName?: string
  name?: string
  avatar?: string
  unread?: number
  mentionUnread?: number
  announcementUnread?: number
  checkinUnread?: number
}

const assignDefined = <T extends object>(target: T, source: Partial<T>) => {
  for (const key of Object.keys(source)) {
    const value = (source as Record<string, unknown>)[key]
    if (value !== undefined) (target as Record<string, unknown>)[key] = value
  }
}

const identityOf = (user: User): User => ({
  id: user.id,
  uid: user.uid,
  type: user.type,
  nickname: user.nickname,
  avatar: user.avatar,
  status: user.status,
  isBot: user.isBot,
  personalSignature: user.personalSignature,
  personalStatus: user.personalStatus,
  mail: user.mail,
  account: user.account,
  role: user.role,
  nicknameInitial: user.nicknameInitial,
  nicknameKey: user.nicknameKey,
})

/**
 * 用户名录：前端所有用户/群的身份与联系人关系的唯一来源。
 *
 * - `users` 只存身份字段；未读、群内角色、排序时间分别放在 `sessions` / `groupMembers`，
 *   避免同一个人在不同群或不同空间的数据互相覆盖。
 * - 联系人拉取与相关 WS 事件都在这里处理，组件只渲染派生数据。
 * - 仅内存：切换空间、登出时整份清空，刷新后由联系人接口重新填充。
 */
export const useUsersStore = defineStore('users', () => {
  const toast = useToast()
  const loginUserStore = useLoginUserStore()
  const notificationStore = useNotificationStore()
  const websocketStore = useWebSocketStore()

  const users = reactive<Record<string, User>>({})
  const sessions = reactive<Record<string, SessionState>>({})
  const groups = ref<ContactGroup[]>([])
  const groupMembers = reactive<Record<string, GroupMembership>>({})
  /** 首次进入/切换空间的联系人加载中（视图据此收尾骨架屏；WS 触发的后台刷新不算） */
  const loading = ref(false)

  let refreshContactsSeq = 0
  const memberSeqs: Record<string, number> = {}

  const getUser = (uid?: string): User | undefined => (uid ? users[uid] : undefined)

  /** 写入身份字段：已有条目按字段合并，不覆盖未提供的值 */
  const upsertUser = (user: User) => {
    const identity = identityOf(user)
    const existing = users[user.uid]
    if (existing) assignDefined(existing, identity)
    else users[user.uid] = identity
  }

  /** 只更新已存在的用户：陌生 uid 的在线/资料事件不凭空造半个条目 */
  const patchUser = (uid: string | undefined, partial: Partial<User>) => {
    if (!uid || !users[uid]) return
    assignDefined(users[uid], partial)
  }

  const patchSession = (uid: string | undefined, partial: Partial<SessionState>) => {
    if (!uid || !sessions[uid]) return
    assignDefined(sessions[uid], partial)
  }

  const clearUnread = (uid?: string) => {
    if (!uid || !sessions[uid]) return
    if (users[uid]?.type === UserEnum.GROUP) {
      assignDefined(sessions[uid], {
        unread: 0,
        mentionUnread: 0,
        announcementUnread: 0,
        checkinUnread: 0,
      })
    } else {
      sessions[uid].unread = 0
    }
  }

  const replaceContacts = (list: UserGroup[]) => {
    for (const key of Object.keys(sessions)) delete sessions[key]
    for (const group of list) {
      for (const user of group.users) {
        upsertUser(user)
        sessions[user.uid] = {
          unread: user.unread,
          mentionUnread: user.mentionUnread,
          announcementUnread: user.announcementUnread,
          checkinUnread: user.checkinUnread,
          lastMessageTime: user.lastMessageTime,
        }
      }
    }
    groups.value = list.map((group) => ({
      type: group.type,
      uids: group.users.map((user) => user.uid),
    }))

    // 导航守卫与个人档案依赖这两份集合，随联系人一起刷新
    loginUserStore.setSessionUids(list.flatMap((group) => group.users.map((user) => user.uid)))
    const friendGroup = list.find((group) => group.type === UserGroupEnum.FRIEND)
    loginUserStore.setFriendUids(friendGroup?.users.map((user) => user.uid) ?? [])
  }

  /**
   * 拉取联系人：switchSpace 为 true 时标记 loading（首次进入/切空间），
   * 结论只由最后一次请求写入，旧响应（含旧请求的失败）直接丢弃。
   */
  const fetchContacts = async (switchSpace = false) => {
    if (switchSpace) loading.value = true
    const seq = ++refreshContactsSeq
    try {
      const list = await userService.getContacts()
      if (seq !== refreshContactsSeq) return
      replaceContacts(list)
    } catch (error) {
      if (seq !== refreshContactsSeq) return
      toast.error((error as Error)?.message || '加载联系人失败')
      // 切空间失败：旧空间联系人与旧登录态不能留在新空间
      if (switchSpace) clear()
    } finally {
      if (seq === refreshContactsSeq) loading.value = false
    }
  }

  /** 数据已变（加/删好友、WS 事件）：强制重拉，不参与骨架屏节奏 */
  const refreshContacts = () => fetchContacts()

  const loadGroupMembers = async (groupUid?: string) => {
    if (!groupUid) return
    const seq = (memberSeqs[groupUid] ?? 0) + 1
    memberSeqs[groupUid] = seq
    try {
      const list = await groupService.getGroupUsers(groupUid)
      if (memberSeqs[groupUid] !== seq) return
      for (const user of list) upsertUser(user)
      const roles: Record<string, GroupRoleEnum> = {}
      for (const user of list) {
        if (user.groupRole !== undefined) roles[user.uid] = user.groupRole
      }
      groupMembers[groupUid] = { uids: list.map((user) => user.uid), roles }
    } catch (error) {
      if (memberSeqs[groupUid] === seq) {
        toast.error((error as Error)?.message || '群成员加载失败')
      }
    }
  }

  /** 未加载过的群才拉取；已缓存的成员由角色/成员变更事件触发刷新 */
  const ensureGroupMembers = (groupUid?: string) => {
    if (!groupUid || groupMembers[groupUid]) return
    void loadGroupMembers(groupUid)
  }

  const membersOf = (groupUid?: string): GroupMember[] => {
    const membership = groupUid ? groupMembers[groupUid] : undefined
    if (!membership) return []
    return membership.uids.flatMap((uid) => {
      const user = users[uid]
      return user ? [{ ...user, groupRole: membership.roles[uid] }] : []
    })
  }

  /** 联系人列表：身份 + 会话态，按最近消息时间倒序 */
  const contactGroups = computed<ContactGroupView[]>(() =>
    groups.value.map((group) => ({
      type: group.type,
      users: group.uids
        .flatMap((uid) => {
          const user = users[uid]
          if (!user) return []
          return [{ ...user, ...(sessions[uid] ?? {}) }]
        })
        .sort((a, b) => (b.lastMessageTime ?? 0) - (a.lastMessageTime ?? 0)),
    }))
  )

  const contactUsers = computed(() => contactGroups.value.flatMap((group) => group.users))

  const clear = () => {
    for (const key of Object.keys(users)) delete users[key]
    for (const key of Object.keys(sessions)) delete sessions[key]
    for (const key of Object.keys(groupMembers)) delete groupMembers[key]
    for (const key of Object.keys(memberSeqs)) delete memberSeqs[key]
    groups.value = []
  }

  // ============ WS：消息与事件的领域更新集中在此 ============

  const handleMessage = (message: Message) => {
    const loginUid = loginUserStore.user?.uid
    const isSelfSent = message.from.uid === loginUid
    // 撤回不增加未读；撤回他人消息后重新取后端未读数回退原贡献
    if (message.status === MessageStatus.RECALLED) {
      if (!isSelfSent) void refreshContacts()
      return
    }
    // 消息列回复（非广播）不进主会话流：未读数/排序不随之变化
    if (message.threadId != null && !message.broadcast) return

    const viewingUid = websocketStore.currentViewingUid
    if (message.to.type === UserEnum.USER) {
      const contactUid = isSelfSent ? message.to.uid : message.from.uid
      const session = sessions[contactUid]
      if (!session) return
      if (!isSelfSent && contactUid !== viewingUid) {
        session.unread = (session.unread ?? 0) + 1
      }
      session.lastMessageTime = message.timestamp
      return
    }

    if (message.to.type === UserEnum.GROUP) {
      const session = sessions[message.to.uid]
      if (!session) return
      if (!isSelfSent && message.to.uid !== viewingUid) {
        const isAnnouncement = message.content?.some(
          (segment) => segment.type === MessageSegmentType.ANNOUNCEMENT
        )
        const isNotice = message.content?.some(
          (segment) => segment.type === MessageSegmentType.NOTICE
        )
        if (!isAnnouncement && !isNotice) session.unread = (session.unread ?? 0) + 1
        if (isMentioningMe(message.content, loginUid)) {
          session.mentionUnread = (session.mentionUnread ?? 0) + 1
        }
      }
      session.lastMessageTime = message.timestamp
    }
  }

  const reloadGroupIfLoaded = (groupUid?: string) => {
    if (groupUid && groupMembers[groupUid]) void loadGroupMembers(groupUid)
  }

  const handleEvent = (event: UsersWsEvent) => {
    const loginUid = loginUserStore.user?.uid
    const viewingUid = websocketStore.currentViewingUid

    switch (event.eventType) {
      case UserEventTypeEnum.FRIEND_ADDED:
      case UserEventTypeEnum.FRIEND_REMOVED:
        void refreshContacts()
        return

      case UserEventTypeEnum.GROUP_MEMBER_ADDED: {
        const memberUids = Array.isArray(event.memberUids) ? event.memberUids : []
        if (loginUid && memberUids.includes(loginUid) && event.operatorUid !== loginUid) {
          notificationStore.add({
            type: 'group-added',
            icon: 'mdi-account-multiple-plus-outline',
            content: `${event.operatorNickname || '有人'} 将你加入了「${event.groupName || '群聊'}」`,
          })
        }
        void refreshContacts()
        reloadGroupIfLoaded(event.groupUid)
        return
      }

      case UserEventTypeEnum.GROUP_MEMBER_REMOVED: {
        if (loginUid && event.memberUid === loginUid && event.operatorUid !== loginUid) {
          notificationStore.add({
            type: 'group-removed',
            icon: 'mdi-account-remove-outline',
            content: `你已被移出群组「${event.groupName || '群聊'}」`,
          })
        }
        void refreshContacts()
        reloadGroupIfLoaded(event.groupUid)
        return
      }

      case UserEventTypeEnum.USER_ONLINE:
      case UserEventTypeEnum.USER_OFFLINE:
        patchUser(event.userUid, {
          status:
            event.eventType === UserEventTypeEnum.USER_ONLINE
              ? UserStatusEnum.ONLINE
              : UserStatusEnum.OFFLINE,
        })
        return

      case UserEventTypeEnum.USER_AVATAR_UPDATED:
        if (typeof event.avatar === 'string') patchUser(event.userUid, { avatar: event.avatar })
        return

      case UserEventTypeEnum.GROUP_UPDATED:
        if (typeof event.name === 'string') patchUser(event.groupUid, { nickname: event.name })
        if (typeof event.avatar === 'string') patchUser(event.groupUid, { avatar: event.avatar })
        return

      case UserEventTypeEnum.ANNOUNCEMENT_CREATED:
      case UserEventTypeEnum.ANNOUNCEMENT_UPDATED:
      case UserEventTypeEnum.ANNOUNCEMENT_DELETED: {
        if (!event.groupUid || !sessions[event.groupUid]) return
        if (event.groupUid === viewingUid) {
          patchSession(event.groupUid, { unread: 0, announcementUnread: 0 })
        } else {
          patchSession(event.groupUid, {
            unread: event.unread,
            announcementUnread: event.announcementUnread,
          })
        }
        return
      }

      case UserEventTypeEnum.CHECKIN_CREATED: {
        if (!event.groupUid || !sessions[event.groupUid]) return
        patchSession(event.groupUid, {
          checkinUnread: event.groupUid === viewingUid ? 0 : event.checkinUnread,
        })
        return
      }

      case UserEventTypeEnum.GROUP_USER_CHANGED:
      case UserEventTypeEnum.GROUP_ROLE_CHANGED:
        if (event.groupUid) reloadGroupIfLoaded(event.groupUid)
        else for (const groupUid of Object.keys(groupMembers)) void loadGroupMembers(groupUid)
        return
    }
  }

  websocketStore.subscribe((type, data) => {
    if (!data) return
    if (type === 'message') handleMessage(data as Message)
    else if (type === 'event') handleEvent(data as UsersWsEvent)
  })

  // 空间是联系人数据的边界：首次进入/切空间由 store 自己加载，调用方无需先刷新。
  // 切空间时旧列表先留在屏上，由列表视图的骨架屏节奏决定何时清空。
  watch(
    () => loginUserStore.activeSpaceUid,
    (spaceUid, previous) => {
      if (!spaceUid) {
        refreshContactsSeq++
        loading.value = false
        clear()
        return
      }
      if (spaceUid === previous) return
      void fetchContacts(true)
    },
    { immediate: true }
  )

  return {
    users,
    contactGroups,
    contactUsers,
    loading,
    getUser,
    patchUser,
    patchSession,
    clearUnread,
    refreshContacts, // 刷新联系人一览
    loadGroupMembers,
    ensureGroupMembers,
    membersOf,
    clear,
  }
})
