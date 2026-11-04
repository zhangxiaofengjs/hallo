import type { HttpResponse } from '@/types'
import type {
  AdminSpace,
  AdminSpaceListResponse,
  AdminSpaceMember,
  AdminSpaceMemberListResponse,
} from '@/types/space'
import type { SpaceRoleEnum } from '@/enums/spaceEnum'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'
import { AxiosHeaders } from 'axios'

class SystemSpaceService {
  constructor() {}

  /** 空间列表（后台全量，按名称搜索） */
  getSpaceList = async (name?: string): Promise<AdminSpace[]> => {
    const response = await httpService.get<AdminSpaceListResponse>(`/system/space/list`, {
      params: { name: name || '' },
      headers: AxiosHeaders.from({}),
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 新建空间 */
  addSpace = async (params: {
    name: string
    avatar?: string
    description?: string
    quotaBytes?: number | null
  }): Promise<AdminSpace> => {
    const response = await httpService.post<HttpResponse<AdminSpace>>(`/system/space/add`, params)
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 更新空间基本信息 */
  updateSpace = async (params: {
    spaceUid: string
    name?: string
    avatar?: string
    description?: string
    quotaBytes?: number | null
    locked?: boolean
  }): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/system/space/update`, params)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /** 空间详情：基本信息 + 配额 + 用量（打开设置弹窗时拉取） */
  getSpaceDetail = async (spaceUid: string): Promise<AdminSpace> => {
    const response = await httpService.get<HttpResponse<AdminSpace>>(`/system/space/detail`, {
      params: { spaceUid },
      headers: AxiosHeaders.from({}),
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 生成（或重新生成）空间邀请码，返回更新后的空间详情 */
  generateInviteCode = async (spaceUid: string, expiresInDays?: number): Promise<AdminSpace> => {
    const response = await httpService.post<HttpResponse<AdminSpace>>(`/system/space/invite-code`, {
      spaceUid,
      expiresInDays,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 空间成员一览 */
  listMembers = async (spaceUid: string): Promise<AdminSpaceMember[]> => {
    const response = await httpService.get<AdminSpaceMemberListResponse>(`/system/space/members`, {
      params: { spaceUid },
      headers: AxiosHeaders.from({}),
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 追加成员候选（全局用户搜索，排除已在空间的） */
  searchCandidates = async (spaceUid: string, keyword?: string): Promise<AdminSpaceMember[]> => {
    const response = await httpService.get<AdminSpaceMemberListResponse>(
      `/system/space/candidates`,
      { params: { spaceUid, keyword: keyword || '' }, headers: AxiosHeaders.from({}) }
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 追加成员（默认成员身份）：后台上送 userUid，前台直接上送账号/邮箱 */
  addMember = async (params: {
    spaceUid: string
    userUid?: string
    keyword?: string
  }): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/system/space/member/add`, params)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /** 调整成员角色 */
  updateMemberRole = async (
    spaceUid: string,
    userUid: string,
    role: SpaceRoleEnum
  ): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/system/space/member/role`, {
      spaceUid,
      userUid,
      role,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /** 转让空间拥有者：原 owner 降为管理员 */
  transferOwner = async (params: {
    spaceUid: string
    fromUserUid: string
    toUserUid: string
  }): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/system/space/member/transfer-owner`,
      params
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /** 踢出成员 */
  removeMember = async (spaceUid: string, userUid: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/system/space/member/remove`, {
      spaceUid,
      userUid,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }
}

export default new SystemSpaceService()
