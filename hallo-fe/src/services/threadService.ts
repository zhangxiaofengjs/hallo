import type { HttpResponse } from '@/types'
import type { MessageSegment } from '@/types/message'
import httpService from '@/utils/httpUtil'
import BizError from '@/utils/bizErrorUtil'

interface FollowStatusResponse {
  followed: boolean
}

export interface FollowUnreadItem {
  chatType: 'user' | 'group'
  threadId: number
  title: string
  /** 最新未读回复的内容（前端 buildThreadTitleSuffix 生成摘要） */
  content?: MessageSegment[]
  status?: number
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

  /** 关注且有未读的消息列（「新回复」悬停列表的未打开条目；含已打开的，去重由 store 处理） */
  getFollowUnread = async (): Promise<FollowUnreadItem[]> => {
    const response = await httpService.get<HttpResponse<FollowUnreadItem[]>>(`/thread/follow/unread`)
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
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
