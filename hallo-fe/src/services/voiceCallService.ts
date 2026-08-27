import type {
  VoiceCallActiveData,
  VoiceCallActiveResponse,
  VoiceCallInitiateData,
  VoiceCallInitiateResponse,
  VoiceCallRecentData,
  VoiceCallRecentResponse,
} from '@/types/voiceCall'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'
import { AxiosHeaders } from 'axios'

class VoiceCallService {
  /**
   * 发起通话
   * @param calleeId 被叫用户 id
   */
  initiate = async (calleeId: number): Promise<VoiceCallInitiateData> => {
    const response = await httpService.post<VoiceCallInitiateResponse>(`/voice-call/initiate`, {
      calleeId,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 当前进行中通话（WS 重连对账）
   */
  getActive = async (): Promise<VoiceCallActiveData | null> => {
    const response = await httpService.get<VoiceCallActiveResponse>(`/voice-call/active`)
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 与指定用户最近的通话记录
   * @param peerUid 对方 uid
   */
  getRecent = async (peerUid: string): Promise<VoiceCallRecentData[]> => {
    const response = await httpService.get<VoiceCallRecentResponse>(`/voice-call/recent`, {
      params: { peerUid },
      headers: AxiosHeaders.from({}),
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }
}

export default new VoiceCallService()
