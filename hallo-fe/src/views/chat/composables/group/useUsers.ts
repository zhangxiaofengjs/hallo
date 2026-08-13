import { ref } from 'vue'
import type { User } from '@/types/user'
import { UserGroupEnum, UserStatusEnum } from '@/enums/userEnum'
import userService from '@/services/userService'
import groupService from '@/services/groupService'

interface UseGroupUsersOptions {
  groupUid: () => string | undefined
  loginUserUid: () => string | undefined
  showError: (error: any) => void
  onSelfRemoved?: () => void
}

export function useUsers(options: UseGroupUsersOptions) {
  const { groupUid, loginUserUid, showError, onSelfRemoved } = options

  const showUsersDialog = ref(false)
  const groupUsers = ref<User[]>([])
  const showUserListDialog = ref(false)
  const allUsers = ref<User[]>([])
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
  }

  /**
   * 打开群成员一览对话框
   * @returns
   */
  async function openUsersDialog() {
    const uid = groupUid()
    if (!uid) return
    try {
      groupUsers.value = await groupService.getGroupUsers(uid)
      updateUserStatus(groupUsers.value)
      showUsersDialog.value = true
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 打开添加成员对话框（加载联系人并过滤掉已有成员）
   */
  async function showAddUserToGroupDialog() {
    try {
      const groups = await userService.getLoginUserGroups()
      const existingUids = new Set(groupUsers.value.map((m) => m.uid))
      allUsers.value = groups
        .filter((g) => g.type == UserGroupEnum.FRIEND)
        .flatMap((g) => g.users)
        .filter((u) => u.uid !== loginUserUid() && !existingUids.has(u.uid))
      showUserListDialog.value = true
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 将选中的联系人添加到当前群组
   * @param selectedUids
   * @returns
   */
  async function handleAddUsersToGroup(selectedUids: string[]) {
    const uid = groupUid()
    if (!uid) return
    try {
      await groupService.addUsersToGroup(uid, selectedUids)
      showUserListDialog.value = false
      groupUsers.value = await groupService.getGroupUsers(uid)
      updateUserStatus(groupUsers.value)
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 移除群成员
   * @param user
   * @returns
   */
  async function handleRemoveGroupUser(user: User) {
    const uid = groupUid()
    if (!uid) return
    try {
      const groupDeleted = await groupService.removeGroupUser(uid, user.uid)
      // 如果移除的是自己，或者群组被删除
      if (user.uid === loginUserUid() || groupDeleted) {
        showUsersDialog.value = false
        onSelfRemoved?.()
        return
      }
      groupUsers.value = groupUsers.value.filter((m) => m.uid !== user.uid)
      updateUserStatus(groupUsers.value)
    } catch (error: any) {
      showError(error)
    }
  }

  return {
    showUsersDialog,
    groupUsers,
    showUserListDialog,
    allUsers,
    userOnlineCount,
    userTotalCount,
    updateUserStatus,
    loadUserStatus,
    handleStatusEvent,
    openUsersDialog,
    showAddUserToGroupDialog,
    handleAddUsersToGroup,
    handleRemoveGroupUser,
  }
}
