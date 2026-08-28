import type {
  ShareActiveData,
  ShareActiveResponse,
  ShareInitiateData,
  ShareInitiateResponse,
} from '@/types/screenShare'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

class ScreenShareService {
  /**
   * 发起屏幕分享
   * @param viewerId 观看方用户 id
   */
  initiate = async (viewerId: number): Promise<ShareInitiateData> => {
    const response = await httpService.post<ShareInitiateResponse>(`/screen-share/initiate`, {
      viewerId,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 当前进行中分享（WS 重连对账）
   */
  getActive = async (): Promise<ShareActiveData | null> => {
    const response = await httpService.get<ShareActiveResponse>(`/screen-share/active`)
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }
}

export default new ScreenShareService()