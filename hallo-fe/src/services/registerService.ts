import type { HttpResponse } from '@/types'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

class RegisterService {
  /** 是否允许注册的缓存，避免每次进入登录页都请求导致"去注册"链接闪烁 */
  private registerAllowCache: boolean | null = null

  /** 提交注册申请 */
  register = async (
    account: string,
    password: string,
    nickname: string,
    mail: string,
    spaceInviteCode: string
  ): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/register', {
      account,
      password,
      nickname,
      mail,
      spaceInviteCode,
    })
    if (!response.success) return BizError.error(response.message)
  }

  /** 检查系统是否允许用户自注册（结果缓存；force=true 时绕过缓存实时请求） */
  getRegisterAllow = async (force = false): Promise<boolean> => {
    if (!force && this.registerAllowCache !== null) return this.registerAllowCache
    const response = await httpService.get<HttpResponse<boolean>>('/register-allow')
    if (!response.success) return BizError.error(response.message)
    this.registerAllowCache = response.data === true
    return this.registerAllowCache
  }
}

export default new RegisterService()
