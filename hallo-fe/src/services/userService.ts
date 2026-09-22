import type { HttpResponse } from '@/types'
import type {
  User,
  UserAvatarResponse,
  UserForm,
  UserGroup,
  UserGroupResponse,
  UserListResponse,
  UserResponse,
} from '@/types/user'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'
import { AxiosHeaders } from 'axios'
class UserService {
  constructor() {}

  /**
   * 获取当前用户信息
   */
  getLoginUser = async (): Promise<User> => {
    const response = await httpService.get<UserResponse>(`/user/login-user`)
    if (!response.success) {
      return BizError.error(response.message)
    }

    return response.data
  }

  /**
   * 获取当前用户联系人列表
   */
  getLoginUserGroups = async (): Promise<UserGroup[]> => {
    const response = await httpService.get<UserGroupResponse>(`/user/login-user-groups`)
    if (!response.success) {
      return BizError.error(response.message)
    }

    return response.data
  }

  /**
   * 获取用户信息
   * @param uid
   * @returns
   */
  getUser = async (uid: string, type: string): Promise<User> => {
    const response = await httpService.post<UserResponse>(`/user/user`, {
      uid,
      type,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 获取用户列表
   */
  getUserList = async (nickname?: string): Promise<User[]> => {
    const response = await httpService.get<UserListResponse>(`/system/user/list`, {
      params: {
        nickname,
      },
      headers: AxiosHeaders.from({}),
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 新增用户
   */
  addUser = async (params: UserForm): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/system/user/add`, params)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 更新用户
   */
  updateUser = async (params: UserForm): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/system/user/update`, params)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 选择系统默认头像
   */
  updateAvatar = async (avatar: string): Promise<User> => {
    const response = await httpService.post<UserResponse>(`/user/avatar`, { avatar })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 上传自定义头像
   */
  uploadAvatar = async (file: File, oldAvatarUrl?: string): Promise<User> => {
    const formData = new FormData()
    formData.append('file', file)
    if (oldAvatarUrl) {
      formData.append('oldAvatarUrl', oldAvatarUrl)
    }
    const uploadResponse = await httpService.post<UserAvatarResponse>(
      `/file/upload-avatar`,
      formData
    )
    if (!uploadResponse.success) {
      return BizError.error(uploadResponse.message)
    }
    return this.updateAvatar(uploadResponse.data.url)
  }

  /**
   * 更新个性签名
   */
  updateSignature = async (personalSignature: string, personalStatus?: string): Promise<User> => {
    const response = await httpService.post<UserResponse>(`/user/signature`, {
      personalSignature,
      personalStatus,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 更新当前用户昵称
   */
  updateNickname = async (nickname: string): Promise<User> => {
    const response = await httpService.post<UserResponse>(`/user/nickname`, { nickname })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 更新当前用户账号
   */
  updateAccount = async (account: string): Promise<User> => {
    const response = await httpService.post<UserResponse>(`/user/account`, { account })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 修改密码
   */
  changePassword = async (oldPassword: string, newPassword: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/user/password`, {
      oldPassword,
      newPassword,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 获取所有用户（排除自身），支持关键词搜索
   */
  getAllUsers = async (keyword?: string): Promise<User[]> => {
    const response = await httpService.get<UserListResponse>(`/user/all`, {
      params: { keyword: keyword || '' },
      headers: AxiosHeaders.from({}),
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 批量添加好友
   */
  addFriends = async (userUids: string[]): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/user/friend/add`, {
      userUids,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 删除好友（双向删除）
   */
  removeFriend = async (userUid: string): Promise<void> => {
    const response = await httpService.delete<HttpResponse<null>>(`/user/friend/remove/${userUid}`)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 删除用户
   */
  deleteUser = async (uid: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/system/user/delete`, {
      uid,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 恢复已注销用户（状态改回离线）
   */
  restoreUser = async (uid: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/system/user/restore`, {
      uid,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 重置用户密码（返回新生成的随机密码）
   */
  resetPassword = async (uid: string): Promise<string> => {
    const response = await httpService.post<HttpResponse<string>>(`/system/user/reset-password`, {
      uid,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }
}

export default new UserService()
