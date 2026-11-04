import type { SpaceRoleEnum } from '@/enums/spaceEnum'
import type { HttpResponse } from '.'

// 空间列表返回值（登录/切空间共用，元素为 UserSpace）
export type SpaceListResponse<T = UserSpace> = HttpResponse<T[]>

// 空间（对应后端 LoginSpace）
export interface UserSpace {
  spaceId: number
  /** 对外 uid：请求头 X-Space-Uid 传的就是它，服务端据此解析出 spaceId */
  spaceUid: string
  name: string
  avatar?: string
  description?: string
  /** 本人在该空间的角色 */
  role: SpaceRoleEnum
  /** 未读数 */
  unread?: number
}

/** 空间设置弹窗可编辑的基本信息：后台 AdminSpace 与前台 UserSpace 都满足 */
export interface SpaceEditableInfo {
  spaceUid: string
  name: string
  avatar?: string
  description?: string
  quotaBytes?: number | null
  /** 总占用(字节)，只读 */
  usedBytes?: number
  /** 生效配额(字节)，只读展示用 */
  effectiveQuotaBytes?: number
  /** 用量百分比，只读展示用 */
  usagePercent?: number | null
  /** 是否达到空间用量告警阈值 */
  quotaWarning?: boolean
  /** 空间邀请码：注册时填写后自动加入该空间 */
  inviteCode?: string | null
  /** 邀请码有效期截止时间 */
  inviteExpiresTime?: string | null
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
  /** 生效配额(字节)：quotaBytes 为空时已回退全局默认 */
  effectiveQuotaBytes: number
  /** 总占用(字节) = 文件 + 表 */
  usedBytes: number
  /** 占用文件空间(字节)，非实时 */
  usedFileBytes: number
  /** 占用表空间估算(字节)，非实时 */
  usedDbBytes: number
  /** 用量百分比（文件+表）/ 配额，配额为空时为 null */
  usagePercent?: number | null
  /** 是否达到空间用量告警阈值 */
  quotaWarning?: boolean
  locked: boolean
  /** 空间邀请码：注册时填写后自动加入该空间 */
  inviteCode?: string | null
  /** 邀请码有效期截止时间 */
  inviteExpiresTime?: string | null
  /** 关联人员数目 */
  memberCount: number
}

export type AdminSpaceListResponse = HttpResponse<AdminSpace[]>

// 后台空间成员（对应后端 SystemSpaceMemberResponse）
export interface AdminSpaceMember {
  userId: number
  userUid: string
  account?: string
  nickname: string
  avatar?: string
  role?: SpaceRoleEnum | null
}

export type AdminSpaceMemberListResponse = HttpResponse<AdminSpaceMember[]>

export interface AdminSpaceForm {
  spaceUid?: string
  name: string
  avatar?: string
  description?: string
  /** 分配空间大小，MB（前端输入单位），null=用全局默认 */
  quotaMB?: number | null
  locked?: boolean
}
