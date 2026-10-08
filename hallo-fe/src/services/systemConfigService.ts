import type { HttpResponse } from '@/types'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

/** 配置值类型 */
export type ConfigEditType = 'boolean' | 'integer' | 'number' | 'path' | 'text' | 'long_text'

/** 系统配置项 */
export interface SystemConfigItem {
  id: number
  key: string
  value: string
  comment: string
  editType: ConfigEditType
}

export interface ConfigCard {
  title: string
  items: SystemConfigItem[]
}

export interface ConfigTab {
  tabKey: string
  tabTitle: string
  cards: ConfigCard[]
}

class SystemConfigService {
  /** 获取分类后的配置结构 */
  getAll = async (): Promise<ConfigTab[]> => {
    const response = await httpService.get<HttpResponse<ConfigTab[]>>('/system/config/list')
    if (!response.success) return BizError.error(response.message)
    return response.data
  }

  /** 更新配置项的值 */
  updateBatch = async (items: { id: number; value: string }[]): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/system/config/updateBatch', items)
    if (!response.success) return BizError.error(response.message)
  }

  /**
   * 获取 WebRTC ICE 服务器配置（后端根据 SystemConfig 的 webrtc.* 键组装，
   * 管理后台"通话设置"改完即时生效，无需重建前端）
   */
  getIceConfig = async (): Promise<RTCIceServer[]> => {
    const response = await httpService.get<HttpResponse<RTCIceServer[]>>(
      '/system/config/ice-config'
    )
    if (!response.success) return BizError.error(response.message)
    return response.data
  }

  /**
   * 获取可配置的消息表情反应集合（后端根据 SystemConfig 的 message.reactions 键解析，
   * 管理后台改完即时生效，无需重建前端）
   */
  getReactions = async (): Promise<string[]> => {
    const response = await httpService.get<HttpResponse<string[]>>('/system/config/reactions')
    if (!response.success) return BizError.error(response.message)
    return response.data
  }

  /** 获取系统机器人当前头像 */
  getBotAvatar = async (): Promise<string> => {
    const response = await httpService.get<HttpResponse<string>>('/system/config/bot-avatar')
    if (!response.success) return BizError.error(response.message)
    return response.data
  }

  /** 更新系统机器人头像（默认头像文件名或自定义上传的 URL） */
  updateBotAvatar = async (avatar: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/system/config/bot-avatar', {
      avatar,
    })
    if (!response.success) return BizError.error(response.message)
  }
  /** 空间默认分配大小（字节）：空间配额为空时的兜底展示 */
  getSpaceDefaultQuotaBytes = async (): Promise<number> => {
    const response = await httpService.get<HttpResponse<number>>(
      '/system/config/space-default-quota'
    )
    if (!response.success) return BizError.error(response.message)
    return response.data
  }
}

export default new SystemConfigService()
