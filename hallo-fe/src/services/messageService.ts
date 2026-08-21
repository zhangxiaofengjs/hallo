import type { Message, MessageRequest, MessageResponse } from '@/types/message'
import type { HttpResponse } from '@/types'
import httpService from '@/utils/httpUtil'
import BizError from '@/utils/bizErrorUtil'

class MessageService {
  /**
   * 获取联系人的消息（支持分页）
   * @param request 消息请求参数
   * @returns
   */
  getLoginUserMessages = async (request: MessageRequest): Promise<Message[]> => {
    const response = await httpService.post<MessageResponse>(`/message/login-user-messages`, {
      uid: request.uid,
      type: request.type,
      anchorId: request.anchorId ?? null,
      forward: request.forward ?? false,
      limit: request.limit ?? 10,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }

    return response.data
  }

  /**
   * 获取消息列回复（支持分页；uid 不使用，会话上下文由后端按根消息推导）
   */
  getThreadReplies = async (request: MessageRequest): Promise<Message[]> => {
    const response = await httpService.post<MessageResponse>(`/message/thread-replies`, {
      uid: request.uid,
      type: request.type,
      rootId: request.rootId ?? null,
      anchorId: request.anchorId ?? null,
      forward: request.forward ?? false,
      limit: request.limit ?? 10,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }

    return response.data
  }

  /**
   * 按 id 取单条消息（消息列根消息懒校验）
   */
  getMessageById = async (id: number, type: string): Promise<Message> => {
    const response = await httpService.post<HttpResponse<Message>>(`/message/message-by-id`, { id, type })
    if (!response.success) {
      return BizError.error(response.message)
    }

    return response.data
  }
}

export default new MessageService()
