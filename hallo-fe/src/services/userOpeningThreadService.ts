import type { HttpResponse } from '@/types'
import type { UserOpeningThread } from '@/types/thread'
import httpService from '@/utils/httpUtil'
import BizError from '@/utils/bizErrorUtil'

type UserOpeningThreadListResponse = HttpResponse<UserOpeningThread[]>
type UserOpeningThreadResponse = HttpResponse<UserOpeningThread>
type VoidResponse = HttpResponse<null>

class UserOpeningThreadService {
  /** 我的消息列 Tab 列表 */
  list = async (): Promise<UserOpeningThread[]> => {
    const response =
      await httpService.get<UserOpeningThreadListResponse>('/user-opening-thread/list')
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 打开消息列（upsert 去重），返回该行 */
  open = async (threadId: number, chatType: string): Promise<UserOpeningThread> => {
    const response = await httpService.post<UserOpeningThreadResponse>('/user-opening-thread', {
      threadId,
      chatType,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /** 关闭单个 Tab */
  close = async (chatType: string, threadId: number): Promise<void> => {
    const response = await httpService.delete<VoidResponse>(
      `/user-opening-thread/${chatType}/${threadId}`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /** 关闭全部 Tab */
  closeAll = async (): Promise<void> => {
    const response = await httpService.delete<VoidResponse>('/user-opening-thread')
    if (!response.success) {
      return BizError.error(response.message)
    }
  }
}

export default new UserOpeningThreadService()
