import type { HttpResponse } from '@/types'
import type { Checkin, CheckinDetail } from '@/types/checkin'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'
import { AxiosHeaders } from 'axios'

class CheckinService {
  /**
   * 发起群签到
   */
  createCheckin = async (
    groupUid: string,
    data: { title: string; description: string; deadline: number | null }
  ): Promise<Checkin> => {
    const response = await httpService.post<HttpResponse<Checkin>>(
      `/group/${groupUid}/checkin`,
      data
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 签到
   */
  joinCheckin = async (groupUid: string, checkinId: number): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/group/${groupUid}/checkin/${checkinId}/join`,
      {}
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 结束签到（仅发起人）
   */
  closeCheckin = async (groupUid: string, checkinId: number): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/group/${groupUid}/checkin/${checkinId}/close`,
      {}
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 手动催办未签到成员（仅发起人）
   */
  remindCheckin = async (groupUid: string, checkinId: number): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/group/${groupUid}/checkin/${checkinId}/remind`,
      {}
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 查询单个签到详情（已签/未签名单）
   */
  getCheckinDetail = async (groupUid: string, checkinId: number): Promise<CheckinDetail> => {
    const response = await httpService.get<HttpResponse<CheckinDetail>>(
      `/group/${groupUid}/checkin/${checkinId}`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 查询当前群所有进行中签到（横幅/进行中列表）
   */
  getActiveCheckins = async (groupUid: string): Promise<Checkin[]> => {
    const response = await httpService.get<HttpResponse<Checkin[]>>(
      `/group/${groupUid}/checkin/active`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 查询历史签到列表（分页）
   */
  getCheckinHistory = async (groupUid: string, page = 1, size = 10): Promise<Checkin[]> => {
    const response = await httpService.get<HttpResponse<Checkin[]>>(`/group/${groupUid}/checkin`, {
      params: { page, size },
      headers: AxiosHeaders.from({}),
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }
}

export default new CheckinService()
