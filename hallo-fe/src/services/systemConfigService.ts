import type { HttpResponse } from '@/types'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

/** 配置值类型 */
export type ConfigEditType =
  | 'boolean'
  | 'integer'
  | 'number'
  | 'path'
  | 'text'
  | 'long_text'
  | 'avatar'
  | 'file_size'

/** 系统配置项 */
export interface SystemConfigItem {
  key: string
  value: string
  comment: string
  editType: ConfigEditType
  /** 必填：为 true 时不允许留空 */
  required: boolean
}

/** 分类（Tab）——每个分类直接持有其配置项列表 */
export interface ConfigTab {
  tabKey: string
  tabTitle: string
  items: SystemConfigItem[]
}

class SystemConfigService {
  /** 获取分类后的配置结构 */
  getAll = async (): Promise<ConfigTab[]> => {
    const response = await httpService.get<HttpResponse<ConfigTab[]>>('/system/config/list')
    if (!response.success) return BizError.error(response.message)
    return response.data
  }

  /** 更新单个配置项的值 */
  update = async (item: { key: string; value: string }): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/system/config/update', item)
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
}

export default new SystemConfigService()
