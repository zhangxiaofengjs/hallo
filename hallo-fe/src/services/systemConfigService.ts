import type { HttpResponse } from '@/types'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

/** 配置值类型 */
export type ConfigEditType = 'boolean' | 'integer' | 'number' | 'path'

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

  /** 按 id 更新配置项的值 */
  update = async (id: number, value: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/system/config/update', {
      id,
      value,
    })
    if (!response.success) return BizError.error(response.message)
  }
}

export default new SystemConfigService()
