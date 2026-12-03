import type { HttpResponse } from '@/types'
import type { GroupMember } from '@/types/user'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

class GroupService {
  /**
   * 添加群组
   */
  addGroup = async (name: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/group`, {
      name,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 添加用户到群组
   */
  addUsersToGroup = async (groupUid: string, userUids: string[]): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/group/${groupUid}/users`, {
      userUids,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 查询群组成员
   */
  getGroupUsers = async (groupUid: string): Promise<GroupMember[]> => {
    const response = await httpService.get<HttpResponse<GroupMember[]>>(`/group/${groupUid}/users`)
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 从群组移除成员
   */
  removeGroupUser = async (groupUid: string, userUid: string): Promise<boolean> => {
    const response = await httpService.delete<HttpResponse<boolean>>(
      `/group/${groupUid}/users/${userUid}`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 更新群组信息
   */
  updateGroup = async (
    groupUid: string,
    data: { name?: string; avatar?: string }
  ): Promise<void> => {
    const response = await httpService.put<HttpResponse<null>>(`/group/${groupUid}`, data)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 设置群管理员
   */
  setGroupAdmins = async (groupUid: string, userUids: string[]): Promise<void> => {
    const response = await httpService.put<HttpResponse<null>>(`/group/${groupUid}/admins`, {
      userUids,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 转让群主
   */
  transferGroupOwner = async (groupUid: string, userUid: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/group/${groupUid}/transfer-owner`,
      {
        userUid,
      }
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }
}

export default new GroupService()
