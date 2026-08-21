import type { HttpResponse } from '@/types'
import httpService from '@/utils/httpUtil'
import BizError from '@/utils/bizErrorUtil'

interface FollowStatusResponse {
  followed: boolean
}

type VoidResponse = HttpResponse<null>

class ThreadService {
  /** 查询关注状态 */
  getFollowStatus = async (chatType: string, rootId: number): Promise<boolean> => {
    const response = await httpService.get<HttpResponse<FollowStatusResponse>>(
      `/thread/${chatType}/${rootId}/follow`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data.followed
  }

  /** 关注消息列 */
  follow = async (chatType: string, rootId: number): Promise<void> => {
    const response = await httpService.post<VoidResponse>(`/thread/${chatType}/${rootId}/follow`)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /** 取消关注消息列 */
  unfollow = async (chatType: string, rootId: number): Promise<void> => {
    const response = await httpService.delete<VoidResponse>(`/thread/${chatType}/${rootId}/follow`)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /** 推进消息列已读游标 */
  markRead = async (chatType: string, rootId: number, lastReadReplyId: number): Promise<void> => {
    const response = await httpService.post<VoidResponse>(`/thread/${chatType}/${rootId}/read`, {
      lastReadReplyId,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }
}

export default new ThreadService()
