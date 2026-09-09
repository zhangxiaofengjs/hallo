import type { GroupRoleEnum, UserEnum, UserGroupEnum, UserRoleEnum, UserStatusEnum } from '@/enums/userEnum'
import type { HttpResponse } from '.'

// 后端交互返回值定义
export interface UserResponse extends HttpResponse<User> {}
export interface UserGroupResponse extends HttpResponse<UserGroup[]> {}
export interface UserListResponse extends HttpResponse<User[]> {}
export interface UserAvatarResponse extends HttpResponse<UserAvatar> {}

// 用户类型
export interface User {
  id: number
  uid: string
  token: string
  account?: string
  nickname?: string
  mail?: string
  avatar?: string
  type: UserEnum
  status?: UserStatusEnum
  unread?: number
  /** 未读消息中 @了本人（含 @所有人）的条数，群聊列表红字提醒用 */
  mentionUnread?: number
  /** 未读消息中 群公告的条数，群聊列表红字提醒用 */
  announcementUnread?: number
  role?: UserRoleEnum
  isBot?: boolean
  /** 群内角色（群聊成员列表返回） */
  groupRole?: GroupRoleEnum
  personalSignature?: string
  personalStatus?: string
  nicknameInitial?: string
  nicknameKey?: string
  lastMessageTime?: number
}

export interface UserForm {
  uid: string
  account: string
  nickname: string
  mail: string
  role: UserRoleEnum
}

// 联系人列表组
export interface UserGroup {
  type: UserGroupEnum
  users: User[]
}

export interface UserAvatar {
  url: string
}
