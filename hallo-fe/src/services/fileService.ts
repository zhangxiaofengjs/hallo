import type { HttpResponse } from '@/types'
import type { UploadResult } from '@/types/file'
import httpService from '@/utils/httpUtil'

class FileService {
  /**
   * 上传文件，支持进度回调
   */
  async upload(file: File, onProgress?: (percent: number) => void): Promise<UploadResult> {
    const formData = new FormData()
    formData.append('file', file)

    const response = await httpService.upload<HttpResponse<UploadResult>>(
      '/file/upload',
      formData,
      {
        onUploadProgress: (progressEvent) => {
          if (progressEvent.total && onProgress) {
            const percent = Math.round((progressEvent.loaded * 100) / progressEvent.total)
            onProgress(percent)
          }
        },
      }
    )

    if (!response.success) {
      throw new Error(response.message || '文件上传失败')
    }

    return response.data
  }

  /**
   * 上传头像（用户/机器人/空间/群组）：FormData 带文件（空间/群组另带归属）一次提交，
   * 走头像专用端点，与通用文件上传区分，直接返回可用的头像 URL。
   * 归属与权限由后端推导：USER 取当前登录用户，BOT 取系统机器人（均无需 ownerUid）；SPACE 仅 admin；
   * GROUP 须为该群 owner/admin。
   */
  async uploadAvatar(
    file: File,
    ownerType: 'USER' | 'BOT' | 'SPACE' | 'GROUP',
    ownerUid?: string
  ): Promise<string> {
    const formData = new FormData()
    formData.append('file', file)
    formData.append('ownerType', ownerType)
    if (ownerUid) {
      formData.append('ownerUid', ownerUid)
    }

    const response = await httpService.upload<HttpResponse<UploadResult>>(
      '/file/upload-avatar',
      formData
    )

    if (!response.success) {
      throw new Error(response.message || '头像上传失败')
    }

    return response.data.url
  }
}

export default new FileService()
