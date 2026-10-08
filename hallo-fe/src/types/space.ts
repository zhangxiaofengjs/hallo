import type { SpaceRoleEnum } from '@/enums/spaceEnum'
import type { HttpResponse } from '.'

// 后端交互返回值定义
export interface SpaceResponse extends HttpResponse<UserSpace> {}
export interface SpaceListResponse<T = UserSpace> extends HttpResponse<T[]> {}

// 空间（对应后端 SpaceDto）
export interface UserSpace {
  spaceId: number
  /** 对外 uid：请求头 X-Space-Uid 传的就是它，服务端据此解析出 spaceId */
  spaceUid: string
  name: string
  avatar?: string
  /** 本人在该空间的角色 */
  role: SpaceRoleEnum
  /** 未读数 */
  unread?: number
}

// 空间成员（对应后端 SpaceMemberDto）
export interface SpaceMember {
  userId: number
  userUid: string
  nickname: string
  avatar?: string
  role: SpaceRoleEnum
}
