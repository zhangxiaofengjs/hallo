import type { HttpResponse } from '@/types'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

/** 系统配置项 */
interface SystemConfigItem {
  id: number
  key: string
  value: string
  comment?: string
}

class SystemConfigService {
  /** 获取全部配置项列表 */
  getAll = async (): Promise<SystemConfigItem[]> => {
    const response = await httpService.get<HttpResponse<SystemConfigItem[]>>('/system/config/list')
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
