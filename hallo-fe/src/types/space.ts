import type { SpaceRoleEnum } from '@/enums/spaceEnum'
import type { HttpResponse } from '.'

// 空间列表返回值（登录/切空间共用，元素为 UserSpace）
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

// 后台空间管理（对应后端 SystemSpaceResponse）
export interface AdminSpace {
  spaceId: number
  spaceUid: string
  name: string
  avatar?: string
  description?: string
  /** 分配空间大小(字节)，null=用全局默认 */
  quotaBytes?: number | null
  /** 占用文件空间(字节)，非实时 */
  usedFileBytes: number
  /** 占用表空间估算(字节)，非实时 */
  usedDbBytes: number
  /** 用量百分比（文件+表）/ 配额，配额为空时为 null */
  usagePercent?: number | null
  /** 是否达到空间用量告警阈值 */
  quotaWarning?: boolean
  locked: boolean
  /** 关联人员数目 */
  memberCount: number
}

export interface AdminSpaceListResponse extends HttpResponse<AdminSpace[]> {}

// 后台空间成员（对应后端 SystemSpaceMemberResponse）
export interface AdminSpaceMember {
  userId: number
  userUid: string
  account?: string
  nickname: string
  avatar?: string
  role?: SpaceRoleEnum | null
}

export interface AdminSpaceMemberListResponse extends HttpResponse<AdminSpaceMember[]> {}

export interface AdminSpaceForm {
  spaceUid?: string
  name: string
  avatar?: string
  description?: string
  /** 分配空间大小，MB（前端输入单位），null=用全局默认 */
  quotaMB?: number | null
  locked?: boolean
}
