import httpService from '@/utils/httpUtil'
import BizError from '@/utils/bizErrorUtil'
import type { LoginResponse, UserLogin } from '@/types/login'
import type { SpaceListResponse, UserSpace } from '@/types/space'

class LoginService {
  constructor() {}

  /**
   * 切换当前空间。
   *
   * 后端 `LoginService.switchSpace` 校验成员资格后，把发起切换的 WS 会话（wsSessionId，
   * 客户端握手时自生成）翻到新空间：**不重签 token**（token 只承载身份，不含空间），
   * 也不回 user（信息未变，从 store 取）。连接已死时 wsSessionId 传不上来，
   * 后端跳过翻转，客户端重连握手会落到新空间。成功时顺带回最新空间列表，直接刷新。
   */
  switchSpace = async (spaceUid: string, wsSessionId?: string): Promise<UserSpace[]> => {
    const response = await httpService.post<SpaceListResponse>(`/login/switch-space`, {
      spaceUid,
      wsSessionId,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 以token登录
   * @param userToken
   * @param spaceUid 前端记住的当前空间，后端甄别后落回
   */
  loginWithToken = async (userToken: any, spaceUid?: string): Promise<UserLogin> => {
    const response = await httpService.post<LoginResponse>(`/login`, { userToken, spaceUid })
    if (!response.success) {
      return BizError.error(response.message)
    }

    return response.data
  }

  /**
   * 用户登录
   * @param username 账号或用户ID
   * @param password 密码
   * @param spaceUid 前端记住的当前空间，后端甄别后落回
   * @returns
   */
  login = async (username: string, password: string, spaceUid?: string): Promise<UserLogin> => {
    const response = await httpService.post<LoginResponse>(`/login`, {
      account: username,
      password,
      spaceUid,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }
}

export default new LoginService()
