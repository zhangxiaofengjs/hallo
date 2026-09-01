import type { HttpResponse } from '@/types'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'
import { AxiosHeaders } from 'axios'

export interface WebhookToken {
  id: number
  caller: string
  lastUsedAt: string | null
}

export interface WebhookTokenPlain extends WebhookToken {
  token: string
}

class WebhookTokenService {
  getWebhookToken = async (groupUid: string): Promise<WebhookToken | null> => {
    const response = await httpService.get<HttpResponse<WebhookToken[]>>(`/webhook/token`, {
      params: { caller: groupUid },
      headers: AxiosHeaders.from({}),
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data?.[0] ?? null
  }

  issueWebhookToken = async (groupUid: string): Promise<WebhookTokenPlain> => {
    const response = await httpService.post<HttpResponse<WebhookTokenPlain>>(`/webhook/token`, {
      caller: groupUid,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  revokeWebhookToken = async (tokenId: number): Promise<void> => {
    const response = await httpService.delete<HttpResponse<null>>(`/webhook/token/${tokenId}`)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }
}

export default new WebhookTokenService()
