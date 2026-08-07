import type { HttpResponse } from '@/types'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

class RegisterService {
  /** 提交注册申请 */
  register = async (
    account: string,
    password: string,
    nickname: string,
    mail?: string
  ): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/register', {
      account,
      password,
      nickname,
      mail,
    })
    if (!response.success) return BizError.error(response.message)
  }

  /** 检查系统是否允许用户自注册 */
  getRegisterAllow = async (): Promise<boolean> => {
    const response = await httpService.get<HttpResponse<boolean>>('/register-allow')
    if (!response.success) return BizError.error(response.message)
    return response.data === true
  }
}

export default new RegisterService()
