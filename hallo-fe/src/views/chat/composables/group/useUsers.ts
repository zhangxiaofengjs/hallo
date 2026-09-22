import { GroupRoleEnum, UserStatusEnum } from '@/enums/userEnum'
import groupService from '@/services/groupService'
import type { User } from '@/types/user'
import { computed, ref } from 'vue'

interface UseGroupUsersOptions {
  groupUid: () => string | undefined
  showError: (error: any) => void
}

/**
 * 群成员数据层：成员列表、在线统计、上下线事件。
 * 群管理弹窗（信息/成员/添加成员）的 UI 状态与动作在 GroupManageCenter 组件内自持。
 */
export function useUsers(options: UseGroupUsersOptions) {
  const { groupUid, showError } = options

  const groupUsers = ref<User[]>([])
  const userOnlineCount = ref(0)
  const userTotalCount = ref(0)
  // 群成员 UID 集合，用于判断事件是否属于当前群
  const groupMemberUids = ref<Set<string>>(new Set())
  // 群成员加载请求序号：快速切换群聊时丢弃过期的异步响应，避免上一个群的成员覆盖当前群
  let loadUsersSeq = 0

  /**
   * 根据用户列表更新在线/总数统计，同时同步 groupMemberUids
   * @param users
   */
  function updateUserStatus(users: User[]) {
    userOnlineCount.value = users.filter((m) => m.status === UserStatusEnum.ONLINE).length
    userTotalCount.value = users.length
    groupMemberUids.value = new Set(users.map((u) => u.uid))
  }

  /**
   * 加载群成员在线状态统计
   * @returns
   */
  async function loadUserStatus() {
    const uid = groupUid()
    if (!uid) return
    const seq = ++loadUsersSeq
    try {
      const users = await groupService.getGroupUsers(uid)
      if (seq !== loadUsersSeq) return // 过期响应（已切换群聊），丢弃
      updateUserStatus(users)
      // 同步填充群成员列表（供 @ 选择器与消息中 @ 昵称渲染使用）
      groupUsers.value = users
    } catch (error: any) {
      if (seq !== loadUsersSeq) return
      showError(error)
    }
  }

  /**
   * 处理上下线事件，实时更新在线人数
   */
  function handleStatusEvent(userUid: string, isOnline: boolean) {
    if (!groupMemberUids.value.has(userUid)) return
    const targetStatus = isOnline ? UserStatusEnum.ONLINE : UserStatusEnum.OFFLINE
    // 防重复：如果状态已经是目标状态，跳过
    const member = groupUsers.value.find((u) => u.uid === userUid)
    if (member && member.status === targetStatus) return
    // 更新计数
    userOnlineCount.value += isOnline ? 1 : -1
    if (userOnlineCount.value < 0) userOnlineCount.value = 0
    // 同步更新 groupUsers 中的状态
    if (member) {
      member.status = targetStatus
    }
    // 同步侧栏联系人列表（群成员面板与好友列表在线状态一致）
    window.dispatchEvent(
      new CustomEvent('user-status-changed', { detail: { userUid, isOnline } })
    )
  }

  // 群成员 uid → 昵称 映射（渲染 @ 时把 uid 解析回昵称）
  const memberNameMap = computed<Record<string, string>>(() =>
    Object.fromEntries(groupUsers.value.map((u) => [u.uid, u.nickname || u.uid]))
  )
  // 群成员 uid → 角色 映射（渲染群主/管理员徽标）
  const memberRoleMap = computed<Record<string, GroupRoleEnum>>(() =>
    Object.fromEntries(
      groupUsers.value.filter((u) => u.groupRole !== undefined).map((u) => [u.uid, u.groupRole!])
    )
  )

  return {
    groupUsers,
    userOnlineCount,
    userTotalCount,
    loadUserStatus,
    handleStatusEvent,
    memberNameMap,
    memberRoleMap,
  }
}
