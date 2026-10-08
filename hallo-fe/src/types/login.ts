import type { HttpResponse } from '.'
import type { UserSpace } from './space'
import type { User } from './user'

// 后端交互返回值定义
export interface LoginResponse extends HttpResponse<UserLogin> {}

// 用户类型
export interface UserLogin {
  token: string
  user: User
  /** 本人加入的全部空间：登录一次返回，直接落地 */
  spaces: UserSpace[]
  /** 本次登录的激活空间：请求 spaceUid 仍有效则沿用，否则为列表第一个 */
  activeSpaceUid?: string
}
