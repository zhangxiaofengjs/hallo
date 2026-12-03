import type {
  GroupRoleEnum,
  UserEnum,
  UserGroupEnum,
  UserRoleEnum,
  UserStatusEnum,
} from '@/enums/userEnum'
import type { HttpResponse } from '.'
import type { UserSpace } from './space'

// 后端交互返回值定义
export type UserResponse = HttpResponse<User>
export type UserDetailResponse = HttpResponse<UserDetail>
export type UserGroupResponse = HttpResponse<UserGroup[]>
export type UserListResponse = HttpResponse<User[]>

/** 用户身份：名录与展示使用的最小字段集，不含未读/群内角色等关系态 */
export interface User {
  id: number
  uid: string
  account?: string
  nickname?: string
  mail?: string
  avatar?: string
  type: UserEnum
  status?: UserStatusEnum
  role?: UserRoleEnum
  isBot?: boolean
  personalSignature?: string
  personalStatus?: string
  nicknameInitial?: string
  nicknameKey?: string
}

/** 群成员：用户身份 + 该群内的角色 */
export type GroupMember = User & { groupRole?: GroupRoleEnum }

/** 联系人列表项：用户身份 + 该空间的会话态（未读/排序） */
export interface ContactUser extends User {
  unread?: number
  /** 未读消息中 @了本人（含 @所有人）的条数，群聊列表红字提醒用 */
  mentionUnread?: number
  /** 未读消息中 群公告的条数，群聊列表红字提醒用 */
  announcementUnread?: number
  /** 未读消息中 群签到的条数，群聊列表红字提醒用 */
  checkinUnread?: number
  lastMessageTime?: number
}

/** 登录用户：会话态 + 空间列表（随用户一起持久化，刷新后无需再请求） */
export interface UserDetail extends ContactUser {
  spaces?: UserSpace[]
}

export interface AddUserForm {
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
  users: ContactUser[]
}
