import httpService from '@/utils/httpUtil'
import BizError from '@/utils/bizErrorUtil'
import type { HttpResponse } from '@/types'
import type { SpaceListResponse, SpaceResponse, UserSpace, SpaceMember } from '@/types/space'
import { SpaceRoleEnum } from '@/enums/spaceEnum'

class SpaceService {
  constructor() {}

  /** 创建空间，创建者自动成为 owner 并成为其默认空间 */
  createSpace = async (name: string, description?: string): Promise<UserSpace> => {
    const response = await httpService.post<SpaceResponse>(`/space/create`, { name, description })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 空间成员列表 */
  listMembers = async (): Promise<SpaceMember[]> => {
    const response = await httpService.get<SpaceListResponse<SpaceMember>>(
      `/space/members`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 调整成员角色 */
  updateMemberRole = async (
    userId: number,
    role: SpaceRoleEnum
  ): Promise<void> => {
    const response = await httpService.put<HttpResponse<null>>(
      `/space/member/${userId}`,
      { role }
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /** 移出成员 */
  removeMember = async (userId: number): Promise<void> => {
    const response = await httpService.delete<HttpResponse<null>>(
      `/space/member/${userId}`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }
}

export default new SpaceService()
