import httpService from '@/utils/httpUtil'
import type {
  User,
  UserGroup,
  UserGroupResponse,
  UserResponse,
  UserListResponse,
  UserForm,
} from '@/types/user'
import type { HttpResponse } from '@/types'
import BizError from '@/types/error'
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
   * 获取系统默认头像列表
   */
  getDefaultAvatars = async (): Promise<string[]> => {
    const response = await httpService.get<HttpResponse<string[]>>(`/user/default-avatars`)
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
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
  uploadAvatar = async (file: File): Promise<User> => {
    const formData = new FormData()
    formData.append('file', file)
    const response = await httpService.post<UserResponse>(`/user/avatar/upload`, formData)
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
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
}

export default new UserService()
