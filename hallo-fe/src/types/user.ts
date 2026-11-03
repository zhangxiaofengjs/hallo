import type { GroupRoleEnum, UserEnum, UserGroupEnum, UserRoleEnum, UserStatusEnum } from '@/enums/userEnum'
import type { UserSpace } from './space'
import type { HttpResponse } from '.'

// 后端交互返回值定义
export interface UserResponse extends HttpResponse<User> {}
export interface UserGroupResponse extends HttpResponse<UserGroup[]> {}
export interface UserListResponse extends HttpResponse<User[]> {}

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
  /** 未读消息中 群签到的条数，群聊列表红字提醒用 */
  checkinUnread?: number
  role?: UserRoleEnum
  isBot?: boolean
  /** 群内角色（群聊成员列表返回） */
  groupRole?: GroupRoleEnum
  personalSignature?: string
  personalStatus?: string
  nicknameInitial?: string
  nicknameKey?: string
  lastMessageTime?: number
  /** 本人加入的空间列表，随用户一起持久化，刷新后无需再请求即可渲染切换器与请求头 */
  spaces?: UserSpace[]
}

export interface UserForm {
  uid: string
  account: string
  nickname: string
  mail: string
  role: UserRoleEnum
  /** 新增用户时要加入的空间 uid 列表（仅新增生效） */
  spaceUids?: string[]
  /** 新增用户的初始密码（前端随机生成，仅新增生效） */
  password?: string
}

// 联系人列表组
export interface UserGroup {
  type: UserGroupEnum
  users: User[]
}
