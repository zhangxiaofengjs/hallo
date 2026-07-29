import type { UserEnum, UserGroupEnum, UserRoleEnum, UserStatusEnum } from '@/enums/userEnum'
import type { HttpResponse } from '.'

// 后端交互返回值定义
export interface UserResponse extends HttpResponse<User> {}
export interface UserGroupResponse extends HttpResponse<UserGroup[]> {}
export interface UserListResponse extends HttpResponse<User[]> {}
export interface UserAvatarResponse extends HttpResponse<UserAvatar> {}

// 用户类型
export interface User {
  uid: string
  token: string
  account?: string
  nickname?: string
  mail?: string
  avatar?: string
  type: UserEnum
  status?: UserStatusEnum
  unread?: number
  role?: UserRoleEnum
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
