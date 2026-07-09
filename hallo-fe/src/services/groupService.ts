import httpService from '@/utils/httpService'
import type { HttpResponse } from '@/types'
import type { User } from '@/types/user'
import BizError from '@/types/error'

class GroupService {
  /**
   * 添加群组
   */
  addGroup = async (name: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/group/add`, {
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
    const response = await httpService.post<HttpResponse<null>>(`/group/add/users`, {
      groupUid,
      userUids,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 查询群组成员
   */
  getGroupUsers = async (groupUid: string): Promise<User[]> => {
    const response = await httpService.get<HttpResponse<User[]>>(`/group/${groupUid}/users`)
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
}

export default new GroupService()
