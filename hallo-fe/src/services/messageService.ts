import type { Message, MessageRequest, MessageResponse } from '@/types/message'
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
}

export default new MessageService()
